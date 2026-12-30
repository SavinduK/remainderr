package com.example.ui.diary

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Log
import android.util.LruCache
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CenterFocusWeak
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import coil.annotation.ExperimentalCoilApi
import coil.imageLoader
import coil.request.CachePolicy
import coil.request.ErrorResult
import coil.request.ImageRequest
import coil.request.SuccessResult
import com.example.ui.theme.RemainderrTheme
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.net.SocketTimeoutException
import java.net.URL
import java.net.UnknownHostException
import java.util.concurrent.ConcurrentHashMap
import javax.net.ssl.SSLException
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sinh
import kotlin.math.tan

enum class TravelMarkerKind {
    VISITED,
    TO_GO_DREAM,
    TO_GO_PLANNING,
    TO_GO_BOOKED,
    PICKER_PIN,
}

data class TravelMapMarker(
    val id: String,
    val title: String,
    val subtitle: String,
    val latitude: Double,
    val longitude: Double,
    val kind: TravelMarkerKind,
    val badgeCount: Int = 0,
    val thumbnailPath: String? = null,
)

private enum class TileProvider(
    val id: String,
    val maxZoom: Int,
    val isOsm: Boolean,
    val isHot: Boolean = false,
) {
    ESRI_STREET("esri_street", maxZoom = 19, isOsm = false),
    ESRI_DARK_GRAY("esri_dark_gray", maxZoom = 16, isOsm = false),
    OSM("osm", maxZoom = 19, isOsm = true),
    OSM_HOT("osm_hot", maxZoom = 19, isOsm = true, isHot = true),
    ;

    fun baseUrl(z: Int, x: Int, y: Int): String = when (this) {
        ESRI_STREET ->
            "https://server.arcgisonline.com/ArcGIS/rest/services/World_Street_Map/MapServer/tile/$z/$y/$x"
        ESRI_DARK_GRAY ->
            "https://server.arcgisonline.com/ArcGIS/rest/services/Canvas/World_Dark_Gray_Base/MapServer/tile/$z/$y/$x"
        OSM ->
            "https://tile.openstreetmap.org/$z/$x/$y.png"
        OSM_HOT ->
            "https://a.tile.openstreetmap.fr/hot/$z/$x/$y.png"
    }

    fun overlayUrl(z: Int, x: Int, y: Int): String? = when (this) {
        ESRI_DARK_GRAY ->
            "https://server.arcgisonline.com/ArcGIS/rest/services/Canvas/World_Dark_Gray_Reference/MapServer/tile/$z/$y/$x"
        else -> null
    }
}

private data class TileEntry(
    val bitmap: Bitmap,
    val source: TileProvider,
    val fetchedZoom: Int,
    val fetchedX: Int,
    val fetchedY: Int,
    val overlayBitmap: Bitmap? = null,
)

// Invert lightness and rotate hue 180 degrees with softened contrast so OSM stays readable in dark mode.
private val OsmDarkColorFilter = ColorFilter.colorMatrix(
    ColorMatrix(
        floatArrayOf(
            0.4879f, -1.2155f, -0.1224f, 0f, 235f,
            -0.3621f, -0.3655f, -0.1224f, 0f, 235f,
            -0.3621f, -1.2155f, 0.7276f, 0f, 235f,
            0f, 0f, 0f, 1f, 0f,
        ),
    ),
)

private object SlippyTileCache {
    private const val TAG = "TravelMap"
    private const val MAX_MEM_TILES = 220
    private const val MAX_MEM_ENTRIES = 160
    private const val PROVIDER_TIMEOUT_MS = 6_000L
    private const val CACHE_PREFS_NAME = "travel_map_prefs"
    private const val KEY_CACHE_VERSION = "tile_cache_version"
    private const val CURRENT_CACHE_VERSION = 2

    private val bitmapCache = LruCache<String, Bitmap>(MAX_MEM_TILES)
    private val entryCache = LruCache<String, TileEntry>(MAX_MEM_ENTRIES)
    private val inFlight = ConcurrentHashMap<String, CompletableDeferred<Bitmap?>>()
    private val hostBackoffUntil = ConcurrentHashMap<String, Long>()
    private val semaphore = Semaphore(6)
    private val cacheClearMutex = Mutex()

    @Volatile
    private var cacheVersionChecked = false

    @Volatile
    var lastErrorReason: String? = null
        private set

    fun getEntry(key: String): TileEntry? = entryCache.get(key)

    fun resetBackoff() {
        hostBackoffUntil.clear()
        lastErrorReason = null
    }

    /**
     * Clears old tile memory and disk caches once after upgrading off CARTO,
     * without touching diary entries, saved places, or photo files.
     */
    @OptIn(ExperimentalCoilApi::class)
    suspend fun ensureCacheCleared(context: Context): Boolean {
        if (cacheVersionChecked) return false
        return cacheClearMutex.withLock {
            if (cacheVersionChecked) return@withLock false
            val appCtx = context.applicationContext
            val prefs = appCtx.getSharedPreferences(CACHE_PREFS_NAME, Context.MODE_PRIVATE)
            val savedVersion = prefs.getInt(KEY_CACHE_VERSION, 0)
            if (savedVersion < CURRENT_CACHE_VERSION) {
                withContext(Dispatchers.IO) {
                    bitmapCache.evictAll()
                    entryCache.evictAll()
                    hostBackoffUntil.clear()
                    lastErrorReason = null
                    runCatching { appCtx.imageLoader.memoryCache?.clear() }
                    runCatching { appCtx.imageLoader.diskCache?.clear() }
                    prefs.edit().putInt(KEY_CACHE_VERSION, CURRENT_CACHE_VERSION).apply()
                }
                cacheVersionChecked = true
                true
            } else {
                cacheVersionChecked = true
                false
            }
        }
    }

