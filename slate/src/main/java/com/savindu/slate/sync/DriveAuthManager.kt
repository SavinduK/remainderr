package com.savindu.slate.sync

import android.accounts.Account
import android.app.Activity
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.util.Log
import com.google.android.gms.auth.GoogleAuthException
import com.google.android.gms.auth.GoogleAuthUtil
import com.google.android.gms.auth.UserRecoverableAuthException
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.AuthorizationResult
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.auth.api.signin.GoogleSignIn
import com.google.android.gms.auth.api.signin.GoogleSignInOptions
import com.google.android.gms.auth.api.signin.GoogleSignInStatusCodes
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.common.api.CommonStatusCodes
import com.google.android.gms.common.api.Scope
import com.google.android.gms.tasks.Task
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import javax.net.ssl.HttpsURLConnection
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Manages Google Drive OAuth2 authorization (`drive.file` scope) with zero extra SDK overhead:
 *
 * 1. Primary path: Google Identity Services `AuthorizationClient` requesting ONLY `drive.file`
 *    (user email & display name are fetched from Drive `about?fields=user`, avoiding extra OIDC scopes
 *    and correctly checking `resultCode == Activity.RESULT_OK` before `getAuthorizationResultFromIntent`).
 * 2. Automatic resilient fallback: If GIS `AuthorizationClient` returns `ApiException: 8` (`INTERNAL_ERROR`)
 *    on emulators or unverified Testing-mode OAuth projects, transparently falls back to Play Services
 *    `GoogleSignIn` (`requestScopes(Scope(SCOPE_DRIVE_FILE))`) + `GoogleAuthUtil.getToken(...)`
 *    with `UserRecoverableAuthException` consent resolution.
 */
