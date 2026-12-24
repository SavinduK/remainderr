package com.savindu.slate

import android.app.Activity
import android.app.PendingIntent
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.savindu.slate.R
import com.savindu.slate.model.SlateMode
import com.savindu.slate.ui.board.BoardScreen
import com.savindu.slate.ui.home.HomeScreen
import com.savindu.slate.ui.note.NoteScreen
import com.savindu.slate.ui.theme.SlateTheme
import com.savindu.slate.viewmodel.SlateViewModel

object SlateRoutes {
    const val ROUTE_HOME = "home"
    const val ROUTE_BOARD = "board/{slateId}"
    const val ROUTE_NOTE = "note/{slateId}"
    fun boardRoute(slateId: String) = "board/$slateId"
    fun noteRoute(slateId: String) = "note/$slateId"
}

class MainActivity : ComponentActivity() {
    private val pendingIncomingIntent = kotlinx.coroutines.flow.MutableStateFlow<Intent?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null && intent != null) {
            pendingIncomingIntent.value = intent
        }
        enableEdgeToEdge()
        setContent {
            val slateViewModel: SlateViewModel = viewModel()
            val homeState by slateViewModel.homeState.collectAsStateWithLifecycle()
            val incomingIntent by pendingIncomingIntent.collectAsStateWithLifecycle()

            LaunchedEffect(homeState.darkMode) {
                if (homeState.darkMode) {
                    enableEdgeToEdge(
                        statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
                        navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)
                    )
                } else {
                    enableEdgeToEdge(
                        statusBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
                        navigationBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                    )
                }
            }

            SlateTheme(darkTheme = homeState.darkMode) {
                SlateAppNavHost(
                    viewModel = slateViewModel,
                    incomingIntent = incomingIntent,
                    onConsumeIncomingIntent = { pendingIncomingIntent.value = null }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        pendingIncomingIntent.value = intent
    }
}