    suspend fun loadTile(
        context: Context,
        style: String,
        z: Int,
        x: Int,
        y: Int,
    ): TileEntry? {
        val entryKey = "${style}_${z}_${x}_${y}"
        entryCache.get(entryKey)?.let { return it }

        val providers = if (style == "dark") {
            listOf(TileProvider.ESRI_DARK_GRAY, TileProvider.OSM, TileProvider.OSM_HOT)
        } else {
            listOf(TileProvider.ESRI_STREET, TileProvider.OSM, TileProvider.OSM_HOT)
        }

        val now = System.currentTimeMillis()
        val orderedProviders = providers.filter { provider ->
            val host = runCatching { URL(provider.baseUrl(0, 0, 0)).host }.getOrDefault(provider.id)
            (hostBackoffUntil[host] ?: 0L) <= now
        }.ifEmpty { providers }

        for (provider in orderedProviders) {
            val fetchZ = z.coerceAtMost(provider.maxZoom)
            val shift = (z - fetchZ).coerceAtLeast(0)
            val fetchX = x shr shift
            val fetchY = y shr shift
            val baseKey = "${provider.id}_${fetchZ}_${fetchX}_${fetchY}"
            val baseUrl = provider.baseUrl(fetchZ, fetchX, fetchY)
            val overlayUrl = provider.overlayUrl(fetchZ, fetchX, fetchY)
            val overlayKey = if (overlayUrl != null) "${provider.id}_ref_${fetchZ}_${fetchX}_${fetchY}" else null

            val (baseBmp, overlayBmp) = if (overlayUrl != null && overlayKey != null) {
                coroutineScope {
                    val baseDeferred = async { fetchBitmap(context, baseKey, baseUrl) }
                    val overlayDeferred = async { fetchBitmap(context, overlayKey, overlayUrl) }
                    baseDeferred.await() to overlayDeferred.await()
                }
            } else {
                fetchBitmap(context, baseKey, baseUrl) to null
            }

            if (baseBmp != null) {
                val entry = TileEntry(
                    bitmap = baseBmp,
                    source = provider,
                    fetchedZoom = fetchZ,
                    fetchedX = fetchX,
                    fetchedY = fetchY,
                    overlayBitmap = overlayBmp,
                )
                entryCache.put(entryKey, entry)
                lastErrorReason = null
                return entry
            }
        }
        return null
    }

    private suspend fun fetchBitmap(
        context: Context,
        cacheKey: String,
        tileUrl: String,
    ): Bitmap? {
        bitmapCache.get(cacheKey)?.let { return it }

        val existing = inFlight[cacheKey]
        if (existing != null) return existing.await()

        val deferred = CompletableDeferred<Bitmap?>()
        val winner = inFlight.putIfAbsent(cacheKey, deferred)
        if (winner != null) return winner.await()

        return try {
            val result = withContext(Dispatchers.IO) {
                semaphore.withPermit {
                    val host = runCatching { URL(tileUrl).host }.getOrDefault(tileUrl)
                    val request = ImageRequest.Builder(context)
                        .data(tileUrl)
                        .allowHardware(false)
                        .setHeader("User-Agent", MAP_USER_AGENT)
                        .setHeader("Accept", "image/png,image/jpeg,image/webp,*/*;q=0.5")
                        .diskCachePolicy(CachePolicy.ENABLED)
                        .memoryCachePolicy(CachePolicy.ENABLED)
                        .build()

                    val outcome = withTimeoutOrNull(PROVIDER_TIMEOUT_MS) {
                        context.imageLoader.execute(request)
                    }

                    when (outcome) {
                        is SuccessResult -> {
                            val raw = outcome.drawable.toBitmap()
                            val bmp = if (raw.config == Bitmap.Config.HARDWARE) {
                                raw.copy(Bitmap.Config.ARGB_8888, false)
                            } else {
                                raw
                            }
                            if (bmp != null && bmp.width > 0 && bmp.height > 0) {
                                bitmapCache.put(cacheKey, bmp)
                                bmp
                            } else {
                                lastErrorReason = "Decode error"
                                Log.w(TAG, "Empty decoded tile from $tileUrl")
                                null
                            }
                        }
                        is ErrorResult -> {
                            val reason = summarizeError(outcome.throwable)
                            lastErrorReason = reason
                            val cooldownMs = if (reason.contains("403") || reason.contains("429")) {
                                60_000L
                            } else {
                                25_000L
                            }
                            hostBackoffUntil[host] = System.currentTimeMillis() + cooldownMs
                            Log.w(TAG, "Tile error from $host: $reason (${outcome.throwable.message})")
                            null
                        }
                        null -> {
                            lastErrorReason = "Timeout"
                            hostBackoffUntil[host] = System.currentTimeMillis() + 20_000L
                            Log.w(TAG, "Tile timeout from $host")
                            null
                        }
                    }
                }
            }
            deferred.complete(result)
            result
        } catch (t: Throwable) {
            lastErrorReason = summarizeError(t)
            Log.w(TAG, "Tile load error for $cacheKey: ${t.message}")
            deferred.complete(null)
            null
        } finally {
            inFlight.remove(cacheKey, deferred)
        }
    }