@Suppress("DEPRECATION")
class DriveAuthManager(
    context: Context,
    private val metaStore: SyncMetadataStore
) {

    private val appContext = context.applicationContext
    private val tokenMutex = Mutex()

    @Volatile
    private var cachedToken: String? = null

    @Volatile
    private var cachedTokenExpiresAtMs: Long = 0L

    @Volatile
    var pendingResolutionIntent: PendingIntent? = null
        private set

    @Volatile
    var pendingFallbackActivityIntent: Intent? = null
        private set

    companion object {
        private const val TAG = "DriveAuthManager"
        const val SCOPE_DRIVE_FILE = "https://www.googleapis.com/auth/drive.file"
        private const val OAUTH2_DRIVE_SCOPE = "oauth2:$SCOPE_DRIVE_FILE"

        private const val TOKEN_CACHE_TTL_MS = 50L * 60L * 1000L // 50 minutes
    }

    sealed interface AuthStepResult {
        data class Authorized(
            val email: String,
            val displayName: String?,
            val accessToken: String,
            val expiresAtMs: Long
        ) : AuthStepResult

        data class NeedsConsentResolution(
            val pendingIntent: PendingIntent,
            val pendingEmail: String?,
            val pendingDisplayName: String?
        ) : AuthStepResult

        data class NeedsActivityConsentIntent(
            val intent: Intent,
            val isGoogleSignInPicker: Boolean,
            val pendingEmail: String?,
            val pendingDisplayName: String?
        ) : AuthStepResult

        data class Cancelled(val message: String) : AuthStepResult
        data class Failed(val message: String) : AuthStepResult
    }

    private fun requiredScopes(): List<Scope> = listOf(Scope(SCOPE_DRIVE_FILE))

    private fun buildGoogleSignInClient(context: Context) = GoogleSignIn.getClient(
        context,
        GoogleSignInOptions.Builder(GoogleSignInOptions.DEFAULT_SIGN_IN)
            .requestEmail()
            .requestScopes(Scope(SCOPE_DRIVE_FILE))
            .build()
    )

    /**
     * Initiates interactive Google account selection + `drive.file` authorization.
     */
    suspend fun beginInteractiveSignInAndAuthorize(
        activity: Activity,
        existingEmail: String? = null,
        existingDisplayName: String? = null
    ): AuthStepResult {
        val validExistingEmail = existingEmail?.takeIf { it.contains("@") }
        return try {
            val authResult = authorizeWithOptionalAccountFallback(
                context = activity,
                accountEmail = validExistingEmail
            )

            if (authResult.hasResolution()) {
                val pi = authResult.pendingIntent
                if (pi != null) {
                    pendingResolutionIntent = pi
                    pendingFallbackActivityIntent = null
                    return AuthStepResult.NeedsConsentResolution(
                        pendingIntent = pi,
                        pendingEmail = validExistingEmail,
                        pendingDisplayName = existingDisplayName
                    )
                }
            }

            val token = authResult.accessToken
            if (token.isNullOrBlank()) {
                return launchGoogleSignInFallback(validExistingEmail, existingDisplayName)
            }

            pendingResolutionIntent = null
            pendingFallbackActivityIntent = null
            val expiresAt = cacheAccessToken(token)
            val (finalEmail, finalName) = ensureAccountProfile(
                accessToken = token,
                knownEmail = validExistingEmail,
                knownName = existingDisplayName
            )
            AuthStepResult.Authorized(
                email = finalEmail,
                displayName = finalName,
                accessToken = token,
                expiresAtMs = expiresAt
            )
        } catch (apiEx: ApiException) {
            if (apiEx.statusCode == CommonStatusCodes.CANCELED ||
                apiEx.statusCode == GoogleSignInStatusCodes.SIGN_IN_CANCELLED
            ) {
                return AuthStepResult.Cancelled("Sign-in cancelled")
            }
            Log.w(
                TAG,
                "GIS AuthorizationClient error (${apiEx.statusCode}), falling back to GoogleSignIn: ${apiEx.message}",
                apiEx
            )
            launchGoogleSignInFallback(validExistingEmail, existingDisplayName)
        } catch (t: Throwable) {
            Log.w(TAG, "GIS Authorization error, falling back to GoogleSignIn", t)
            launchGoogleSignInFallback(validExistingEmail, existingDisplayName)
        }
    }

    /**
     * Completes authorization after the GIS consent `PendingIntent` (`StartIntentSenderForResult`) returns.
     *
     * Fixes `Drive permission failed (8)`:
     * - Checks `resultCode == Activity.RESULT_OK` BEFORE calling `getAuthorizationResultFromIntent(data)`
     *   (calling `getAuthorizationResultFromIntent` on a non-OK result throws `ApiException: 8`).
     * - If Play Services aborts the GIS sheet internally (`RESULT_CANCELED` with error extras or
     *   `ApiException: 8 INTERNAL_ERROR`), transparently falls back to `GoogleSignIn` + `GoogleAuthUtil`
     *   so the user can still grant `drive.file` cleanly.
     */
    suspend fun handleConsentIntentResult(
        resultCode: Int,
        data: Intent?,
        pendingEmail: String?,
        pendingDisplayName: String?
    ): AuthStepResult {
        val validKnownEmail = pendingEmail?.takeIf { it.contains("@") }

        // Do NOT pass non-OK results into getAuthorizationResultFromIntent (causes ApiException: 8!)
        if (resultCode != Activity.RESULT_OK) {
            if (data == null) {
                return AuthStepResult.Cancelled("Sign-in cancelled")
            }
            // If Play Services returned a non-null error intent with non-OK resultCode, inspect safely:
            return try {
                val maybeResult = Identity.getAuthorizationClient(appContext)
                    .getAuthorizationResultFromIntent(data)
                val token = maybeResult.accessToken
                if (!token.isNullOrBlank()) {
                    completeFromToken(token, validKnownEmail, pendingDisplayName)
                } else {
                    AuthStepResult.Cancelled("Sign-in cancelled")
                }
            } catch (apiEx: ApiException) {
                if (apiEx.statusCode == CommonStatusCodes.CANCELED ||
                    apiEx.statusCode == GoogleSignInStatusCodes.SIGN_IN_CANCELLED ||
                    apiEx.statusCode == 16
                ) {
                    AuthStepResult.Cancelled("Sign-in cancelled")
                } else {
                    Log.w(
                        TAG,
                        "GIS consent returned status ${apiEx.statusCode} on resultCode=$resultCode; launching fallback",
                        apiEx
                    )
                    launchGoogleSignInFallback(validKnownEmail, pendingDisplayName)
                }
            } catch (_: Throwable) {
                AuthStepResult.Cancelled("Sign-in cancelled")
            }
        }

        if (data == null) {
            return launchGoogleSignInFallback(validKnownEmail, pendingDisplayName)
        }

        return try {
            val authResult = Identity.getAuthorizationClient(appContext)
                .getAuthorizationResultFromIntent(data)

            if (authResult.hasResolution()) {
                val nextPi = authResult.pendingIntent
                if (nextPi != null) {
                    pendingResolutionIntent = nextPi
                    return AuthStepResult.NeedsConsentResolution(
                        pendingIntent = nextPi,
                        pendingEmail = validKnownEmail,
                        pendingDisplayName = pendingDisplayName
                    )
                }
            }

            val token = authResult.accessToken
            if (token.isNullOrBlank()) {
                return launchGoogleSignInFallback(validKnownEmail, pendingDisplayName)
            }

            completeFromToken(token, validKnownEmail, pendingDisplayName)
        } catch (apiEx: ApiException) {
            if (apiEx.statusCode == CommonStatusCodes.CANCELED ||
                apiEx.statusCode == GoogleSignInStatusCodes.SIGN_IN_CANCELLED
            ) {
                return AuthStepResult.Cancelled("Sign-in cancelled")
            }
            Log.w(
                TAG,
                "getAuthorizationResultFromIntent failed (${apiEx.statusCode}); falling back to GoogleSignIn",
                apiEx
            )
            launchGoogleSignInFallback(validKnownEmail, pendingDisplayName)
        } catch (t: Throwable) {
            Log.w(TAG, "Consent intent handling error; falling back to GoogleSignIn", t)
            launchGoogleSignInFallback(validKnownEmail, pendingDisplayName)
        }
    }

    /**
     * Completes fallback `StartActivityForResult` flows:
     * 1. `GoogleSignIn` account + `drive.file` scope chooser intent
     * 2. `UserRecoverableAuthException` OAuth2 Drive permission recovery intent
     */
    suspend fun handleFallbackActivityResult(
        resultCode: Int,
        data: Intent?,
        isGoogleSignInPicker: Boolean,
        pendingEmail: String?,
        pendingDisplayName: String?
    ): AuthStepResult {
        if (isGoogleSignInPicker) {
            return try {
                val task = GoogleSignIn.getSignedInAccountFromIntent(data)
                val account = task.awaitTask()
                val email = account.email?.takeIf { it.contains("@") }
                    ?: pendingEmail?.takeIf { it.contains("@") }
                val displayName = account.displayName?.takeIf { it.isNotBlank() } ?: pendingDisplayName

                if (email.isNullOrBlank()) {
                    return AuthStepResult.Failed("Could not determine Google account email")
                }

                acquireTokenViaGoogleAuthUtil(
                    email = email,
                    displayName = displayName
                )
            } catch (apiEx: ApiException) {
                when (apiEx.statusCode) {
                    CommonStatusCodes.CANCELED,
                    GoogleSignInStatusCodes.SIGN_IN_CANCELLED ->
                        AuthStepResult.Cancelled("Sign-in cancelled")

                    CommonStatusCodes.DEVELOPER_ERROR ->
                        AuthStepResult.Failed(
                            "OAuth client mismatch (10): check SHA-1 & package name in Google Cloud"
                        )

                    CommonStatusCodes.INTERNAL_ERROR ->
                        AuthStepResult.Failed(
                            "Google Drive access blocked (8): add your email to Test Users in OAuth consent screen & enable Google Drive API"
                        )

                    else ->
                        AuthStepResult.Failed(formatAuthError(apiEx.statusCode, apiEx.message))
                }
            } catch (t: Throwable) {
                if (resultCode == Activity.RESULT_CANCELED) {
                    AuthStepResult.Cancelled("Sign-in cancelled")
                } else {
                    AuthStepResult.Failed(t.localizedMessage ?: "Google Drive sign-in failed")
                }
            }
        } else {
            // Returning from UserRecoverableAuthException OAuth consent screen
            if (resultCode != Activity.RESULT_OK) {
                return AuthStepResult.Cancelled("Drive permission cancelled")
            }
            val email = pendingEmail?.takeIf { it.contains("@") }
                ?: GoogleSignIn.getLastSignedInAccount(appContext)?.email?.takeIf { it.contains("@") }
                ?: return AuthStepResult.Failed("Google account session missing — please try again")

            return acquireTokenViaGoogleAuthUtil(
                email = email,
                displayName = pendingDisplayName
            )
        }
    }

    private suspend fun launchGoogleSignInFallback(
        knownEmail: String?,
        knownName: String?
    ): AuthStepResult {
        // First check if GoogleSignIn already holds an authorized account on device
        val existingAcct = GoogleSignIn.getLastSignedInAccount(appContext)
        val candidateEmail = knownEmail ?: existingAcct?.email?.takeIf { it.contains("@") }
        val candidateName = knownName ?: existingAcct?.displayName
        if (!candidateEmail.isNullOrBlank() &&
            existingAcct != null &&
            GoogleSignIn.hasPermissions(existingAcct, Scope(SCOPE_DRIVE_FILE))
        ) {
            val directAttempt = acquireTokenViaGoogleAuthUtil(candidateEmail, candidateName)
            if (directAttempt is AuthStepResult.Authorized ||
                directAttempt is AuthStepResult.NeedsActivityConsentIntent
            ) {
                return directAttempt
            }
        }

        val signInIntent = buildGoogleSignInClient(appContext).signInIntent
        pendingFallbackActivityIntent = signInIntent
        return AuthStepResult.NeedsActivityConsentIntent(
            intent = signInIntent,
            isGoogleSignInPicker = true,
            pendingEmail = candidateEmail,
            pendingDisplayName = candidateName
        )
    }

    private suspend fun acquireTokenViaGoogleAuthUtil(
        email: String,
        displayName: String?
    ): AuthStepResult = withContext(Dispatchers.IO) {
        try {
            val account = Account(email, "com.google")
            val token = GoogleAuthUtil.getToken(appContext, account, OAUTH2_DRIVE_SCOPE)
            if (token.isNullOrBlank()) {
                return@withContext AuthStepResult.Failed("Google Drive returned an empty access token")
            }
            completeFromToken(token, email, displayName)
        } catch (recoverable: UserRecoverableAuthException) {
            val recoveryIntent = recoverable.intent
            if (recoveryIntent != null) {
                pendingFallbackActivityIntent = recoveryIntent
                AuthStepResult.NeedsActivityConsentIntent(
                    intent = recoveryIntent,
                    isGoogleSignInPicker = false,
                    pendingEmail = email,
                    pendingDisplayName = displayName
                )
            } else {
                AuthStepResult.Failed("Google Drive requires permission approval")
            }
        } catch (authEx: GoogleAuthException) {
            Log.w(TAG, "GoogleAuthUtil.getToken failed for $email", authEx)
            val detail = authEx.localizedMessage.orEmpty()
            val friendly = if (detail.contains("access_denied", ignoreCase = true) ||
                detail.contains("restricted_client", ignoreCase = true) ||
                detail.contains("Error 403", ignoreCase = true)
            ) {
                "Access blocked: add $email under Test Users in Google Cloud OAuth Consent Screen"
            } else {
                "Drive permission error: ${detail.ifBlank { "check Google Drive API & Test Users in Cloud Console" }}"
            }
            AuthStepResult.Failed(friendly)
        } catch (ioEx: IOException) {
            Log.w(TAG, "Network error acquiring Drive token", ioEx)
            AuthStepResult.Failed("Network error while connecting to Google Drive")
        } catch (t: Throwable) {
            Log.w(TAG, "Unexpected token error", t)
            AuthStepResult.Failed(t.localizedMessage ?: "Failed to obtain Google Drive permission")
        }
    }

    private suspend fun completeFromToken(
        token: String,
        knownEmail: String?,
        knownName: String?
    ): AuthStepResult.Authorized {
        pendingResolutionIntent = null
        pendingFallbackActivityIntent = null
        val expiresAt = cacheAccessToken(token)
        val (finalEmail, finalName) = ensureAccountProfile(
            accessToken = token,
            knownEmail = knownEmail,
            knownName = knownName
        )
        return AuthStepResult.Authorized(
            email = finalEmail,
            displayName = finalName,
            accessToken = token,
            expiresAtMs = expiresAt
        )
    }

    /**
     * Silently obtains or refreshes an OAuth2 Bearer access token for immediate uploads,
     * autosave, connectivity restoration, WorkManager, and HTTP 401 token refresh.
     */
    suspend fun getValidAccessToken(
        signedInEmail: String?,
        forceRefresh: Boolean = false,
        staleTokenToClear: String? = null
    ): String? = tokenMutex.withLock {
        if (signedInEmail.isNullOrBlank()) return@withLock null

        val persisted = metaStore.readState()

        if (forceRefresh || !staleTokenToClear.isNullOrBlank()) {
            val toInvalidate = staleTokenToClear ?: cachedToken ?: persisted.cachedAccessToken
            cachedToken = null
            cachedTokenExpiresAtMs = 0L
            metaStore.cacheToken(null, 0L)
            if (!toInvalidate.isNullOrBlank()) {
                withContext(Dispatchers.IO) {
                    try {
                        GoogleAuthUtil.clearToken(appContext, toInvalidate)
                    } catch (_: Throwable) {
                    }
                }
            }
        }

        val now = System.currentTimeMillis()

        // 1. Check in-memory cached token
        val memToken = cachedToken
        if (!forceRefresh && !memToken.isNullOrBlank() && now < cachedTokenExpiresAtMs) {
            return@withLock memToken
        }

        // 2. Check persisted token in SyncMetadataStore (survives app restarts & WorkManager runs)
        val diskToken = persisted.cachedAccessToken
        if (!forceRefresh && !diskToken.isNullOrBlank() && now < persisted.cachedTokenExpiresAtMs) {
            cachedToken = diskToken
            cachedTokenExpiresAtMs = persisted.cachedTokenExpiresAtMs
            return@withLock diskToken
        }

        val validEmail = signedInEmail.takeIf { it.contains("@") }
            ?: persisted.lastSyncedAccountEmail?.takeIf { it.contains("@") }
            ?: GoogleSignIn.getLastSignedInAccount(appContext)?.email?.takeIf { it.contains("@") }

        // 3. Try silent GIS AuthorizationClient first
        try {
            val result = authorizeWithOptionalAccountFallback(
                context = appContext,
                accountEmail = validEmail
            )

            if (result.hasResolution()) {
                pendingResolutionIntent = result.pendingIntent
            } else {
                val fresh = result.accessToken
                if (!fresh.isNullOrBlank()) {
                    pendingResolutionIntent = null
                    pendingFallbackActivityIntent = null
                    val expiresAt = cacheAccessToken(fresh)
                    metaStore.cacheToken(fresh, expiresAt)
                    return@withLock fresh
                }
            }
        } catch (t: Throwable) {
            Log.w(TAG, "Silent GIS token acquisition failed, trying GoogleAuthUtil: ${t.message}")
        }

        // 4. Fallback silent refresh via GoogleAuthUtil.getToken for the signed-in Google account
        if (!validEmail.isNullOrBlank()) {
            val fallbackToken = withContext(Dispatchers.IO) {
                try {
                    GoogleAuthUtil.getToken(
                        appContext,
                        Account(validEmail, "com.google"),
                        OAUTH2_DRIVE_SCOPE
                    )
                } catch (recoverable: UserRecoverableAuthException) {
                    pendingFallbackActivityIntent = recoverable.intent
                    null
                } catch (t: Throwable) {
                    Log.w(TAG, "Silent GoogleAuthUtil refresh failed: ${t.message}")
                    null
                }
            }
            if (!fallbackToken.isNullOrBlank()) {
                pendingResolutionIntent = null
                pendingFallbackActivityIntent = null
                val expiresAt = cacheAccessToken(fallbackToken)
                metaStore.cacheToken(fallbackToken, expiresAt)
                return@withLock fallbackToken
            }
        }

        null
    }

    suspend fun signOut() {
        tokenMutex.withLock {
            val persisted = metaStore.readState()
            val prev = cachedToken ?: persisted.cachedAccessToken
            cachedToken = null
            cachedTokenExpiresAtMs = 0L
            pendingResolutionIntent = null
            pendingFallbackActivityIntent = null
            metaStore.cacheToken(null, 0L)
            if (!prev.isNullOrBlank()) {
                withContext(Dispatchers.IO) {
                    try {
                        GoogleAuthUtil.clearToken(appContext, prev)
                    } catch (_: Throwable) {
                    }
                }
            }
        }
        try {
            buildGoogleSignInClient(appContext).signOut().awaitTask()
        } catch (_: Throwable) {
        }
        try {
            Identity.getSignInClient(appContext).signOut()
        } catch (_: Throwable) {
        }
    }

    private suspend fun authorizeWithOptionalAccountFallback(
        context: Context,
        accountEmail: String?
    ): AuthorizationResult {
        val scopes = requiredScopes()
        if (!accountEmail.isNullOrBlank() && accountEmail.contains("@")) {
            try {
                val withAccount = AuthorizationRequest.builder()
                    .setRequestedScopes(scopes)
                    .setAccount(Account(accountEmail, "com.google"))
                    .build()
                return Identity.getAuthorizationClient(context)
                    .authorize(withAccount)
                    .awaitTask()
            } catch (t: Throwable) {
                Log.w(TAG, "Authorize with explicit account failed, retrying account-agnostic: ${t.message}")
            }
        }
        val withoutAccount = AuthorizationRequest.builder()
            .setRequestedScopes(scopes)
            .build()
        return Identity.getAuthorizationClient(context)
            .authorize(withoutAccount)
            .awaitTask()
    }

    private fun cacheAccessToken(token: String): Long {
        val expiresAt = System.currentTimeMillis() + TOKEN_CACHE_TTL_MS
        cachedToken = token
        cachedTokenExpiresAtMs = expiresAt
        return expiresAt
    }

    private fun formatAuthError(statusCode: Int, rawMessage: String?): String {
        return when (statusCode) {
            CommonStatusCodes.NETWORK_ERROR -> "Network error while signing in to Google Drive"
            CommonStatusCodes.DEVELOPER_ERROR -> "OAuth configuration mismatch (10)"
            CommonStatusCodes.INTERNAL_ERROR ->
                "Drive permission blocked (8): verify Google Drive API is enabled & your email is in OAuth Test Users"
            else -> "Drive permission failed ($statusCode)${if (!rawMessage.isNullOrBlank()) ": $rawMessage" else ""}"
        }
    }

    /**
     * Resolves the signed-in Google account email and display name:
     * 1. Queries Google Drive `about` endpoint (`drive.file` natively permits `about?fields=user`)
     * 2. Falls back to `GoogleSignIn.getLastSignedInAccount` or OAuth2 `/oauth2/v3/userinfo`
     */
    private suspend fun ensureAccountProfile(
        accessToken: String,
        knownEmail: String?,
        knownName: String?
    ): Pair<String, String?> = withContext(Dispatchers.IO) {
        if (!knownEmail.isNullOrBlank() && knownEmail.contains("@")) {
            return@withContext knownEmail to knownName
        }

        // Primary: Drive v3 about endpoint (natively supported by drive.file without extra OIDC scopes)
        try {
            val driveAboutConn = (URL(
                "https://www.googleapis.com/drive/v3/about?fields=user(displayName,emailAddress)"
            ).openConnection() as HttpsURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 10_000
                readTimeout = 10_000
                setRequestProperty("Authorization", "Bearer $accessToken")
                setRequestProperty("Accept", "application/json")
            }
            try {
                if (driveAboutConn.responseCode == HttpURLConnection.HTTP_OK) {
                    val body = driveAboutConn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                    val userObj = JSONObject(body).optJSONObject("user")
                    if (userObj != null) {
                        val email = userObj.optString("emailAddress", "").trim()
                        val name = userObj.optString("displayName", "").trim().ifBlank { knownName }
                        if (email.contains("@")) {
                            return@withContext email to name
                        }
                    }
                }
            } finally {
                driveAboutConn.disconnect()
            }
        } catch (_: Throwable) {
        }

        // Secondary: Last signed-in Google account on device
        try {
            val acct = GoogleSignIn.getLastSignedInAccount(appContext)
            val acctEmail = acct?.email?.trim().orEmpty()
            if (acctEmail.contains("@")) {
                return@withContext acctEmail to (acct?.displayName?.takeIf { it.isNotBlank() } ?: knownName)
            }
        } catch (_: Throwable) {
        }

        // Fallback: OAuth2 v3 userinfo endpoint
        try {
            val conn = (URL("https://www.googleapis.com/oauth2/v3/userinfo").openConnection()
                as HttpsURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 10_000
                readTimeout = 10_000
                setRequestProperty("Authorization", "Bearer $accessToken")
            }
            try {
                if (conn.responseCode == HttpURLConnection.HTTP_OK) {
                    val body = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                    val json = JSONObject(body)
                    val email = json.optString("email", "").trim()
                    val name = json.optString("name", "").trim().ifBlank { knownName }
                    if (email.contains("@")) {
                        return@withContext email to name
                    }
                }
            } finally {
                conn.disconnect()
            }
        } catch (_: Throwable) {
        }

        (knownEmail?.takeIf { it.isNotBlank() } ?: "Google Account") to knownName
    }
}

private suspend fun <T> Task<T>.awaitTask(): T = suspendCancellableCoroutine { cont ->
    addOnCompleteListener { task ->
        if (task.isCanceled) {
            cont.cancel()
        } else {
            val err = task.exception
            if (err != null) {
                cont.resumeWithException(err)
            } else {
                cont.resume(task.result)
            }
        }
    }
}