@Composable
fun SlateAppNavHost(
    viewModel: SlateViewModel,
    incomingIntent: Intent? = null,
    onConsumeIncomingIntent: () -> Unit = {}
) {
    val navController = rememberNavController()
    val context = LocalContext.current
    val homeState by viewModel.homeState.collectAsStateWithLifecycle()
    val boardState by viewModel.boardState.collectAsStateWithLifecycle()
    val noteState by viewModel.noteState.collectAsStateWithLifecycle()

    // Google Identity Services OAuth consent launcher + resilient Activity fallback launcher
    var launchHomeConsentRef by remember { mutableStateOf<(PendingIntent) -> Unit>({}) }
    var launchHomeActivityConsentRef by remember { mutableStateOf<(Intent) -> Unit>({}) }

    val homeConsentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        viewModel.handleDriveConsentResult(
            resultCode = result.resultCode,
            data = result.data,
            onLaunchConsent = { nextPi -> launchHomeConsentRef(nextPi) },
            onLaunchActivityConsent = { fallbackIntent -> launchHomeActivityConsentRef(fallbackIntent) }
        )
    }

    val homeFallbackAuthLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        viewModel.handleDriveFallbackActivityResult(
            resultCode = result.resultCode,
            data = result.data,
            onLaunchConsent = { nextPi -> launchHomeConsentRef(nextPi) },
            onLaunchActivityConsent = { nextIntent -> launchHomeActivityConsentRef(nextIntent) }
        )
    }

    launchHomeConsentRef = { pendingIntent ->
        try {
            homeConsentLauncher.launch(
                IntentSenderRequest.Builder(pendingIntent.intentSender).build()
            )
        } catch (_: Throwable) {
        }
    }

    launchHomeActivityConsentRef = { activityIntent ->
        try {
            homeFallbackAuthLauncher.launch(activityIntent)
        } catch (_: Throwable) {
        }
    }

    val importedNoticeTemplate = stringResource(R.string.imported_slate_notice)
    val invalidDriveLinkMsg = stringResource(R.string.invalid_drive_link)
    val openingSharedMsg = stringResource(R.string.opening_shared_slate)
    val signInNeededMsg = stringResource(R.string.share_link_sign_in_needed)

    // Handle external ACTION_VIEW intents for `.slate` files and shared Google Drive file links
    LaunchedEffect(incomingIntent) {
        val extIntent = incomingIntent ?: return@LaunchedEffect
        val action = extIntent.action
        val dataUri = extIntent.data
        if (action == Intent.ACTION_VIEW && dataUri != null) {
            onConsumeIncomingIntent()
            val scheme = dataUri.scheme?.lowercase().orEmpty()
            val host = dataUri.host?.lowercase().orEmpty()
            if ((scheme == "https" && host == "drive.google.com") || scheme == "slate") {
                viewModel.openSharedDriveLink(
                    rawLinkOrId = dataUri.toString(),
                    activity = context.findHostActivity(),
                    onLaunchConsent = launchHomeConsentRef,
                    onLaunchActivityConsent = launchHomeActivityConsentRef,
                    invalidLinkMessage = invalidDriveLinkMsg,
                    openingMessage = openingSharedMsg,
                    signInNeededMessage = signInNeededMsg,
                    openedNoticeTemplate = importedNoticeTemplate
                ) { openedSlateId ->
                    val route = if (viewModel.repository.isNoteSlateSync(openedSlateId)) {
                        SlateRoutes.noteRoute(openedSlateId)
                    } else {
                        SlateRoutes.boardRoute(openedSlateId)
                    }
                    navController.navigate(route) {
                        launchSingleTop = true
                    }
                }
            } else if (scheme == "content" || scheme == "file") {
                viewModel.importExternalSlateUri(
                    uri = dataUri,
                    importedNoticeTemplate = importedNoticeTemplate
                ) { importedSlateId ->
                    val route = if (viewModel.repository.isNoteSlateSync(importedSlateId)) {
                        SlateRoutes.noteRoute(importedSlateId)
                    } else {
                        SlateRoutes.boardRoute(importedSlateId)
                    }
                    navController.navigate(route) {
                        launchSingleTop = true
                    }
                }
            }
        }
    }

    NavHost(
        navController = navController,
        startDestination = SlateRoutes.ROUTE_HOME,
        enterTransition = {
            fadeIn(tween(240)) + scaleIn(initialScale = 0.96f, animationSpec = tween(240))
        },
        exitTransition = {
            fadeOut(tween(200))
        },
        popEnterTransition = {
            fadeIn(tween(220)) + scaleIn(initialScale = 0.98f, animationSpec = tween(220))
        },
        popExitTransition = {
            fadeOut(tween(200)) + scaleOut(targetScale = 0.96f, animationSpec = tween(200))
        }
    ) {
        composable(route = SlateRoutes.ROUTE_HOME) {
            val movedMsgTemplate = stringResource(R.string.moved_to_folder)
            val invalidFolderMoveMsg = stringResource(R.string.cannot_move_folder_here)
            val folderDeletedNotice = stringResource(R.string.folder_deleted_kept_slates)
            val rootLabel = stringResource(R.string.explorer_root_slates)

            HomeScreen(
                uiState = homeState,
                repository = viewModel.repository,
                onHomeReturned = viewModel::onHomeScreenReturned,
                onPullToRefresh = viewModel::pullToRefreshHome,
                onCreateNew = {
                    viewModel.createAndOpenSlate { newId ->
                        navController.navigate(SlateRoutes.boardRoute(newId))
                    }
                },
                onCreateNewNote = {
                    viewModel.createAndOpenNote { newId ->
                        navController.navigate(SlateRoutes.noteRoute(newId))
                    }
                },
                onOpenSlate = { summary ->
                    val route = if (summary.mode == SlateMode.NOTE) {
                        SlateRoutes.noteRoute(summary.id)
                    } else {
                        SlateRoutes.boardRoute(summary.id)
                    }
                    navController.navigate(route)
                },
                onRenameSlate = { id, newTitle ->
                    viewModel.renameSlateFromHome(id, newTitle)
                },
                onDeleteSlate = { id ->
                    viewModel.deleteSlateFromHome(id)
                },
                onOpenFolder = viewModel::openFolder,
                onOpenUnfiledSlates = viewModel::openUnfiledSlates,
                onNavigateUpFolder = { viewModel.navigateUpFolder() },
                onCreateFolder = { name, parentId, onCreated ->
                    viewModel.createFolderFromHome(name, parentId, onCreated)
                },
                onRenameFolder = { folderId, newName ->
                    viewModel.renameFolderFromHome(folderId, newName)
                },
                onMoveFolder = { folderId, targetParentId ->
                    viewModel.moveFolderFromHome(
                        folderId = folderId,
                        targetParentId = targetParentId,
                        movedMessageTemplate = movedMsgTemplate,
                        invalidMoveMessage = invalidFolderMoveMsg,
                        rootLabel = rootLabel
                    )
                },
                onDeleteFolder = { folderId ->
                    viewModel.deleteFolderFromHome(folderId, folderDeletedNotice)
                },
                onMoveSlateToFolder = { slateId, targetFolderId ->
                    viewModel.moveSlateToFolderFromHome(
                        slateId = slateId,
                        targetFolderId = targetFolderId,
                        movedMessageTemplate = movedMsgTemplate,
                        rootLabel = rootLabel
                    )
                },
                onToggleDarkMode = viewModel::toggleDarkMode,
                onToggleHandDraw = viewModel::toggleHandDraw,
                onToggleSPenHoldToErase = viewModel::toggleSPenHoldToErase,
                onToggleHorizontalToolbar = viewModel::toggleHorizontalToolbar,
                onToggleSlateBackup = viewModel::toggleSlateBackup,
                onChangeSlateColor = viewModel::setNoteColorFromHome,
                onSignInDrive = {
                    val act = context.findHostActivity()
                    if (act != null) {
                        viewModel.startDriveSignIn(
                            activity = act,
                            onLaunchConsent = launchHomeConsentRef,
                            onLaunchActivityConsent = launchHomeActivityConsentRef
                        )
                    }
                },
                onSyncNow = {
                    viewModel.triggerManualDriveSync(
                        activity = context.findHostActivity(),
                        onLaunchConsent = launchHomeConsentRef,
                        onLaunchActivityConsent = launchHomeActivityConsentRef
                    )
                },
                onSignOutDrive = viewModel::signOutDrive,
                onOpenSharedDriveLink = { rawLink ->
                    viewModel.openSharedDriveLink(
                        rawLinkOrId = rawLink,
                        activity = context.findHostActivity(),
                        onLaunchConsent = launchHomeConsentRef,
                        onLaunchActivityConsent = launchHomeActivityConsentRef,
                        invalidLinkMessage = invalidDriveLinkMsg,
                        openingMessage = openingSharedMsg,
                        signInNeededMessage = signInNeededMsg,
                        openedNoticeTemplate = importedNoticeTemplate
                    ) { openedSlateId ->
                        val route = if (viewModel.repository.isNoteSlateSync(openedSlateId)) {
                            SlateRoutes.noteRoute(openedSlateId)
                        } else {
                            SlateRoutes.boardRoute(openedSlateId)
                        }
                        navController.navigate(route)
                    }
                }
            )
        }

        composable(
            route = SlateRoutes.ROUTE_BOARD,
            arguments = listOf(navArgument("slateId") { type = NavType.StringType })
        ) { backStackEntry ->
            val slateId = backStackEntry.arguments?.getString("slateId").orEmpty()
            BoardScreen(
                slateId = slateId,
                uiState = boardState,
                viewModel = viewModel,
                onNavigateBack = {
                    navController.popBackStack()
                },
                onNavigateToNewSlate = { newId ->
                    navController.navigate(SlateRoutes.boardRoute(newId)) {
                        popUpTo(SlateRoutes.ROUTE_HOME)
                    }
                },
                onLaunchDriveConsent = launchHomeConsentRef,
                onLaunchDriveActivityConsent = launchHomeActivityConsentRef
            )
        }

        composable(
            route = SlateRoutes.ROUTE_NOTE,
            arguments = listOf(navArgument("slateId") { type = NavType.StringType })
        ) { backStackEntry ->
            val slateId = backStackEntry.arguments?.getString("slateId").orEmpty()
            NoteScreen(
                slateId = slateId,
                uiState = noteState,
                viewModel = viewModel,
                isDark = homeState.darkMode,
                onNavigateBack = {
                    navController.popBackStack()
                },
                onLaunchDriveConsent = launchHomeConsentRef,
                onLaunchDriveActivityConsent = launchHomeActivityConsentRef
            )
        }
    }
}

private tailrec fun Context.findHostActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findHostActivity()
    else -> null
}