    private fun summarizeError(t: Throwable): String {
        val msg = t.message.orEmpty()
        return when {
            t is UnknownHostException -> "No internet / DNS"
            t is SocketTimeoutException -> "Timeout"
            t is SSLException -> "SSL error"
            msg.contains("403") -> "HTTP 403"
            msg.contains("429") -> "Rate limited"
            msg.contains("404") -> "HTTP 404"
            msg.contains("5") && msg.contains("HTTP", ignoreCase = true) -> msg.take(24)
            msg.isNotBlank() -> msg.take(28)
            else -> t.javaClass.simpleName
        }
    }
}

private object ThumbnailMemoryCache {
    private val cache = LruCache<String, Bitmap>(64)

    fun getOrLoad(path: String): Bitmap? {
        cache.get(path)?.let { return it }
        val file = File(path)
        if (!file.exists()) return null
        return runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(path, bounds)
            var sample = 1
            while (maxOf(bounds.outWidth / sample, bounds.outHeight / sample) > 128) {
                sample *= 2
            }
            val opts = BitmapFactory.Options().apply { inSampleSize = sample }
            BitmapFactory.decodeFile(path, opts)?.also { cache.put(path, it) }
        }.getOrNull()
    }
}

private const val TILE_PX = 256.0
private const val MIN_ZOOM = 1.6f
private const val MAX_ZOOM = 17.0f

private fun clampLat(lat: Double): Double = lat.coerceIn(-85.0511, 85.0511)

private fun wrapLon(lon: Double): Double {
    var l = lon
    while (l < -180.0) l += 360.0
    while (l > 180.0) l -= 360.0
    return l
}

private fun latLonToWorldPx(lat: Double, lon: Double, zoom: Double): Pair<Double, Double> {
    val worldSize = TILE_PX * 2.0.pow(zoom)
    val x = ((wrapLon(lon) + 180.0) / 360.0) * worldSize
    val rad = Math.toRadians(clampLat(lat))
    val y = ((1.0 - ln(tan(rad) + 1.0 / cos(rad)) / PI) / 2.0) * worldSize
    return x to y
}

private fun worldPxToLatLon(wx: Double, wy: Double, zoom: Double): Pair<Double, Double> {
    val worldSize = TILE_PX * 2.0.pow(zoom)
    val lon = wrapLon((wx / worldSize) * 360.0 - 180.0)
    val n = PI - (2.0 * PI * wy) / worldSize
    val lat = Math.toDegrees(atan(sinh(n)))
    return clampLat(lat) to lon
}

private fun computeFitView(
    markers: List<TravelMapMarker>,
    widthPx: Float,
    heightPx: Float,
): Triple<Double, Double, Float> {
    if (markers.isEmpty()) return Triple(20.0, 12.0, 2.0f)
    if (markers.size == 1) {
        return Triple(markers.first().latitude, markers.first().longitude, 8.5f)
    }

    val minLat = markers.minOf { it.latitude }
    val maxLat = markers.maxOf { it.latitude }
    val minLon = markers.minOf { it.longitude }
    val maxLon = markers.maxOf { it.longitude }

    val centerLat = (minLat + maxLat) / 2.0
    val centerLon = (minLon + maxLon) / 2.0

    val padW = (widthPx * 0.72f).coerceAtLeast(120f)
    val padH = (heightPx * 0.68f).coerceAtLeast(120f)

    for (z in 13 downTo 2) {
        val p1 = latLonToWorldPx(maxLat, minLon, z.toDouble())
        val p2 = latLonToWorldPx(minLat, maxLon, z.toDouble())
        val dx = abs(p2.first - p1.first)
        val dy = abs(p2.second - p1.second)
        if (dx <= padW && dy <= padH) {
            return Triple(centerLat, centerLon, z.toFloat().coerceIn(MIN_ZOOM, 12f))
        }
    }
    return Triple(centerLat, centerLon, 2.0f)
}

@Composable
fun TravelMapCanvas(
    markers: List<TravelMapMarker>,
    selectedMarkerId: String? = null,
    focusTarget: Pair<Double, Double>? = null,
    focusZoom: Float = 9.5f,
    initialLatitude: Double = 20.0,
    initialLongitude: Double = 10.0,
    initialZoom: Float = 2.0f,
    showFitButton: Boolean = true,
    onMarkerClick: (TravelMapMarker) -> Unit = {},
    onMapTapLatLon: ((Double, Double) -> Unit)? = null,
    onMapLongPressLatLon: ((Double, Double) -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val palette = RemainderrTheme.palette
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()

    val isDark = palette.background.luminance() < 0.35f
    val tileStyle = if (isDark) "dark" else "light"

    var centerLat by remember { mutableDoubleStateOf(initialLatitude) }
    var centerLon by remember { mutableDoubleStateOf(initialLongitude) }
    var zoom by remember { mutableFloatStateOf(initialZoom.coerceIn(MIN_ZOOM, MAX_ZOOM)) }
    var canvasWidth by remember { mutableFloatStateOf(0f) }
    var canvasHeight by remember { mutableFloatStateOf(0f) }
    var hasAutoFit by remember { mutableStateOf(false) }

    val loadedTiles = remember(tileStyle) { mutableStateMapOf<String, TileEntry>() }
    val loadedThumbs = remember { mutableStateMapOf<String, Bitmap>() }
    var tileTick by remember { mutableIntStateOf(0) }
    var retryTick by remember { mutableIntStateOf(0) }
    var tileLoadFailures by remember { mutableIntStateOf(0) }
    var pendingTileRequests by remember { mutableIntStateOf(0) }

    // Preload small circular thumbnails for visited pins that have photos
    LaunchedEffect(markers) {
        markers.mapNotNull { it.thumbnailPath }.distinct().forEach { path ->
            if (!loadedThumbs.containsKey(path)) {
                withContext(Dispatchers.IO) {
                    ThumbnailMemoryCache.getOrLoad(path)
                }?.let { bmp ->
                    loadedThumbs[path] = bmp
                }
            }
        }
    }

    // Auto-fit markers once when layout size becomes available
    LaunchedEffect(canvasWidth, canvasHeight, markers.size) {
        if (!hasAutoFit && canvasWidth > 100f && canvasHeight > 100f && focusTarget == null && markers.isNotEmpty()) {
            val (lat, lon, z) = computeFitView(markers, canvasWidth, canvasHeight)
            centerLat = lat
            centerLon = lon
            zoom = z
            hasAutoFit = true
        }
    }

    // Respond to explicit focus targets
    LaunchedEffect(focusTarget) {
        focusTarget?.let { (lat, lon) ->
            centerLat = clampLat(lat)
            centerLon = wrapLon(lon)
            zoom = focusZoom.coerceIn(MIN_ZOOM, MAX_ZOOM)
            hasAutoFit = true
        }
    }

    val tileZoom = zoom.roundToInt().coerceIn(2, 17)
    val tileScale = 2.0.pow((zoom - tileZoom).toDouble()).toFloat()

    // Fetch visible tiles asynchronously, prioritizing tiles closest to the viewport center
    LaunchedEffect(tileStyle, tileZoom, centerLat, centerLon, canvasWidth, canvasHeight, retryTick) {
        if (canvasWidth <= 0f || canvasHeight <= 0f) return@LaunchedEffect
        val didClear = SlippyTileCache.ensureCacheCleared(context)
        if (didClear) {
            loadedTiles.clear()
            tileTick++
        }
        val maxIndex = (1 shl tileZoom)
        val (centerWx, centerWy) = latLonToWorldPx(centerLat, centerLon, tileZoom.toDouble())
        val centerTx = centerWx / TILE_PX
        val centerTy = centerWy / TILE_PX
        val halfW = (canvasWidth / tileScale) / 2.0
        val halfH = (canvasHeight / tileScale) / 2.0

        val minTx = floor((centerWx - halfW) / TILE_PX).toInt() - 1
        val maxTx = ceil((centerWx + halfW) / TILE_PX).toInt() + 1
        val minTy = floor((centerWy - halfH) / TILE_PX).toInt().coerceAtLeast(0)
        val maxTy = ceil((centerWy + halfH) / TILE_PX).toInt().coerceAtMost(maxIndex - 1)

        val toLoad = mutableListOf<Triple<Int, Int, Double>>()
        val queued = mutableSetOf<String>()
        for (ty in minTy..maxTy) {
            for (tx in minTx..maxTx) {
                val wrappedX = ((tx % maxIndex) + maxIndex) % maxIndex
                val key = "${tileStyle}_${tileZoom}_${wrappedX}_${ty}"
                if (!loadedTiles.containsKey(key)) {
                    val cached = SlippyTileCache.getEntry(key)
                    if (cached != null) {
                        loadedTiles[key] = cached
                        tileTick++
                    } else if (queued.add(key)) {
                        val dx = (tx + 0.5) - centerTx
                        val dy = (ty + 0.5) - centerTy
                        toLoad.add(Triple(wrappedX, ty, dx * dx + dy * dy))
                    }
                }
            }
        }
        toLoad.sortBy { it.third }
        toLoad.forEach { (wx, ty, _) ->
            val key = "${tileStyle}_${tileZoom}_${wx}_${ty}"
            pendingTileRequests++
            scope.launch {
                try {
                    val entry = SlippyTileCache.loadTile(context, tileStyle, tileZoom, wx, ty)
                    if (entry != null) {
                        loadedTiles[key] = entry
                        tileLoadFailures = 0
                        tileTick++
                    } else {
                        tileLoadFailures++
                    }
                } finally {
                    pendingTileRequests = (pendingTileRequests - 1).coerceAtLeast(0)
                }
            }
        }
    }

    val hitRadiusPx = with(density) { 28.dp.toPx() }
    val oceanBg = if (isDark) Color(0xFF0E1621) else Color(0xFFD8E6F2)
    val gridColor = if (isDark) Color(0x2293C5FD) else Color(0x221E3A5F)
    val accentColor = palette.accent

    val screenPositions = remember(markers, centerLat, centerLon, zoom, canvasWidth, canvasHeight) {
        if (canvasWidth <= 0f || canvasHeight <= 0f) {
            emptyList()
        } else {
            val (cwx, cwy) = latLonToWorldPx(centerLat, centerLon, zoom.toDouble())
            val worldW = TILE_PX * 2.0.pow(zoom.toDouble())
            markers.map { marker ->
                val (mwx, mwy) = latLonToWorldPx(marker.latitude, marker.longitude, zoom.toDouble())
                var dx = mwx - cwx
                if (dx > worldW / 2.0) dx -= worldW
                if (dx < -worldW / 2.0) dx += worldW
                val sx = (canvasWidth / 2.0 + dx).toFloat()
                val sy = (canvasHeight / 2.0 + (mwy - cwy)).toFloat()
                marker to Offset(sx, sy)
            }
        }
    }

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(20.dp))
            .background(oceanBg)
            .onSizeChanged { sz ->
                canvasWidth = sz.width.toFloat()
                canvasHeight = sz.height.toFloat()
            }
            // Pinch-to-zoom & pan gesture detector
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    do {
                        val event = awaitPointerEvent()
                        val zoomChange = event.calculateZoom()
                        val panChange = event.calculatePan()
                        val hasTransform = zoomChange != 1f || panChange != Offset.Zero
                        if (hasTransform) {
                            val currentZoom = zoom
                            val nextZoom = if (zoomChange != 1f) {
                                (currentZoom + ln(zoomChange.toDouble()).toFloat() / ln(2.0).toFloat())
                                    .coerceIn(MIN_ZOOM, MAX_ZOOM)
                            } else {
                                currentZoom
                            }
                            zoom = nextZoom
                            if (panChange != Offset.Zero) {
                                val (cwx, cwy) = latLonToWorldPx(centerLat, centerLon, nextZoom.toDouble())
                                val (nLat, nLon) = worldPxToLatLon(
                                    cwx - panChange.x,
                                    cwy - panChange.y,
                                    nextZoom.toDouble(),
                                )
                                centerLat = nLat
                                centerLon = nLon
                            }
                            event.changes.forEach { if (it.positionChanged()) it.consume() }
                        }
                    } while (event.changes.any { it.pressed })
                }
            }
            // Tap, double-tap, and long-press gesture detector
            .pointerInput(screenPositions, zoom, centerLat, centerLon) {
                detectTapGestures(
                    onTap = { tap ->
                        val hit = screenPositions
                            .map { (m, pos) ->
                                // Marker visual center sits slightly above its anchor coordinate
                                val pinCenter = Offset(pos.x, pos.y - with(density) { 14.dp.toPx() })
                                val dist = minOf(
                                    hypot(tap.x - pos.x, tap.y - pos.y),
                                    hypot(tap.x - pinCenter.x, tap.y - pinCenter.y),
                                )
                                Triple(m, pos, dist)
                            }
                            .filter { it.third <= hitRadiusPx }
                            .minByOrNull { it.third }

                        if (hit != null) {
                            onMarkerClick(hit.first)
                        } else if (onMapTapLatLon != null && canvasWidth > 0f && canvasHeight > 0f) {
                            val (cwx, cwy) = latLonToWorldPx(centerLat, centerLon, zoom.toDouble())
                            val (lat, lon) = worldPxToLatLon(
                                cwx + (tap.x - canvasWidth / 2f),
                                cwy + (tap.y - canvasHeight / 2f),
                                zoom.toDouble(),
                            )
                            onMapTapLatLon(lat, lon)
                        }
                    },
                    onDoubleTap = { tap ->
                        val nextZoom = (zoom + 1.2f).coerceIn(MIN_ZOOM, MAX_ZOOM)
                        val (cwx, cwy) = latLonToWorldPx(centerLat, centerLon, zoom.toDouble())
                        val (tapLat, tapLon) = worldPxToLatLon(
                            cwx + (tap.x - canvasWidth / 2f),
                            cwy + (tap.y - canvasHeight / 2f),
                            zoom.toDouble(),
                        )
                        centerLat = tapLat
                        centerLon = tapLon
                        zoom = nextZoom
                    },
                    onLongPress = { pos ->
                        if (onMapLongPressLatLon != null && canvasWidth > 0f && canvasHeight > 0f) {
                            val (cwx, cwy) = latLonToWorldPx(centerLat, centerLon, zoom.toDouble())
                            val (lat, lon) = worldPxToLatLon(
                                cwx + (pos.x - canvasWidth / 2f),
                                cwy + (pos.y - canvasHeight / 2f),
                                zoom.toDouble(),
                            )
                            onMapLongPressLatLon(lat, lon)
                        }
                    },
                )
            },
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            // Read tick so Compose invalidates as async tiles finish decoding
            @Suppress("UNUSED_EXPRESSION")
            tileTick

            // 1. Subtle stylized graticule fallback background
            drawGraticule(centerLat, centerLon, zoom.toDouble(), gridColor)

            // 2. Raster map tiles (multi-provider with parent-tile overzoom fallback)
            val maxIndex = 1 shl tileZoom
            val scaledTilePx = (TILE_PX * tileScale).toFloat()
            val (centerWx, centerWy) = latLonToWorldPx(centerLat, centerLon, tileZoom.toDouble())
            val halfW = (size.width / tileScale) / 2.0
            val halfH = (size.height / tileScale) / 2.0

            val minTx = floor((centerWx - halfW) / TILE_PX).toInt()
            val maxTx = ceil((centerWx + halfW) / TILE_PX).toInt()
            val minTy = floor((centerWy - halfH) / TILE_PX).toInt().coerceAtLeast(0)
            val maxTy = ceil((centerWy + halfH) / TILE_PX).toInt().coerceAtMost(maxIndex - 1)

            for (ty in minTy..maxTy) {
                for (tx in minTx..maxTx) {
                    val wrappedX = ((tx % maxIndex) + maxIndex) % maxIndex
                    val key = "${tileStyle}_${tileZoom}_${wrappedX}_${ty}"
                    val drawX = (size.width / 2f) + ((tx * TILE_PX - centerWx) * tileScale).toFloat()
                    val drawY = (size.height / 2f) + ((ty * TILE_PX - centerWy) * tileScale).toFloat()
                    val dstOffset = IntOffset(drawX.roundToInt(), drawY.roundToInt())
                    val dstSize = IntSize(ceil(scaledTilePx).toInt() + 1, ceil(scaledTilePx).toInt() + 1)

                    val entry = loadedTiles[key] ?: SlippyTileCache.getEntry(key)
                    if (entry != null) {
                        drawTileEntry(
                            entry = entry,
                            tileZoom = tileZoom,
                            wrappedX = wrappedX,
                            ty = ty,
                            dstOffset = dstOffset,
                            dstSize = dstSize,
                            isDark = isDark,
                        )
                    } else {
                        // Draw cropped parent tile from cache while this tile loads
                        var drawnFallback = false
                        for (dz in 1..3) {
                            val pz = tileZoom - dz
                            if (pz < 2) break
                            val px = wrappedX shr dz
                            val py = ty shr dz
                            val pKey = "${tileStyle}_${pz}_${px}_${py}"
                            val pEntry = loadedTiles[pKey] ?: SlippyTileCache.getEntry(pKey) ?: continue
                            drawTileEntry(
                                entry = pEntry,
                                tileZoom = tileZoom,
                                wrappedX = wrappedX,
                                ty = ty,
                                dstOffset = dstOffset,
                                dstSize = dstSize,
                                isDark = isDark,
                            )
                            drawnFallback = true
                            break
                        }
                        if (!drawnFallback) {
                            // Leave ocean grid visible underneath
                        }
                    }
                }
            }

            // 3. Draw markers (selected one last so it sits cleanly on top)
            val ordered = screenPositions.sortedBy { if (it.first.id == selectedMarkerId) 1 else 0 }
            ordered.forEach { (marker, pos) ->
                if (pos.x < -60f || pos.x > size.width + 60f || pos.y < -80f || pos.y > size.height + 60f) {
                    return@forEach
                }
                val isSelected = marker.id == selectedMarkerId
                val thumb = marker.thumbnailPath?.let { loadedThumbs[it] }
                drawTravelMarker(
                    marker = marker,
                    anchor = pos,
                    isSelected = isSelected,
                    accentColor = accentColor,
                    thumbBitmap = thumb,
                )
            }
        }

        // Floating selected marker label callout
        val selectedPos = screenPositions.firstOrNull { it.first.id == selectedMarkerId }
        if (selectedPos != null) {
            val (marker, pos) = selectedPos
            if (pos.x in 20f..(canvasWidth - 20f) && pos.y in 40f..(canvasHeight - 20f)) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = palette.card.copy(alpha = 0.94f),
                    border = BorderStroke(1.dp, palette.border),
                    shadowElevation = 4.dp,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(start = 12.dp, top = 12.dp),
                ) {
                    Text(
                        text = buildString {
                            append(marker.title)
                            if (marker.subtitle.isNotBlank()) append(" • ${marker.subtitle}")
                        },
                        color = palette.title,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    )
                }
            }
        }

        // Floating zoom & fit controls (each 48.dp touch target)
        Column(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            MapControlButton(
                icon = Icons.Filled.Add,
                contentDescription = "Zoom in",
                testTag = "map_zoom_in",
                onClick = { zoom = (zoom + 1f).coerceIn(MIN_ZOOM, MAX_ZOOM) },
            )
            MapControlButton(
                icon = Icons.Filled.Remove,
                contentDescription = "Zoom out",
                testTag = "map_zoom_out",
                onClick = { zoom = (zoom - 1f).coerceIn(MIN_ZOOM, MAX_ZOOM) },
            )
            if (showFitButton && markers.isNotEmpty()) {
                MapControlButton(
                    icon = Icons.Filled.CenterFocusWeak,
                    contentDescription = "Fit all places",
                    testTag = "map_fit_all",
                    onClick = {
                        if (canvasWidth > 0f && canvasHeight > 0f) {
                            val (lat, lon, z) = computeFitView(markers, canvasWidth, canvasHeight)
                            centerLat = lat
                            centerLon = lon
                            zoom = z
                        }
                    },
                )
            }
        }

        // Loading / Offline status pill (only shown when no tiles have loaded yet)
        if (loadedTiles.isEmpty() && pendingTileRequests > 0) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = palette.card.copy(alpha = 0.88f),
                border = BorderStroke(1.dp, palette.border),
                modifier = Modifier.align(Alignment.Center),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = palette.accent,
                    )
                    Text(
                        text = "Loading map...",
                        color = palette.title,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                    )
                }
            }
        } else if (loadedTiles.isEmpty() && pendingTileRequests == 0 && tileLoadFailures > 0) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = palette.card.copy(alpha = 0.92f),
                border = BorderStroke(1.dp, palette.border),
                modifier = Modifier
                    .align(Alignment.Center)
                    .defaultMinSize(minHeight = 48.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .clickable {
                        SlippyTileCache.resetBackoff()
                        tileLoadFailures = 0
                        retryTick++
                    }
                    .testTag("map_retry_tiles"),
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Refresh,
                            contentDescription = "Retry loading map",
                            tint = palette.accent,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = "Map unavailable • Retry",
                            color = palette.title,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                    val reason = SlippyTileCache.lastErrorReason
                    if (!reason.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = reason,
                            color = palette.subtext,
                            fontSize = 10.5.sp,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            }
        }

        // Attribution badge crediting only providers currently in use
        val attributionText = remember(tileTick, tileStyle) {
            val activeSources = loadedTiles.values.map { it.source }.toSet()
            val hasEsri = activeSources.any { !it.isOsm }
            val hasOsm = activeSources.any { it.isOsm }
            val hasHot = activeSources.any { it.isHot }
            when {
                activeSources.isEmpty() -> "© Esri • OpenStreetMap"
                hasEsri && hasOsm && hasHot -> "© Esri • © OpenStreetMap • HOT"
                hasEsri && hasOsm -> "© Esri • © OpenStreetMap"
                hasEsri -> "© Esri"
                hasHot -> "© OpenStreetMap contributors • HOT"
                else -> "© OpenStreetMap contributors"
            }
        }
        Surface(
            shape = RoundedCornerShape(6.dp),
            color = palette.card.copy(alpha = 0.72f),
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(8.dp),
        ) {
            Text(
                text = attributionText,
                color = palette.subtext,
                fontSize = 9.sp,
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
            )
        }
    }
}

private fun DrawScope.drawTileEntry(
    entry: TileEntry,
    tileZoom: Int,
    wrappedX: Int,
    ty: Int,
    dstOffset: IntOffset,
    dstSize: IntSize,
    isDark: Boolean,
) {
    val shift = (tileZoom - entry.fetchedZoom).coerceAtLeast(0)
    val filter = if (isDark && entry.source.isOsm) OsmDarkColorFilter else null
    if (shift == 0) {
        drawImage(
            image = entry.bitmap.asImageBitmap(),
            dstOffset = dstOffset,
            dstSize = dstSize,
            colorFilter = filter,
        )
        entry.overlayBitmap?.let { overlay ->
            drawImage(
                image = overlay.asImageBitmap(),
                dstOffset = dstOffset,
                dstSize = dstSize,
            )
        }
    } else {
        val divisor = 1 shl shift
        val subX = wrappedX and (divisor - 1)
        val subY = ty and (divisor - 1)
        val baseW = entry.bitmap.width
        val baseH = entry.bitmap.height
        val srcW = (baseW / divisor).coerceAtLeast(1)
        val srcH = (baseH / divisor).coerceAtLeast(1)
        val srcX = (subX * srcW).coerceIn(0, (baseW - 1).coerceAtLeast(0))
        val srcY = (subY * srcH).coerceIn(0, (baseH - 1).coerceAtLeast(0))
        val clampedW = srcW.coerceIn(1, (baseW - srcX).coerceAtLeast(1))
        val clampedH = srcH.coerceIn(1, (baseH - srcY).coerceAtLeast(1))
        drawImage(
            image = entry.bitmap.asImageBitmap(),
            srcOffset = IntOffset(srcX, srcY),
            srcSize = IntSize(clampedW, clampedH),
            dstOffset = dstOffset,
            dstSize = dstSize,
            colorFilter = filter,
        )
        entry.overlayBitmap?.let { overlay ->
            val ovW = overlay.width
            val ovH = overlay.height
            val oSrcW = (ovW / divisor).coerceAtLeast(1)
            val oSrcH = (ovH / divisor).coerceAtLeast(1)
            val oSrcX = (subX * oSrcW).coerceIn(0, (ovW - 1).coerceAtLeast(0))
            val oSrcY = (subY * oSrcH).coerceIn(0, (ovH - 1).coerceAtLeast(0))
            val oClampedW = oSrcW.coerceIn(1, (ovW - oSrcX).coerceAtLeast(1))
            val oClampedH = oSrcH.coerceIn(1, (ovH - oSrcY).coerceAtLeast(1))
            drawImage(
                image = overlay.asImageBitmap(),
                srcOffset = IntOffset(oSrcX, oSrcY),
                srcSize = IntSize(oClampedW, oClampedH),
                dstOffset = dstOffset,
                dstSize = dstSize,
            )
        }
    }
}

@Composable
private fun MapControlButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    testTag: String,
    onClick: () -> Unit,
) {
    val palette = RemainderrTheme.palette
    Surface(
        shape = CircleShape,
        color = palette.card.copy(alpha = 0.94f),
        border = BorderStroke(1.dp, palette.border),
        shadowElevation = 3.dp,
        modifier = Modifier
            .size(48.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick)
            .testTag(testTag),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = palette.title,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

private fun DrawScope.drawGraticule(
    centerLat: Double,
    centerLon: Double,
    zoom: Double,
    color: Color,
) {
    val stepDeg = when {
        zoom < 3.0 -> 30.0
        zoom < 5.0 -> 15.0
        zoom < 7.0 -> 5.0
        else -> 1.0
    }
    val (cwx, cwy) = latLonToWorldPx(centerLat, centerLon, zoom)
    var lon = -180.0
    while (lon <= 180.0) {
        val (wx, _) = latLonToWorldPx(0.0, lon, zoom)
        val sx = (size.width / 2.0 + (wx - cwx)).toFloat()
        if (sx in -20f..(size.width + 20f)) {
            drawLine(color = color, start = Offset(sx, 0f), end = Offset(sx, size.height), strokeWidth = 1f)
        }
        lon += stepDeg
    }
    var lat = -75.0
    while (lat <= 75.0) {
        val (_, wy) = latLonToWorldPx(lat, 0.0, zoom)
        val sy = (size.height / 2.0 + (wy - cwy)).toFloat()
        if (sy in -20f..(size.height + 20f)) {
            drawLine(color = color, start = Offset(0f, sy), end = Offset(size.width, sy), strokeWidth = 1f)
        }
        lat += stepDeg
    }
}

private fun DrawScope.drawTravelMarker(
    marker: TravelMapMarker,
    anchor: Offset,
    isSelected: Boolean,
    accentColor: Color,
    thumbBitmap: Bitmap?,
) {
    val pinColor = when (marker.kind) {
        TravelMarkerKind.VISITED -> accentColor
        TravelMarkerKind.TO_GO_DREAM -> Color(0xFFF59E0B)     // warm amber
        TravelMarkerKind.TO_GO_PLANNING -> Color(0xFF6366F1)  // indigo
        TravelMarkerKind.TO_GO_BOOKED -> Color(0xFF10B981)    // emerald
        TravelMarkerKind.PICKER_PIN -> Color(0xFFEF4444)      // crimson pin
    }

    val scale = if (isSelected) 1.24f else 1f
    val headRadius = 13.dp.toPx() * scale
    val stemHeight = 20.dp.toPx() * scale
    val headCenter = Offset(anchor.x, anchor.y - stemHeight)

    // Subtle ground shadow
    drawOval(
        color = Color(0x40000000),
        topLeft = Offset(anchor.x - 9.dp.toPx() * scale, anchor.y - 3.dp.toPx()),
        size = Size(18.dp.toPx() * scale, 6.dp.toPx()),
    )

    // Selected pulse ring
    if (isSelected) {
        drawCircle(
            color = pinColor.copy(alpha = 0.28f),
            radius = headRadius * 1.55f,
            center = headCenter,
        )
    }

    // Teardrop pin stem
    val tail = Path().apply {
        moveTo(anchor.x, anchor.y)
        lineTo(headCenter.x - headRadius * 0.68f, headCenter.y + headRadius * 0.42f)
        lineTo(headCenter.x + headRadius * 0.68f, headCenter.y + headRadius * 0.42f)
        close()
    }
    drawPath(tail, color = pinColor)

    // Outer white ring + pin head
    drawCircle(
        color = Color.White,
        radius = headRadius + 2.2.dp.toPx(),
        center = headCenter,
    )
    drawCircle(
        color = pinColor,
        radius = headRadius,
        center = headCenter,
    )

    if (marker.kind == TravelMarkerKind.VISITED && thumbBitmap != null) {
        // Draw small rounded photo preview inside the pin head
        val innerR = headRadius - 2.dp.toPx()
        val rectSize = (innerR * 2f).roundToInt()
        drawImage(
            image = thumbBitmap.asImageBitmap(),
            dstOffset = IntOffset((headCenter.x - innerR).roundToInt(), (headCenter.y - innerR).roundToInt()),
            dstSize = IntSize(rectSize, rectSize),
        )
        drawCircle(
            color = pinColor,
            radius = innerR + 1.dp.toPx(),
            center = headCenter,
            style = Stroke(width = 2.4.dp.toPx()),
        )
    } else if (marker.kind == TravelMarkerKind.VISITED) {
        drawCircle(
            color = Color.White,
            radius = headRadius * 0.36f,
            center = headCenter,
        )
    } else if (marker.kind == TravelMarkerKind.PICKER_PIN) {
        drawCircle(
            color = Color.White,
            radius = headRadius * 0.4f,
            center = headCenter,
        )
    } else {
        // Small bookmark/flag glyph for To Go pins
        val fw = headRadius * 0.66f
        val fh = headRadius * 0.85f
        val left = headCenter.x - fw / 2f
        val top = headCenter.y - fh / 2f
        val flagPath = Path().apply {
            moveTo(left, top)
            lineTo(left + fw, top)
            lineTo(left + fw, top + fh)
            lineTo(headCenter.x, top + fh * 0.72f)
            lineTo(left, top + fh)
            close()
        }
        drawPath(flagPath, color = Color.White)
    }

    // Small count pill when multiple diary entries share the same visited place
    if (marker.badgeCount > 1) {
        val bx = headCenter.x + headRadius * 0.85f
        val by = headCenter.y - headRadius * 0.85f
        val r = 7.dp.toPx()
        drawRoundRect(
            color = Color(0xFF111827),
            topLeft = Offset(bx - r, by - r),
            size = Size(r * 2f, r * 2f),
            cornerRadius = CornerRadius(r, r),
        )
        drawCircle(color = Color.White, radius = r, center = Offset(bx, by), style = Stroke(1.dp.toPx()))
    }
}
