package com.savindu.slate.viewmodel

import android.app.Activity
import android.app.Application
import android.app.PendingIntent
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.savindu.slate.data.SlateExportManager
import com.savindu.slate.data.SlateRepository
import com.savindu.slate.model.BoardSnapshot
import com.savindu.slate.model.DefaultFavourites
import com.savindu.slate.model.DriveSyncUiState
import com.savindu.slate.model.EraserMode
import com.savindu.slate.model.PageTemplate
import com.savindu.slate.model.PenType
import com.savindu.slate.model.PlacedImageItem
import com.savindu.slate.model.SelectionMode
import com.savindu.slate.model.ShapeItem
import com.savindu.slate.model.ShapeKind
import com.savindu.slate.model.SlateDocument
import com.savindu.slate.model.SlateFolder
import com.savindu.slate.model.SlateMode
import com.savindu.slate.model.SlateSummary
import com.savindu.slate.model.StrokeItem
import com.savindu.slate.model.StrokePoint
import com.savindu.slate.model.TextBoxItem
import com.savindu.slate.model.TextWorldLayout
import com.savindu.slate.model.ToolPreset
import com.savindu.slate.model.ToolType
import com.savindu.slate.model.isDefaultUntitledSlateTitle
import com.savindu.slate.sync.DriveRestClient
import com.savindu.slate.sync.DriveSyncEngine
import com.savindu.slate.ui.canvas.CanvasSelectionHelper
import com.savindu.slate.ui.canvas.StrokeRenderer
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

enum class ActivePopover {
    NONE,
    PEN,
    ERASER,
    HIGHLIGHTER,
    TEXT,
    SHAPE,
    IMPORT_MENU,
    SHARE_MENU,
    TEMPLATE_MENU,
    BOARD_SETTINGS
}

data class HomeUiState(
    val slates: List<SlateSummary> = emptyList(),
    val folders: List<SlateFolder> = emptyList(),
    val currentFolderId: String? = null,
    val showUnfiledOnly: Boolean = false,
    val isLoading: Boolean = true,
    val isPullRefreshing: Boolean = false,
    val darkMode: Boolean = false,
    val handDrawEnabled: Boolean = false,
    val isSamsungDevice: Boolean = SlateViewModel.checkIsSamsungDevice(),
    val sPenHoldToErase: Boolean = true,
    val showHorizontalToolbar: Boolean = true,
    val driveSync: DriveSyncUiState = DriveSyncUiState(),
    val toastMessage: String? = null
) {
    val visibleFolders: List<SlateFolder>
        get() = folders
            .filter { it.parentId == currentFolderId }
            .sortedWith(compareBy<SlateFolder> { it.name.lowercase() }.thenBy { it.createdAt })

    val visibleSlates: List<SlateSummary>
        get() = slates.filter { it.folderId == currentFolderId }

    val displayedSlates: List<SlateSummary>
        get() = when {
            currentFolderId != null -> slates.filter { it.folderId == currentFolderId }
            showUnfiledOnly -> slates.filter { it.folderId == null }
            else -> slates
        }

    val unfiledSlateCount: Int
        get() = slates.count { it.folderId == null }

    val currentFolder: SlateFolder?
        get() = currentFolderId?.let { id -> folders.firstOrNull { it.id == id } }

    fun breadcrumbPath(): List<SlateFolder> {
        val targetId = currentFolderId ?: return emptyList()
        val byId = folders.associateBy { it.id }
        val chain = ArrayList<SlateFolder>()
        val visited = HashSet<String>()
        var cursor: String? = targetId
        while (cursor != null && visited.add(cursor)) {
            val f = byId[cursor] ?: break
            chain.add(f)
            cursor = f.parentId
        }
        chain.reverse()
        return chain
    }

    fun countItemsInFolder(folderId: String): Int {
        val childrenByParent = folders.groupBy { it.parentId }
        val slatesByFolder = slates.groupBy { it.folderId }
        var total = 0
        val queue = ArrayDeque<String>()
        val visited = HashSet<String>()
        queue.add(folderId)
        visited.add(folderId)
        while (queue.isNotEmpty()) {
            val fid = queue.removeFirst()
            total += slatesByFolder[fid]?.size ?: 0
            for (sub in childrenByParent[fid].orEmpty()) {
                if (visited.add(sub.id)) {
                    if (fid == folderId) total += 1 // count direct subfolder
                    queue.add(sub.id)
                }
            }
        }
        return total
    }

    fun countSlatesInFolderTree(folderId: String): Int {
        val childrenByParent = folders.groupBy { it.parentId }
        val slatesByFolder = slates.groupBy { it.folderId }
        var total = 0
        val queue = ArrayDeque<String>()
        val visited = HashSet<String>()
        queue.add(folderId)
        visited.add(folderId)
        while (queue.isNotEmpty()) {
            val fid = queue.removeFirst()
            total += slatesByFolder[fid]?.size ?: 0
            for (sub in childrenByParent[fid].orEmpty()) {
                if (visited.add(sub.id)) {
                    queue.add(sub.id)
                }
            }
        }
        return total
    }
}

data class BoardUiState(
    val slateId: String = "",
    val title: String = "Untitled Slate",
    val strokes: List<StrokeItem> = emptyList(),
    val texts: List<TextBoxItem> = emptyList(),
    val images: List<PlacedImageItem> = emptyList(),
    val shapes: List<ShapeItem> = emptyList(),
    val activeTool: ToolType = ToolType.PEN,
    val activePopover: ActivePopover = ActivePopover.NONE,

    // Pen settings
    val penType: PenType = PenType.PEN,
    val penColor: Long = 0xFF181C24L,
    val penSize: Float = 5f,
    val penOpacity: Float = 1f,

    // Highlighter settings (flat/chisel tip, default ~40% opacity)
    val highlighterColor: Long = 0xFFF59E0BL,
    val highlighterSize: Float = 24f,
    val highlighterOpacity: Float = 0.40f,

    // Eraser settings
    val eraserSize: Float = 28f,
    val eraserMode: EraserMode = EraserMode.AREA,

    // Text settings
    val textColor: Long = 0xFF181C24L,
    val textSize: Float = 22f,

    // Shape settings
    val activeShapeKind: ShapeKind = ShapeKind.ROUNDED_RECT,
    val shapeColor: Long = 0xFF181C24L,
    val shapeStrokeWidth: Float = 3.2f,
    val shapeFillAlpha: Float = 0.08f,
    val shapeFontSize: Float = 20f,

    // Customizable & moveable Favourites toolbar (vertical axis + left/right side)
    val favourites: List<ToolPreset> = DefaultFavourites,
    val activeFavouriteIndex: Int = 0,
    val isCustomizingFavourites: Boolean = false,
    val favouritesOnLeft: Boolean = false,
    val favouritesVerticalBias: Float = 0.5f,
    val showHorizontalToolbar: Boolean = true,
    val horizontalToolbarCollapsed: Boolean = false,

    // Samsung S-Pen side button action
    val isSamsungDevice: Boolean = SlateViewModel.checkIsSamsungDevice(),
    val sPenHoldToErase: Boolean = true,

    // Selection & live state
    val selectionMode: SelectionMode = SelectionMode.FREEFORM,
    val showSelectionModeBar: Boolean = false,
    val selectedTextId: String? = null,
    val editingTextId: String? = null,
    val selectedImageId: String? = null,
    val selectedShapeId: String? = null,
    val editingShapeId: String? = null,
    val selectedStrokeIds: Set<String> = emptySet(),
    val selectedTextIds: Set<String> = emptySet(),
    val selectedImageIds: Set<String> = emptySet(),
    val selectedShapeIds: Set<String> = emptySet(),
    val selectionBoundsWorld: Rect? = null,
    val isActivelyDrawing: Boolean = false,
    val fingerDraws: Boolean = false,

    // Page template & separate axis scroll locks
    val pageTemplate: PageTemplate = PageTemplate.BLANK,
    val lockHorizontalScroll: Boolean = false,
    val lockVerticalScroll: Boolean = false,

    // Viewport pan, zoom & zoom/2-finger-scroll lock
    val zoomScale: Float = 1f,
    val panOffset: Offset = Offset.Zero,
    val zoomLocked: Boolean = false,

    // History flags
    val canUndo: Boolean = false,
    val canRedo: Boolean = false,

    // Drive Sync state
    val driveSync: DriveSyncUiState = DriveSyncUiState(),

    // Pen auto-straighten & cloud backup toggles & card color
    val autoStraightenLines: Boolean = false,
    val backupEnabled: Boolean = true,
    val noteColorArgb: Long = 0L,

    // Feedback indicators
    val showSavedBadge: Boolean = false,
    val toastMessage: String? = null,
    val isExporting: Boolean = false,
    val selectedPdfQuality: SlateExportManager.PdfImageQuality = SlateExportManager.PdfImageQuality.HIGH_180,
    val pdfExportProgress: SlateExportManager.PdfExportProgress? = null
) {
    val hasLassoSelection: Boolean
        get() = selectedStrokeIds.isNotEmpty() ||
            selectedTextIds.isNotEmpty() ||
            selectedImageIds.isNotEmpty() ||
            selectedShapeIds.isNotEmpty()

    val hasCopyableSelection: Boolean
        get() = hasLassoSelection ||
            selectedImageId != null ||
            selectedTextId != null ||
            selectedShapeId != null

    fun currentBrushPreset(): ToolPreset? {
        return when (activeTool) {
            ToolType.PEN -> ToolPreset(ToolType.PEN, penColor, penSize, penOpacity, penType)
            ToolType.HIGHLIGHTER -> ToolPreset(
                ToolType.HIGHLIGHTER,
                highlighterColor,
                highlighterSize,
                highlighterOpacity
            )
            else -> null
        }
    }

    fun matchingFavouriteIndex(preset: ToolPreset? = currentBrushPreset()): Int {
        if (preset == null) return -1
        return favourites.indexOfFirst { it.matches(preset) }
    }
}

data class NoteUiState(
    val slateId: String = "",
    val content: String = "",
    val isEditMode: Boolean = false,
    val backupEnabled: Boolean = true,
    val noteColorArgb: Long = 0L,
    val canUndo: Boolean = false,
    val canRedo: Boolean = false,
    val showSavedBadge: Boolean = false,
    val toastMessage: String? = null,
    val isExporting: Boolean = false,
    val updatedAt: Long = 0L,
    val driveSync: DriveSyncUiState = DriveSyncUiState()
) {
    val wordCount: Int
        get() = content.trim().takeIf { it.isNotEmpty() }?.split(Regex("\\s+"))?.size ?: 0

    val charCount: Int
        get() = content.length
}

class SlateViewModel(application: Application) : AndroidViewModel(application) {

    private val syncEngine = DriveSyncEngine.getInstance(application.applicationContext)
    val repository: SlateRepository = syncEngine.repository

    private val _homeState = MutableStateFlow(HomeUiState())
    val homeState: StateFlow<HomeUiState> = _homeState.asStateFlow()

    private val _boardState = MutableStateFlow(BoardUiState())
    val boardState: StateFlow<BoardUiState> = _boardState.asStateFlow()

    private val _noteState = MutableStateFlow(NoteUiState())
    val noteState: StateFlow<NoteUiState> = _noteState.asStateFlow()

    private val noteUndoStack = ArrayDeque<String>()
    private val noteRedoStack = ArrayDeque<String>()
    private var noteOpenDocVersion: Long = 1L
    private var noteOpenDocFolderId: String? = null
    private var noteOpenDocFolderUpdatedAt: Long = 0L
    private var noteOpenDocNoteUpdatedAt: Long = 0L
    private var noteOpenDocColorUpdatedAt: Long = 0L
    private var noteIsDirty = false
    private var isNoteSessionActive = false
    private var activeRequestedNoteId: String = ""
    private var noteCreateJob: Job? = null
    private var noteAutoSaveJob: Job? = null
    private var noteDebouncedSaveJob: Job? = null
    private var noteSavedBadgeJob: Job? = null
    private var noteToastJob: Job? = null

    private val undoStack = ArrayDeque<BoardSnapshot>()
    private val redoStack = ArrayDeque<BoardSnapshot>()
    private val sessionDeletedItemIds = LinkedHashMap<String, Long>()
    private val textWorldLayouts = HashMap<String, TextWorldLayout>()
    private var openDocVersion: Long = 1L
    private var openDocTitleUpdatedAt: Long = 0L
    private var openDocFolderId: String? = null
    private var openDocFolderUpdatedAt: Long = 0L
    private var openDocPageTemplate: PageTemplate = PageTemplate.BLANK
    private var openDocTemplateUpdatedAt: Long = 0L
    private var openDocColorUpdatedAt: Long = 0L

    // Internal rich board clipboard (strokes, text boxes, placed images) for Hold -> Copy / Paste
    private var internalClipboardSnapshot: BoardSnapshot? = null
    private var internalClipboardCenterWorld: Offset = Offset.Zero
    private var internalClipboardCopiedAtMs: Long = 0L

    private var lineEraseSnapshotCaptured = false
    private var isDirty = false
    private var autoSaveJob: Job? = null
    private var debouncedSaveJob: Job? = null
    private var savedBadgeJob: Job? = null
    private var toastJob: Job? = null
    private var homeToastJob: Job? = null

    private var pendingPostAuthAction: (() -> Unit)? = null
    @Volatile
    private var prefsMutatedByUser = false

    init {
        viewModelScope.launch {
            val prefs = repository.loadPreferences()
            val isSamsung = checkIsSamsungDevice()
            if (!prefsMutatedByUser) {
                val isDark = prefs.darkModeOverride ?: false
                _homeState.update {
                    it.copy(
                        darkMode = isDark,
                        handDrawEnabled = prefs.handDrawEnabled,
                        isSamsungDevice = isSamsung,
                        sPenHoldToErase = prefs.sPenHoldToErase,
                        showHorizontalToolbar = prefs.showHorizontalToolbar
                    )
                }
                _boardState.update { state ->
                    val defaultInk = if (isDark) 0xFFF4F7FCL else 0xFF181C24L
                    state.copy(
                        penType = prefs.activePenType,
                        favourites = prefs.favourites,
                        activeFavouriteIndex = prefs.activeFavouriteIndex,
                        favouritesOnLeft = prefs.favouritesOnLeft,
                        favouritesVerticalBias = prefs.favouritesVerticalBias,
                        showHorizontalToolbar = prefs.showHorizontalToolbar,
                        horizontalToolbarCollapsed = prefs.horizontalToolbarCollapsed,
                        isSamsungDevice = isSamsung,
                        sPenHoldToErase = prefs.sPenHoldToErase,
                        fingerDraws = prefs.handDrawEnabled,
                        lockHorizontalScroll = prefs.lockHorizontalScroll,
                        lockVerticalScroll = prefs.lockVerticalScroll,
                        zoomLocked = prefs.zoomLocked,
                        autoStraightenLines = prefs.autoStraightenLines,
                        penColor = defaultInk,
                        textColor = defaultInk,
                        shapeColor = defaultInk
                    )
                }
            } else {
                _homeState.update { it.copy(isSamsungDevice = isSamsung) }
                _boardState.update { it.copy(isSamsungDevice = isSamsung) }
            }
            refreshSlates()
        }

        // Observe Google Drive Sync UI State
        viewModelScope.launch {
            syncEngine.uiState.collect { driveUi ->
                _homeState.update { it.copy(driveSync = driveUi) }
                _boardState.update { it.copy(driveSync = driveUi) }
                _noteState.update { it.copy(driveSync = driveUi) }
            }
        }

        // Observe Drive Sync events (subtle glass toasts & remote slate list/open-board updates)
        viewModelScope.launch {
            syncEngine.syncEvents.collect { event ->
                when (event) {
                    is DriveSyncEngine.SyncNotice.LocalSlatesUpdated -> {
                        refreshSlates()
                        reloadOpenBoardIfRemotelyUpdated()
                        reloadOpenNoteIfRemotelyUpdated()
                    }
                    is DriveSyncEngine.SyncNotice.Toast -> {
                        showHomeToast(event.message)
                        showToast(event.message)
                        showNoteToast(event.message)
                    }
                }
            }
        }
    }

    private suspend fun reloadOpenBoardIfRemotelyUpdated() {
        val currentId = _boardState.value.slateId
        if (currentId.isBlank() || isDirty || _boardState.value.isActivelyDrawing) return
        val latest = repository.loadSlate(currentId) ?: return
        if (latest.version <= openDocVersion && latest.updatedAt <= openDocTitleUpdatedAt) return
        openDocVersion = latest.version
        openDocTitleUpdatedAt = latest.titleUpdatedAt
        openDocFolderId = latest.folderId
        openDocFolderUpdatedAt = latest.folderUpdatedAt
        openDocPageTemplate = latest.pageTemplate
        openDocTemplateUpdatedAt = latest.templateUpdatedAt
        openDocColorUpdatedAt = latest.noteColorUpdatedAt
        sessionDeletedItemIds.clear()
        sessionDeletedItemIds.putAll(latest.deletedItemIds)
        _boardState.update { prev ->
            prev.copy(
                title = latest.title,
                strokes = latest.strokes,
                texts = latest.texts,
                images = latest.images,
                shapes = latest.shapes,
                pageTemplate = latest.pageTemplate,
                backupEnabled = latest.backupEnabled,
                noteColorArgb = latest.noteColorArgb
            )
        }
    }

    private suspend fun reloadOpenNoteIfRemotelyUpdated() {
        val currentId = _noteState.value.slateId
        if (currentId.isBlank() || noteIsDirty) return
        val latest = repository.loadSlate(currentId) ?: return
        if (latest.version <= noteOpenDocVersion && latest.updatedAt <= noteOpenDocNoteUpdatedAt) return
        noteOpenDocVersion = latest.version
        noteOpenDocFolderId = latest.folderId
        noteOpenDocFolderUpdatedAt = latest.folderUpdatedAt
        noteOpenDocNoteUpdatedAt = latest.noteUpdatedAt
        noteOpenDocColorUpdatedAt = latest.noteColorUpdatedAt
        _noteState.update { prev ->
            prev.copy(
                content = latest.noteText,
                updatedAt = latest.updatedAt,
                backupEnabled = latest.backupEnabled,
                noteColorArgb = latest.noteColorArgb
            )
        }
    }

    fun refreshSlates() {
        viewModelScope.launch {
            val folders = repository.listFolders()
            val list = repository.listSlates()
            val validFolderIds = folders.asSequence().map { it.id }.toHashSet()
            _homeState.update { prev ->
                val resolvedCurrent = prev.currentFolderId?.takeIf { it in validFolderIds }
                prev.copy(
                    slates = list,
                    folders = folders,
                    currentFolderId = resolvedCurrent,
                    isLoading = false
                )
            }
        }
    }

    /**
     * Called when returning to HomeScreen so remote Drive changes are reconciled immediately.
     */
    fun onHomeScreenReturned() {
        refreshSlates()
        if (_homeState.value.driveSync.isSignedIn) {
            syncEngine.requestBackgroundSync(emitToastOnError = false)
        }
    }

    /**
     * Pull-to-refresh handler on HomeScreen: syncs Drive (if signed in) and reloads slates.
     */
    fun pullToRefreshHome() {
        if (_homeState.value.isPullRefreshing) return
        viewModelScope.launch {
            _homeState.update { it.copy(isPullRefreshing = true) }
            if (_homeState.value.driveSync.isSignedIn) {
                syncEngine.syncAll(emitToastOnError = true)
            } else {
                delay(280L)
            }
            val folders = repository.listFolders()
            val list = repository.listSlates()
            val validFolderIds = folders.asSequence().map { it.id }.toHashSet()
            _homeState.update { prev ->
                prev.copy(
                    slates = list,
                    folders = folders,
                    currentFolderId = prev.currentFolderId?.takeIf { it in validFolderIds },
                    isLoading = false,
                    isPullRefreshing = false
                )
            }
        }
    }

    // --- Google Drive Sign-In & Manual Sync (drive.file) ---

    fun startDriveSignIn(
        activity: Activity,
        onLaunchConsent: (PendingIntent) -> Unit,
        onLaunchActivityConsent: (Intent) -> Unit
    ) {
        viewModelScope.launch {
            val outcome = syncEngine.startSignInOrScopeAuth(activity)
            dispatchAuthOutcome(outcome, onLaunchConsent, onLaunchActivityConsent)
        }
    }

    fun handleDriveConsentResult(
        resultCode: Int,
        data: Intent?,
        onLaunchConsent: (PendingIntent) -> Unit,
        onLaunchActivityConsent: (Intent) -> Unit
    ) {
        viewModelScope.launch {
            val outcome = syncEngine.completeConsentIntent(resultCode, data)
            dispatchAuthOutcome(outcome, onLaunchConsent, onLaunchActivityConsent)
        }
    }

    fun handleDriveFallbackActivityResult(
        resultCode: Int,
        data: Intent?,
        onLaunchConsent: (PendingIntent) -> Unit,
        onLaunchActivityConsent: (Intent) -> Unit
    ) {
        viewModelScope.launch {
            val outcome = syncEngine.completeFallbackActivityIntent(resultCode, data)
            dispatchAuthOutcome(outcome, onLaunchConsent, onLaunchActivityConsent)
        }
    }

    private fun dispatchAuthOutcome(
        outcome: DriveSyncEngine.InteractiveAuthOutcome,
        onLaunchConsent: (PendingIntent) -> Unit,
        onLaunchActivityConsent: (Intent) -> Unit
    ) {
        when (outcome) {
            is DriveSyncEngine.InteractiveAuthOutcome.LaunchConsentSheet -> {
                onLaunchConsent(outcome.pendingIntent)
            }

            is DriveSyncEngine.InteractiveAuthOutcome.LaunchActivityConsent -> {
                onLaunchActivityConsent(outcome.intent)
            }

            is DriveSyncEngine.InteractiveAuthOutcome.CompletedAndSyncing -> {
                val followUp = pendingPostAuthAction
                pendingPostAuthAction = null
                followUp?.invoke()
            }

            else -> {
                pendingPostAuthAction = null
            }
        }
    }

    fun triggerManualDriveSync(
        activity: Activity?,
        onLaunchConsent: (PendingIntent) -> Unit,
        onLaunchActivityConsent: (Intent) -> Unit
    ) {
        val drive = _homeState.value.driveSync
        if (!drive.isSignedIn) {
            if (activity != null) {
                startDriveSignIn(activity, onLaunchConsent, onLaunchActivityConsent)
            }
            return
        }
        viewModelScope.launch {
            // Check if silent token still valid; if re-consent is required and activity present, prompt cleanly
            val token = syncEngine.authManager.getValidAccessToken(
                signedInEmail = drive.signedInEmail
            )
            val pendingResolution = syncEngine.authManager.pendingResolutionIntent
            val pendingFallbackIntent = syncEngine.authManager.pendingFallbackActivityIntent
            if (token == null && pendingResolution != null) {
                onLaunchConsent(pendingResolution)
            } else if (token == null && pendingFallbackIntent != null) {
                onLaunchActivityConsent(pendingFallbackIntent)
            } else if (token == null && activity != null && syncEngine.isNetworkConnected()) {
                startDriveSignIn(activity, onLaunchConsent, onLaunchActivityConsent)
            } else {
                syncEngine.requestBackgroundSync(
                    emitToastOnError = true,
                    bypassConnectivityPrecheck = true
                )
            }
        }
    }

    fun signOutDrive() {
        viewModelScope.launch {
            syncEngine.signOut()
        }
    }

    // --- Theme & Hand Draw Preferences ---

    fun toggleDarkMode() {
        val nextDark = !_homeState.value.darkMode
        _homeState.update { it.copy(darkMode = nextDark) }
        _boardState.update { s ->
            val updatedPen = when {
                nextDark && s.penColor == 0xFF181C24L -> 0xFFF4F7FCL
                !nextDark && s.penColor == 0xFFF4F7FCL -> 0xFF181C24L
                else -> s.penColor
            }
            val updatedText = when {
                nextDark && s.textColor == 0xFF181C24L -> 0xFFF4F7FCL
                !nextDark && s.textColor == 0xFFF4F7FCL -> 0xFF181C24L
                else -> s.textColor
            }
            val updatedShape = when {
                nextDark && s.shapeColor == 0xFF181C24L -> 0xFFF4F7FCL
                !nextDark && s.shapeColor == 0xFFF4F7FCL -> 0xFF181C24L
                else -> s.shapeColor
            }
            s.copy(penColor = updatedPen, textColor = updatedText, shapeColor = updatedShape)
        }
        persistPrefs()
    }

    fun toggleHandDraw() {
        val next = !_homeState.value.handDrawEnabled
        _homeState.update { it.copy(handDrawEnabled = next) }
        _boardState.update { it.copy(fingerDraws = next) }
        persistPrefs()
    }

    fun toggleHorizontalScrollLock() {
        _boardState.update { it.copy(lockHorizontalScroll = !it.lockHorizontalScroll) }
        persistPrefs()
    }

    fun toggleVerticalScrollLock() {
        _boardState.update { it.copy(lockVerticalScroll = !it.lockVerticalScroll) }
        persistPrefs()
    }

    fun toggleZoomLock(lockedNotice: String? = null, unlockedNotice: String? = null) {
        val nextLocked = !_boardState.value.zoomLocked
        _boardState.update { it.copy(zoomLocked = nextLocked) }
        persistPrefs()
        val msg = if (nextLocked) lockedNotice else unlockedNotice
        if (!msg.isNullOrBlank()) {
            showToast(msg)
        }
    }

    fun setPageTemplate(template: PageTemplate) {
        val now = System.currentTimeMillis()
        openDocPageTemplate = template
        openDocTemplateUpdatedAt = now
        isDirty = true
        _boardState.update {
            it.copy(
                pageTemplate = template,
                activePopover = ActivePopover.NONE
            )
        }
        scheduleDebouncedSave()
    }

    fun toggleSPenHoldToErase() {
        val next = !_homeState.value.sPenHoldToErase
        _homeState.update { it.copy(sPenHoldToErase = next) }
        _boardState.update { it.copy(sPenHoldToErase = next) }
        persistPrefs()
    }

    fun updateFavouritesBarPlacement(onLeft: Boolean, verticalBias: Float) {
        val clampedBias = verticalBias.coerceIn(0f, 1f)
        _boardState.update {
            it.copy(
                favouritesOnLeft = onLeft,
                favouritesVerticalBias = clampedBias
            )
        }
        persistPrefs()
    }

    private var prefsSaveJob: kotlinx.coroutines.Job? = null

    fun cancelPendingSavesForTest() {
        prefsSaveJob?.cancel()
        autoSaveJob?.cancel()
        debouncedSaveJob?.cancel()
        noteAutoSaveJob?.cancel()
        noteDebouncedSaveJob?.cancel()
    }

    private fun persistPrefs() {
        prefsMutatedByUser = true
        val b = _boardState.value
        val h = _homeState.value
        prefsSaveJob?.cancel()
        prefsSaveJob = viewModelScope.launch {
            repository.savePreferences(
                SlateRepository.AppPreferences(
                    darkModeOverride = h.darkMode,
                    favourites = b.favourites,
                    activeFavouriteIndex = b.activeFavouriteIndex,
                    handDrawEnabled = h.handDrawEnabled,
                    lockHorizontalScroll = b.lockHorizontalScroll,
                    lockVerticalScroll = b.lockVerticalScroll,
                    zoomLocked = b.zoomLocked,
                    favouritesOnLeft = b.favouritesOnLeft,
                    favouritesVerticalBias = b.favouritesVerticalBias,
                    sPenHoldToErase = h.sPenHoldToErase,
                    activePenType = b.penType,
                    autoStraightenLines = b.autoStraightenLines,
                    showHorizontalToolbar = b.showHorizontalToolbar,
                    horizontalToolbarCollapsed = b.horizontalToolbarCollapsed
                )
            )
        }
    }

    fun toggleHorizontalToolbar() {
        val next = !_boardState.value.showHorizontalToolbar
        _homeState.update { it.copy(showHorizontalToolbar = next) }
        _boardState.update { state ->
            val dismissToolPopover = !next && state.activePopover in setOf(
                ActivePopover.PEN,
                ActivePopover.ERASER,
                ActivePopover.HIGHLIGHTER,
                ActivePopover.TEXT,
                ActivePopover.SHAPE
            )
            state.copy(
                showHorizontalToolbar = next,
                activePopover = if (dismissToolPopover) ActivePopover.NONE else state.activePopover
            )
        }
        persistPrefs()
    }

    fun toggleHorizontalToolbarCollapsed() {
        val next = !_boardState.value.horizontalToolbarCollapsed
        _boardState.update { state ->
            val dismissToolPopover = next && state.activePopover in setOf(
                ActivePopover.PEN,
                ActivePopover.ERASER,
                ActivePopover.HIGHLIGHTER,
                ActivePopover.TEXT,
                ActivePopover.SHAPE
            )
            state.copy(
                horizontalToolbarCollapsed = next,
                activePopover = if (dismissToolPopover) ActivePopover.NONE else state.activePopover
            )
        }
        persistPrefs()
    }

    fun toggleAutoStraighten() {
        val next = !_boardState.value.autoStraightenLines
        _boardState.update { it.copy(autoStraightenLines = next) }
        persistPrefs()
        showToast(if (next) "Auto-straighten lines on" else "Auto-straighten lines off")
    }

    fun toggleCurrentSlateBackup() {
        val currentId = _boardState.value.slateId
        if (currentId.isBlank()) return
        val next = !_boardState.value.backupEnabled
        _boardState.update { it.copy(backupEnabled = next) }
        viewModelScope.launch {
            repository.setSlateBackupEnabled(currentId, next)
            isDirty = true
            scheduleDebouncedSave()
            refreshSlates()
        }
        showToast(if (next) "Drive backup enabled for this slate" else "Drive backup disabled for this slate")
    }

    fun toggleSlateBackup(slateId: String) {
        val current = repository.isSlateBackupEnabled(slateId)
        val next = !current
        viewModelScope.launch {
            repository.setSlateBackupEnabled(slateId, next)
            if (_boardState.value.slateId == slateId) {
                _boardState.update { it.copy(backupEnabled = next) }
            }
            if (_noteState.value.slateId == slateId) {
                _noteState.update { it.copy(backupEnabled = next) }
            }
            refreshSlates()
        }
        showHomeToast(if (next) "Drive backup turned on" else "Drive backup turned off")
    }

    fun setNoteColorFromHome(slateId: String, colorArgb: Long) {
        viewModelScope.launch {
            val updated = repository.setNoteCardColor(slateId, colorArgb)
            if (updated != null) {
                if (_noteState.value.slateId == slateId) {
                    noteOpenDocColorUpdatedAt = updated.noteColorUpdatedAt
                    noteOpenDocVersion = max(noteOpenDocVersion, updated.version)
                    _noteState.update { it.copy(noteColorArgb = updated.noteColorArgb) }
                }
                if (_boardState.value.slateId == slateId) {
                    openDocColorUpdatedAt = updated.noteColorUpdatedAt
                    openDocVersion = max(openDocVersion, updated.version)
                    _boardState.update { it.copy(noteColorArgb = updated.noteColorArgb) }
                }
                syncEngine.onLocalSlateSaved(slateId)
            }
            refreshSlates()
        }
    }


    // --- Folder Explorer & Slate Lifecycle ---

    fun openFolder(folderId: String?) {
        _homeState.update { prev ->
            val valid = folderId?.takeIf { id -> prev.folders.any { it.id == id } }
            prev.copy(currentFolderId = valid, showUnfiledOnly = false)
        }
    }

    fun openUnfiledSlates() {
        _homeState.update { prev ->
            prev.copy(currentFolderId = null, showUnfiledOnly = true)
        }
    }

    fun navigateUpFolder(): Boolean {
        val state = _homeState.value
        if (state.currentFolderId == null && state.showUnfiledOnly) {
            _homeState.update { it.copy(showUnfiledOnly = false) }
            return true
        }
        val current = state.currentFolder ?: return false
        _homeState.update { it.copy(currentFolderId = current.parentId, showUnfiledOnly = false) }
        return true
    }

    fun createFolderFromHome(
        name: String,
        parentId: String? = _homeState.value.currentFolderId,
        onCreated: ((SlateFolder) -> Unit)? = null
    ) {
        viewModelScope.launch {
            val created = repository.createFolder(name, parentId)
            val folders = repository.listFolders()
            val list = repository.listSlates()
            _homeState.update {
                it.copy(folders = folders, slates = list, isLoading = false)
            }
            onCreated?.invoke(created)
        }
    }

    fun renameFolderFromHome(folderId: String, newName: String) {
        viewModelScope.launch {
            repository.renameFolder(folderId, newName)
            refreshSlates()
        }
    }

    fun moveFolderFromHome(
        folderId: String,
        targetParentId: String?,
        movedMessageTemplate: String,
        invalidMoveMessage: String,
        rootLabel: String
    ) {
        viewModelScope.launch {
            val moved = repository.moveFolder(folderId, targetParentId)
            if (!moved) {
                showHomeToast(invalidMoveMessage)
                return@launch
            }
            val folders = repository.listFolders()
            val list = repository.listSlates()
            _homeState.update { it.copy(folders = folders, slates = list) }
            val destName = targetParentId?.let { tid ->
                folders.firstOrNull { it.id == tid }?.name
            } ?: rootLabel
            showHomeToast(String.format(movedMessageTemplate, destName))
        }
    }

    fun deleteFolderFromHome(folderId: String, deletedNotice: String) {
        viewModelScope.launch {
            val deletedFolder = _homeState.value.folders.firstOrNull { it.id == folderId }
            val fallbackParent = deletedFolder?.parentId
            val affectedSlateIds = repository.deleteFolder(folderId)
            for (sId in affectedSlateIds) {
                syncEngine.onLocalSlateSaved(sId)
            }
            val folders = repository.listFolders()
            val list = repository.listSlates()
            val validIds = folders.asSequence().map { it.id }.toHashSet()
            _homeState.update { prev ->
                val nextCurrent = if (prev.currentFolderId == folderId ||
                    (prev.currentFolderId != null && prev.currentFolderId !in validIds)
                ) {
                    fallbackParent?.takeIf { it in validIds }
                } else {
                    prev.currentFolderId
                }
                prev.copy(
                    folders = folders,
                    slates = list,
                    currentFolderId = nextCurrent
                )
            }
            showHomeToast(deletedNotice)
        }
    }

    fun moveSlateToFolderFromHome(
        slateId: String,
        targetFolderId: String?,
        movedMessageTemplate: String,
        rootLabel: String
    ) {
        viewModelScope.launch {
            val ok = repository.moveSlateToFolder(slateId, targetFolderId)
            if (!ok) return@launch
            if (_boardState.value.slateId == slateId) {
                openDocFolderId = targetFolderId
                openDocFolderUpdatedAt = System.currentTimeMillis()
            }
            syncEngine.onLocalSlateSaved(slateId)
            val folders = repository.listFolders()
            val list = repository.listSlates()
            _homeState.update { it.copy(folders = folders, slates = list) }
            val destName = targetFolderId?.let { tid ->
                folders.firstOrNull { it.id == tid }?.name
            } ?: rootLabel
            showHomeToast(String.format(movedMessageTemplate, destName))
        }
    }

    fun createAndOpenSlate(onCreated: (String) -> Unit) {
        viewModelScope.launch {
            debouncedSaveJob?.cancel()
            val targetFolderId = _homeState.value.currentFolderId
            if (_boardState.value.slateId.isNotEmpty() && isDirty) {
                saveCurrentBoardInternal(showBadge = false)
            }
            val doc = repository.createNewSlate(
                defaultTitle = "Untitled Slate",
                folderId = targetFolderId,
                mode = SlateMode.CANVAS
            )
            syncEngine.onLocalSlateSaved(doc.id)
            refreshSlates()
            onCreated(doc.id)
        }
    }

    fun createAndOpenNote(onCreated: (String) -> Unit) {
        if (noteCreateJob?.isActive == true) return
        noteCreateJob = viewModelScope.launch {
            noteDebouncedSaveJob?.cancel()
            noteAutoSaveJob?.cancel()
            val targetFolderId = _homeState.value.currentFolderId
            if (_noteState.value.slateId.isNotEmpty() && noteIsDirty) {
                val dirtySnapshot = buildCurrentNoteDocumentSnapshot()
                noteIsDirty = false
                val savedPrev = repository.saveSlate(dirtySnapshot, isDarkCanvas = _homeState.value.darkMode)
                syncEngine.onLocalSlateSaved(savedPrev.id)
            }
            val doc = repository.createNewSlate(
                defaultTitle = "",
                folderId = targetFolderId,
                mode = SlateMode.NOTE
            )
            noteUndoStack.clear()
            noteRedoStack.clear()
            noteOpenDocVersion = doc.version
            noteOpenDocFolderId = doc.folderId
            noteOpenDocFolderUpdatedAt = doc.folderUpdatedAt
            noteOpenDocNoteUpdatedAt = doc.noteUpdatedAt
            noteOpenDocColorUpdatedAt = doc.noteColorUpdatedAt
            noteIsDirty = false
            isNoteSessionActive = true
            activeRequestedNoteId = doc.id

            _noteState.value = NoteUiState(
                slateId = doc.id,
                content = doc.noteText,
                isEditMode = true,
                backupEnabled = doc.backupEnabled,
                noteColorArgb = doc.noteColorArgb,
                canUndo = false,
                canRedo = false,
                showSavedBadge = false,
                toastMessage = null,
                isExporting = false,
                updatedAt = doc.updatedAt,
                driveSync = _homeState.value.driveSync
            )
            startNoteAutoSaveLoop()
            syncEngine.onLocalSlateSaved(doc.id)
            refreshSlates()
            onCreated(doc.id)
        }
    }

    fun renameSlateFromHome(slateId: String, newTitle: String) {
        viewModelScope.launch {
            repository.renameSlate(slateId, newTitle)
            syncEngine.onLocalSlateSaved(slateId)
            refreshSlates()
        }
    }

    fun deleteSlateFromHome(slateId: String) {
        viewModelScope.launch {
            repository.deleteSlate(slateId)
            syncEngine.onLocalSlateDeleted(slateId)
            refreshSlates()
        }
    }

    fun openBoard(slateId: String) {
        if (_boardState.value.slateId == slateId) {
            startAutoSaveLoop()
            return
        }
        _boardState.update { prev ->
            prev.copy(
                activePopover = ActivePopover.NONE,
                showSelectionModeBar = false
            )
        }
        viewModelScope.launch {
            debouncedSaveJob?.cancel()
            val existedBefore = repository.doesSlateExist(slateId)
            val doc = repository.loadSlate(slateId) ?: repository.createNewSlate("Untitled Slate")
            if (!existedBefore) {
                syncEngine.onLocalSlateSaved(doc.id)
            }
            undoStack.clear()
            redoStack.clear()
            sessionDeletedItemIds.clear()
            sessionDeletedItemIds.putAll(doc.deletedItemIds)
            textWorldLayouts.clear()
            openDocVersion = doc.version
            openDocTitleUpdatedAt = doc.titleUpdatedAt
            openDocFolderId = doc.folderId
            openDocFolderUpdatedAt = doc.folderUpdatedAt
            openDocPageTemplate = doc.pageTemplate
            openDocTemplateUpdatedAt = doc.templateUpdatedAt
            openDocColorUpdatedAt = doc.noteColorUpdatedAt
            isDirty = false

            val isDark = _homeState.value.darkMode
            val defaultInk = if (isDark) 0xFFF4F7FCL else 0xFF181C24L

            _boardState.update { prev ->
                prev.copy(
                    slateId = doc.id,
                    title = doc.title,
                    strokes = doc.strokes,
                    texts = doc.texts,
                    images = doc.images,
                    shapes = doc.shapes,
                    pageTemplate = doc.pageTemplate,
                    selectedTextId = null,
                    editingTextId = null,
                    selectedImageId = null,
                    selectedShapeId = null,
                    editingShapeId = null,
                    selectedStrokeIds = emptySet(),
                    selectedTextIds = emptySet(),
                    selectedImageIds = emptySet(),
                    selectedShapeIds = emptySet(),
                    selectionBoundsWorld = null,
                    isCustomizingFavourites = false,
                    isActivelyDrawing = false,
                    zoomScale = 1f,
                    panOffset = Offset.Zero,
                    canUndo = false,
                    canRedo = false,
                    penColor = if (prev.penColor == 0xFF181C24L || prev.penColor == 0xFFF4F7FCL) defaultInk else prev.penColor,
                    textColor = if (prev.textColor == 0xFF181C24L || prev.textColor == 0xFFF4F7FCL) defaultInk else prev.textColor,
                    shapeColor = if (prev.shapeColor == 0xFF181C24L || prev.shapeColor == 0xFFF4F7FCL) defaultInk else prev.shapeColor,
                    backupEnabled = doc.backupEnabled,
                    noteColorArgb = doc.noteColorArgb
                )
            }
            startAutoSaveLoop()
        }
    }

    private fun startAutoSaveLoop() {
        autoSaveJob?.cancel()
        autoSaveJob = viewModelScope.launch {
            while (true) {
                delay(60_000L) // Safety periodic autosave fallback while editing
                if (_boardState.value.slateId.isNotEmpty() && isDirty) {
                    saveCurrentBoardInternal(showBadge = true)
                }
            }
        }
    }

    /**
     * Debounced autosave (2.5s after last board edit) so strokes, notes, and images drawn on newly
     * created or open slates are persisted to disk and synced to Google Drive promptly without
     * blocking active drawing.
     */
    private fun scheduleDebouncedSave() {
        debouncedSaveJob?.cancel()
        debouncedSaveJob = viewModelScope.launch {
            delay(2_500L)
            while (_boardState.value.isActivelyDrawing) {
                delay(300L)
            }
            if (_boardState.value.slateId.isNotEmpty() && isDirty) {
                saveCurrentBoardInternal(showBadge = false)
                refreshSlates()
            }
        }
    }

    fun stopBoardSessionAndSave() {
        autoSaveJob?.cancel()
        autoSaveJob = null
        debouncedSaveJob?.cancel()
        debouncedSaveJob = null
        val current = _boardState.value
        if (current.slateId.isEmpty()) return
        viewModelScope.launch {
            if (isDirty) {
                saveCurrentBoardInternal(showBadge = true)
            } else {
                // Ensure newly created untouched slates also sync if not yet uploaded
                syncEngine.onLocalSlateSaved(current.slateId)
            }
            refreshSlates()
        }
    }

    fun triggerImmediateSave(showBadge: Boolean = true) {
        if (_boardState.value.slateId.isEmpty()) return
        debouncedSaveJob?.cancel()
        debouncedSaveJob = null
        viewModelScope.launch {
            if (isDirty) {
                saveCurrentBoardInternal(showBadge = showBadge)
            }
            refreshSlates()
        }
    }

    private suspend fun saveCurrentBoardInternal(showBadge: Boolean) {
        val s = _boardState.value
        if (s.slateId.isEmpty()) return
        val cleanedTexts = s.texts.filter { it.text.isNotBlank() || it.id == s.editingTextId }
        val now = System.currentTimeMillis()
        val doc = SlateDocument(
            id = s.slateId,
            title = s.title.trim().ifEmpty { "Untitled Slate" },
            updatedAt = now,
            strokes = s.strokes,
            texts = cleanedTexts,
            images = s.images,
            shapes = s.shapes,
            version = openDocVersion,
            titleUpdatedAt = openDocTitleUpdatedAt,
            deletedItemIds = HashMap(sessionDeletedItemIds),
            folderId = openDocFolderId,
            folderUpdatedAt = openDocFolderUpdatedAt,
            pageTemplate = s.pageTemplate,
            templateUpdatedAt = openDocTemplateUpdatedAt,
            backupEnabled = s.backupEnabled,
            noteColorArgb = s.noteColorArgb,
            noteColorUpdatedAt = openDocColorUpdatedAt
        )
        val saved = repository.saveSlate(doc, isDarkCanvas = _homeState.value.darkMode)
        openDocVersion = saved.version
        openDocTitleUpdatedAt = saved.titleUpdatedAt
        openDocFolderId = saved.folderId
        openDocFolderUpdatedAt = saved.folderUpdatedAt
        openDocPageTemplate = saved.pageTemplate
        openDocTemplateUpdatedAt = saved.templateUpdatedAt
        openDocColorUpdatedAt = saved.noteColorUpdatedAt
        sessionDeletedItemIds.clear()
        sessionDeletedItemIds.putAll(saved.deletedItemIds)
        isDirty = false

        // Trigger Google Drive sync after autosave / save (queues via WorkManager if offline)
        syncEngine.onLocalSlateSaved(saved.id)

        if (showBadge) {
            triggerSavedIndicator()
        }
    }

    private fun triggerSavedIndicator() {
        savedBadgeJob?.cancel()
        _boardState.update { it.copy(showSavedBadge = true) }
        savedBadgeJob = viewModelScope.launch {
            delay(1800L)
            _boardState.update { it.copy(showSavedBadge = false) }
        }
    }

    fun showToast(msg: String) {
        toastJob?.cancel()
        _boardState.update { it.copy(toastMessage = msg) }
        toastJob = viewModelScope.launch {
            delay(2500L)
            _boardState.update { it.copy(toastMessage = null) }
        }
    }

    fun showHomeToast(msg: String) {
        homeToastJob?.cancel()
        _homeState.update { it.copy(toastMessage = msg) }
        homeToastJob = viewModelScope.launch {
            delay(2600L)
            _homeState.update { it.copy(toastMessage = null) }
        }
    }

    /**
     * Automatically clears default placeholder titles ("Untitled Slate" / "Untitled Slide")
     * when the user begins renaming on the board so they can immediately type a new title.
     */
    fun beginTitleEdit() {
        val current = _boardState.value
        if (isDefaultUntitledSlateTitle(current.title)) {
            _boardState.update { it.copy(title = "") }
        }
    }

    fun updateBoardTitle(newTitle: String) {
        openDocTitleUpdatedAt = System.currentTimeMillis()
        _boardState.update { it.copy(title = newTitle) }
        isDirty = true
        scheduleDebouncedSave()
    }

    fun commitTitleEdit() {
        val current = _boardState.value
        val clean = current.title.trim().ifEmpty { "Untitled Slate" }
        openDocTitleUpdatedAt = System.currentTimeMillis()
        _boardState.update { it.copy(title = clean) }
        isDirty = true
        triggerImmediateSave(showBadge = true)
    }

    // --- Tool & Popover Management ---

    fun onToolTapped(tool: ToolType) {
        _boardState.update { s ->
            if (s.activeTool == tool) {
                if (tool == ToolType.SELECT) {
                    s.copy(
                        showSelectionModeBar = !s.showSelectionModeBar,
                        activePopover = ActivePopover.NONE
                    )
                } else {
                    val targetPopover = when (tool) {
                        ToolType.PEN -> ActivePopover.PEN
                        ToolType.ERASER -> ActivePopover.ERASER
                        ToolType.HIGHLIGHTER -> ActivePopover.HIGHLIGHTER
                        ToolType.TEXT -> ActivePopover.TEXT
                        ToolType.SHAPE -> ActivePopover.SHAPE
                        ToolType.SELECT -> ActivePopover.NONE
                    }
                    s.copy(
                        showSelectionModeBar = false,
                        activePopover = if (targetPopover == ActivePopover.NONE || s.activePopover == targetPopover) {
                            ActivePopover.NONE
                        } else {
                            targetPopover
                        }
                    )
                }
            } else {
                s.copy(
                    activeTool = tool,
                    showSelectionModeBar = false,
                    activePopover = ActivePopover.NONE,
                    isCustomizingFavourites = false,
                    selectedImageId = null,
                    selectedStrokeIds = if (tool != ToolType.SELECT) emptySet() else s.selectedStrokeIds,
                    selectedTextIds = if (tool != ToolType.SELECT) emptySet() else s.selectedTextIds,
                    selectedImageIds = if (tool != ToolType.SELECT) emptySet() else s.selectedImageIds,
                    selectedShapeIds = if (tool != ToolType.SELECT) emptySet() else s.selectedShapeIds,
                    selectionBoundsWorld = if (tool != ToolType.SELECT) null else s.selectionBoundsWorld,
                    editingTextId = if (tool != ToolType.TEXT) null else s.editingTextId,
                    selectedTextId = if (tool != ToolType.TEXT) null else s.selectedTextId,
                    editingShapeId = if (tool != ToolType.SHAPE) null else s.editingShapeId,
                    selectedShapeId = if (tool != ToolType.SHAPE) null else s.selectedShapeId
                )
            }
        }
    }

    fun setSelectionMode(mode: SelectionMode) {
        _boardState.update { s ->
            s.copy(
                selectionMode = mode,
                activePopover = ActivePopover.NONE
            )
        }
    }

    fun updateTextWorldLayout(textId: String, layout: TextWorldLayout) {
        textWorldLayouts[textId] = layout
    }

    fun togglePopover(popover: ActivePopover) {
        _boardState.update { s ->
            s.copy(
                activePopover = if (s.activePopover == popover) ActivePopover.NONE else popover,
                showSelectionModeBar = false,
                isCustomizingFavourites = false
            )
        }
    }

    fun dismissPopoversAndSelections() {
        _boardState.update { s ->
            val filteredTexts = s.texts.filter { it.text.isNotBlank() }
            s.copy(
                texts = filteredTexts,
                activePopover = ActivePopover.NONE,
                showSelectionModeBar = false,
                isCustomizingFavourites = false,
                selectedImageId = null,
                selectedTextId = null,
                editingTextId = null,
                selectedShapeId = null,
                editingShapeId = null,
                selectedStrokeIds = emptySet(),
                selectedTextIds = emptySet(),
                selectedImageIds = emptySet(),
                selectedShapeIds = emptySet(),
                selectionBoundsWorld = null
            )
        }
    }

    fun clearLassoSelection() {
        _boardState.update { s ->
            s.copy(
                selectedStrokeIds = emptySet(),
                selectedTextIds = emptySet(),
                selectedImageIds = emptySet(),
                selectedShapeIds = emptySet(),
                selectionBoundsWorld = null
            )
        }
    }

    fun updatePenSettings(
        penType: PenType? = null,
        color: Long? = null,
        size: Float? = null,
        opacity: Float? = null
    ) {
        var penTypeChanged = false
        _boardState.update { s ->
            val nextType = penType ?: s.penType
            penTypeChanged = nextType != s.penType
            val nextColor = color ?: s.penColor
            val nextSize = (size ?: s.penSize).coerceIn(1.5f, 42f)
            val nextOpacity = (opacity ?: s.penOpacity).coerceIn(0.1f, 1f)
            val candidate = ToolPreset(ToolType.PEN, nextColor, nextSize, nextOpacity, nextType)
            val matchedIdx = s.favourites.indexOfFirst { it.matches(candidate) }
            s.copy(
                penType = nextType,
                penColor = nextColor,
                penSize = nextSize,
                penOpacity = nextOpacity,
                activeFavouriteIndex = matchedIdx
            )
        }
        if (penTypeChanged) {
            persistPrefs()
        }
    }

    fun updateHighlighterSettings(color: Long? = null, size: Float? = null, opacity: Float? = null) {
        _boardState.update { s ->
            val nextColor = color ?: s.highlighterColor
            val nextSize = (size ?: s.highlighterSize).coerceIn(8f, 64f)
            val nextOpacity = (opacity ?: s.highlighterOpacity).coerceIn(0.1f, 0.85f)
            val candidate = ToolPreset(ToolType.HIGHLIGHTER, nextColor, nextSize, nextOpacity)
            val matchedIdx = s.favourites.indexOfFirst { it.matches(candidate) }
            s.copy(
                highlighterColor = nextColor,
                highlighterSize = nextSize,
                highlighterOpacity = nextOpacity,
                activeFavouriteIndex = matchedIdx
            )
        }
    }

    fun updateEraserSettings(size: Float? = null, mode: EraserMode? = null) {
        _boardState.update { s ->
            s.copy(
                eraserSize = (size ?: s.eraserSize).coerceIn(6f, 80f),
                eraserMode = mode ?: s.eraserMode
            )
        }
    }

    fun setFingerDraws(enabled: Boolean) {
        _homeState.update { it.copy(handDrawEnabled = enabled) }
        _boardState.update { it.copy(fingerDraws = enabled) }
        persistPrefs()
    }

    fun updateTextSettings(color: Long? = null, fontSize: Float? = null) {
        val now = System.currentTimeMillis()
        _boardState.update { s ->
            val nextColor = color ?: s.textColor
            val nextSize = (fontSize ?: s.textSize).coerceIn(14f, 64f)
            val targetId = s.selectedTextId ?: s.editingTextId
            val updatedTexts = if (targetId != null) {
                isDirty = true
                s.texts.map { t ->
                    if (t.id == targetId) {
                        t.copy(colorArgb = nextColor, fontSize = nextSize, updatedAt = now)
                    } else t
                }
            } else {
                s.texts
            }
            s.copy(
                textColor = nextColor,
                textSize = nextSize,
                texts = updatedTexts
            )
        }
        if (isDirty) {
            scheduleDebouncedSave()
        }
    }

    fun updateShapeSettings(
        kind: ShapeKind? = null,
        color: Long? = null,
        strokeWidth: Float? = null,
        fillAlpha: Float? = null,
        fontSize: Float? = null
    ) {
        val now = System.currentTimeMillis()
        var modifiedSelectedShape = false
        _boardState.update { s ->
            val nextKind = kind ?: s.activeShapeKind
            val nextColor = color ?: s.shapeColor
            val nextStroke = (strokeWidth ?: s.shapeStrokeWidth).coerceIn(1.5f, 16f)
            val nextFill = (fillAlpha ?: s.shapeFillAlpha).coerceIn(0f, 0.65f)
            val nextFont = (fontSize ?: s.shapeFontSize).coerceIn(12f, 48f)
            val targetId = s.selectedShapeId ?: s.editingShapeId
            val updatedShapes = if (targetId != null) {
                modifiedSelectedShape = true
                isDirty = true
                s.shapes.map { sh ->
                    if (sh.id == targetId) {
                        sh.copy(
                            kind = kind ?: sh.kind,
                            strokeColorArgb = color ?: sh.strokeColorArgb,
                            textColorArgb = color ?: sh.textColorArgb,
                            strokeWidth = if (strokeWidth != null) nextStroke else sh.strokeWidth,
                            fillAlpha = if (fillAlpha != null) nextFill else sh.fillAlpha,
                            fontSize = if (fontSize != null) nextFont else sh.fontSize,
                            updatedAt = now
                        )
                    } else {
                        sh
                    }
                }
            } else {
                s.shapes
            }
            s.copy(
                activeShapeKind = nextKind,
                shapeColor = nextColor,
                shapeStrokeWidth = nextStroke,
                shapeFillAlpha = nextFill,
                shapeFontSize = nextFont,
                shapes = updatedShapes
            )
        }
        if (modifiedSelectedShape) {
            scheduleDebouncedSave()
        }
    }

    // --- Customizable Favourites Capsule ---

    companion object {
        const val MAX_FAVOURITES = 8

        fun checkIsSamsungDevice(
            manufacturer: String? = Build.MANUFACTURER,
            brand: String? = Build.BRAND
        ): Boolean {
            return manufacturer?.equals("samsung", ignoreCase = true) == true ||
                brand?.equals("samsung", ignoreCase = true) == true
        }
    }

    fun toggleCustomizeFavourites() {
        _boardState.update { s ->
            s.copy(isCustomizingFavourites = !s.isCustomizingFavourites)
        }
    }

    fun selectFavouriteSlot(index: Int) {
        val s = _boardState.value
        val preset = s.favourites.getOrNull(index) ?: return
        _boardState.update { state ->
            when (preset.tool) {
                ToolType.HIGHLIGHTER -> state.copy(
                    activeTool = ToolType.HIGHLIGHTER,
                    highlighterColor = preset.colorArgb,
                    highlighterSize = preset.size,
                    highlighterOpacity = preset.opacity,
                    activeFavouriteIndex = index,
                    activePopover = ActivePopover.NONE,
                    selectedShapeId = null,
                    editingShapeId = null,
                    selectedStrokeIds = emptySet(),
                    selectedTextIds = emptySet(),
                    selectedImageIds = emptySet(),
                    selectedShapeIds = emptySet(),
                    selectionBoundsWorld = null
                )
                else -> state.copy(
                    activeTool = ToolType.PEN,
                    penType = preset.penType,
                    penColor = preset.colorArgb,
                    penSize = preset.size,
                    penOpacity = preset.opacity,
                    activeFavouriteIndex = index,
                    activePopover = ActivePopover.NONE,
                    selectedShapeId = null,
                    editingShapeId = null,
                    selectedStrokeIds = emptySet(),
                    selectedTextIds = emptySet(),
                    selectedImageIds = emptySet(),
                    selectedShapeIds = emptySet(),
                    selectionBoundsWorld = null
                )
            }
        }
        persistPrefs()
    }

    /**
     * Adds the currently configured Pen (or Highlighter) preset to Favourites, or removes it if
     * already present when toggled from the Add/Remove button.
     */
    fun addCurrentPenToFavourites(
        addedMessage: String,
        removedMessage: String,
        limitMessage: String
    ) {
        val s = _boardState.value
        val preset = when (s.activeTool) {
            ToolType.HIGHLIGHTER -> ToolPreset(
                tool = ToolType.HIGHLIGHTER,
                colorArgb = s.highlighterColor,
                size = s.highlighterSize,
                opacity = s.highlighterOpacity
            )
            else -> ToolPreset(
                tool = ToolType.PEN,
                colorArgb = s.penColor,
                size = s.penSize,
                opacity = s.penOpacity,
                penType = s.penType
            )
        }

        val existingIdx = s.favourites.indexOfFirst { it.matches(preset) }
        if (existingIdx >= 0) {
            removeFavouriteSlot(existingIdx, removedMessage)
            return
        }
        if (s.favourites.size >= MAX_FAVOURITES) {
            showToast(limitMessage)
            return
        }

        val updated = s.favourites + preset
        val newIndex = updated.lastIndex
        _boardState.update {
            it.copy(
                favourites = updated,
                activeFavouriteIndex = newIndex,
                activeTool = preset.tool
            )
        }
        persistPrefs()
        showToast(addedMessage)
    }

    fun removeFavouriteSlot(index: Int, removedMessage: String? = null) {
        val s = _boardState.value
        if (index !in s.favourites.indices) return
        val updated = s.favourites.toMutableList().apply { removeAt(index) }
        val nextActive = when {
            updated.isEmpty() -> -1
            s.activeFavouriteIndex == index -> -1
            s.activeFavouriteIndex > index -> s.activeFavouriteIndex - 1
            else -> s.activeFavouriteIndex.coerceAtMost(updated.lastIndex)
        }
        _boardState.update {
            it.copy(
                favourites = updated,
                activeFavouriteIndex = nextActive,
                isCustomizingFavourites = if (updated.isEmpty()) false else it.isCustomizingFavourites
            )
        }
        persistPrefs()
        if (removedMessage != null) {
            showToast(removedMessage)
        }
    }

    fun saveCurrentToFavouriteSlot(index: Int, savedMessage: String) {
        val s = _boardState.value
        if (index !in s.favourites.indices) return
        val preset = when (s.activeTool) {
            ToolType.HIGHLIGHTER -> ToolPreset(
                tool = ToolType.HIGHLIGHTER,
                colorArgb = s.highlighterColor,
                size = s.highlighterSize,
                opacity = s.highlighterOpacity
            )
            else -> ToolPreset(
                tool = ToolType.PEN,
                colorArgb = s.penColor,
                size = s.penSize,
                opacity = s.penOpacity,
                penType = s.penType
            )
        }
        val updated = s.favourites.toMutableList().apply {
            this[index] = preset
        }
        _boardState.update {
            it.copy(
                favourites = updated,
                activeFavouriteIndex = index,
                activeTool = preset.tool
            )
        }
        persistPrefs()
        showToast(savedMessage)
    }

    // --- Undo / Redo ---

    private fun pushUndoSnapshot() {
        val s = _boardState.value
        if (undoStack.size >= 50) {
            undoStack.removeFirst()
        }
        undoStack.addLast(BoardSnapshot(s.strokes, s.texts, s.images, s.shapes))
        redoStack.clear()
        updateHistoryFlags()
    }

    private fun updateHistoryFlags() {
        _boardState.update {
            it.copy(
                canUndo = undoStack.isNotEmpty(),
                canRedo = redoStack.isNotEmpty()
            )
        }
    }

    fun undo() {
        if (undoStack.isEmpty()) return
        val current = _boardState.value
        val now = System.currentTimeMillis()
        redoStack.addLast(BoardSnapshot(current.strokes, current.texts, current.images, current.shapes))
        val prev = undoStack.removeLast()

        // Track tombstones for items removed by undo and refresh timestamps for restored items
        val prevStrokeIds = prev.strokes.asSequence().map { it.id }.toHashSet()
        val prevTextIds = prev.texts.asSequence().map { it.id }.toHashSet()
        val prevImgIds = prev.images.asSequence().map { it.id }.toHashSet()
        val prevShapeIds = prev.shapes.asSequence().map { it.id }.toHashSet()
        current.strokes.forEach { if (it.id !in prevStrokeIds) sessionDeletedItemIds[it.id] = now }
        current.texts.forEach { if (it.id !in prevTextIds) sessionDeletedItemIds[it.id] = now }
        current.images.forEach { if (it.id !in prevImgIds) sessionDeletedItemIds[it.id] = now }
        current.shapes.forEach { if (it.id !in prevShapeIds) sessionDeletedItemIds[it.id] = now }

        val restoredStrokes = prev.strokes.map { s ->
            if (sessionDeletedItemIds.remove(s.id) != null) s.copy(updatedAt = now) else s
        }
        val restoredTexts = prev.texts.map { t ->
            if (sessionDeletedItemIds.remove(t.id) != null) t.copy(updatedAt = now) else t
        }
        val restoredImages = prev.images.map { img ->
            if (sessionDeletedItemIds.remove(img.id) != null) img.copy(updatedAt = now) else img
        }
        val restoredShapes = prev.shapes.map { sh ->
            if (sessionDeletedItemIds.remove(sh.id) != null) sh.copy(updatedAt = now) else sh
        }

        isDirty = true
        _boardState.update {
            it.copy(
                strokes = restoredStrokes,
                texts = restoredTexts,
                images = restoredImages,
                shapes = restoredShapes,
                canUndo = undoStack.isNotEmpty(),
                canRedo = redoStack.isNotEmpty(),
                selectedImageId = null,
                selectedTextId = null,
                editingTextId = null,
                selectedShapeId = null,
                editingShapeId = null,
                selectedStrokeIds = emptySet(),
                selectedTextIds = emptySet(),
                selectedImageIds = emptySet(),
                selectedShapeIds = emptySet(),
                selectionBoundsWorld = null
            )
        }
        scheduleDebouncedSave()
    }

    fun redo() {
        if (redoStack.isEmpty()) return
        val current = _boardState.value
        val now = System.currentTimeMillis()
        undoStack.addLast(BoardSnapshot(current.strokes, current.texts, current.images, current.shapes))
        val next = redoStack.removeLast()

        val nextStrokeIds = next.strokes.asSequence().map { it.id }.toHashSet()
        val nextTextIds = next.texts.asSequence().map { it.id }.toHashSet()
        val nextImgIds = next.images.asSequence().map { it.id }.toHashSet()
        val nextShapeIds = next.shapes.asSequence().map { it.id }.toHashSet()
        current.strokes.forEach { if (it.id !in nextStrokeIds) sessionDeletedItemIds[it.id] = now }
        current.texts.forEach { if (it.id !in nextTextIds) sessionDeletedItemIds[it.id] = now }
        current.images.forEach { if (it.id !in nextImgIds) sessionDeletedItemIds[it.id] = now }
        current.shapes.forEach { if (it.id !in nextShapeIds) sessionDeletedItemIds[it.id] = now }

        val restoredStrokes = next.strokes.map { s ->
            if (sessionDeletedItemIds.remove(s.id) != null) s.copy(updatedAt = now) else s
        }
        val restoredTexts = next.texts.map { t ->
            if (sessionDeletedItemIds.remove(t.id) != null) t.copy(updatedAt = now) else t
        }
        val restoredImages = next.images.map { img ->
            if (sessionDeletedItemIds.remove(img.id) != null) img.copy(updatedAt = now) else img
        }
        val restoredShapes = next.shapes.map { sh ->
            if (sessionDeletedItemIds.remove(sh.id) != null) sh.copy(updatedAt = now) else sh
        }

        isDirty = true
        _boardState.update {
            it.copy(
                strokes = restoredStrokes,
                texts = restoredTexts,
                images = restoredImages,
                shapes = restoredShapes,
                canUndo = undoStack.isNotEmpty(),
                canRedo = redoStack.isNotEmpty(),
                selectedImageId = null,
                selectedTextId = null,
                editingTextId = null,
                selectedShapeId = null,
                editingShapeId = null,
                selectedStrokeIds = emptySet(),
                selectedTextIds = emptySet(),
                selectedImageIds = emptySet(),
                selectedShapeIds = emptySet(),
                selectionBoundsWorld = null
            )
        }
        scheduleDebouncedSave()
    }

    // --- Drawing & Canvas Gestures ---

    fun setActivelyDrawing(drawing: Boolean) {
        if (!drawing) {
            lineEraseSnapshotCaptured = false
        }
        _boardState.update { s ->
            if (s.isActivelyDrawing == drawing &&
                (!drawing || (s.activePopover == ActivePopover.NONE && !s.showSelectionModeBar))
            ) {
                s
            } else {
                s.copy(
                    isActivelyDrawing = drawing,
                    activePopover = if (drawing) ActivePopover.NONE else s.activePopover,
                    showSelectionModeBar = if (drawing) false else s.showSelectionModeBar
                )
            }
        }
    }

    fun updateViewport(scale: Float, offset: Offset) {
        _boardState.update { current ->
            val clampedScale = if (current.zoomLocked) {
                current.zoomScale
            } else {
                scale.coerceIn(0.20f, 6.0f)
            }
            val isPurePan = abs(clampedScale - current.zoomScale) < 0.0005f
            val nextX = if (current.lockHorizontalScroll && isPurePan) current.panOffset.x else offset.x
            val nextY = if (current.lockVerticalScroll && isPurePan) current.panOffset.y else offset.y
            current.copy(
                zoomScale = clampedScale,
                panOffset = Offset(nextX, nextY)
            )
        }
    }

    /**
     * Resets viewport zoom cleanly to 100% (1.0f) while keeping the world coordinate at
     * [viewportCenterScreen] anchored in place. Does nothing when [BoardUiState.zoomLocked] is active.
     */
    fun resetZoomToDefault(viewportCenterScreen: Offset, lockedNotice: String? = null) {
        if (_boardState.value.zoomLocked) {
            if (!lockedNotice.isNullOrBlank()) {
                showToast(lockedNotice)
            }
            return
        }
        _boardState.update { current ->
            val s = current.zoomScale.coerceAtLeast(0.05f)
            val worldAtCenter = Offset(
                x = (viewportCenterScreen.x - current.panOffset.x) / s,
                y = (viewportCenterScreen.y - current.panOffset.y) / s
            )
            val nextPan = Offset(
                x = viewportCenterScreen.x - worldAtCenter.x,
                y = viewportCenterScreen.y - worldAtCenter.y
            )
            current.copy(
                zoomScale = 1f,
                panOffset = nextPan
            )
        }
    }

    fun resetPanToOrigin() {
        _boardState.update { current ->
            current.copy(panOffset = Offset.Zero)
        }
    }

    fun commitStroke(points: List<StrokePoint>, forceEraser: Boolean = false) {
        if (points.isEmpty()) return
        val s = _boardState.value
        val now = System.currentTimeMillis()
        val effectiveTool = if (forceEraser) ToolType.ERASER else s.activeTool
        val effectivePoints = if (effectiveTool == ToolType.PEN && s.autoStraightenLines && !forceEraser) {
            com.savindu.slate.model.straightenStrokePoints(points)
        } else {
            points
        }
        val stroke = when (effectiveTool) {
            ToolType.PEN -> StrokeItem(
                id = UUID.randomUUID().toString(),
                tool = ToolType.PEN,
                colorArgb = s.penColor,
                size = s.penSize,
                opacity = s.penOpacity,
                points = effectivePoints,
                updatedAt = now,
                penType = s.penType
            )
            ToolType.HIGHLIGHTER -> StrokeItem(
                id = UUID.randomUUID().toString(),
                tool = ToolType.HIGHLIGHTER,
                colorArgb = s.highlighterColor,
                size = s.highlighterSize,
                opacity = s.highlighterOpacity,
                points = points,
                updatedAt = now
            )
            ToolType.ERASER -> {
                if (s.eraserMode == EraserMode.AREA) {
                    if (s.strokes.isEmpty()) return
                    StrokeItem(
                        id = UUID.randomUUID().toString(),
                        tool = ToolType.ERASER,
                        colorArgb = 0x00000000L,
                        size = s.eraserSize,
                        opacity = 1f,
                        points = points,
                        updatedAt = now
                    )
                } else {
                    return
                }
            }
            ToolType.TEXT, ToolType.SHAPE, ToolType.SELECT -> return
        }

        pushUndoSnapshot()
        isDirty = true
        _boardState.update { state ->
            state.copy(
                strokes = state.strokes + stroke,
                canUndo = undoStack.isNotEmpty(),
                canRedo = false
            )
        }
        scheduleDebouncedSave()
    }

    /**
     * Erases whole strokes touched by the brush when Eraser is in LINE mode and records CRDT tombstones.
     */
    fun eraseLineAt(worldX: Float, worldY: Float) {
        val s = _boardState.value
        if (s.strokes.isEmpty()) return
        val radius = s.eraserSize * 0.5f
        val hitStrokes = s.strokes.filter { stroke ->
            StrokeRenderer.hitTestStroke(stroke, worldX, worldY, radius)
        }
        if (hitStrokes.isEmpty()) return

        if (!lineEraseSnapshotCaptured) {
            pushUndoSnapshot()
            lineEraseSnapshotCaptured = true
        }
        val now = System.currentTimeMillis()
        val hitIds = hitStrokes.map { it.id }.toHashSet()
        for (id in hitIds) {
            sessionDeletedItemIds[id] = now
        }
        isDirty = true
        _boardState.update { state ->
            state.copy(
                strokes = state.strokes.filterNot { it.id in hitIds },
                canUndo = undoStack.isNotEmpty(),
                canRedo = false
            )
        }
        scheduleDebouncedSave()
    }

    // --- Select Tool (Rectangle & Freeform Lasso Selection of Text Parts, Ink Strokes & Objects) ---

    fun selectAtPoint(worldX: Float, worldY: Float) {
        val s = _boardState.value
        val pt = Offset(worldX, worldY)
        val layoutsSnapshot = HashMap(textWorldLayouts)

        // Check typed text boxes first (topmost first) using exact measured bounds when available
        val hitText = s.texts.lastOrNull {
            it.text.isNotBlank() &&
                CanvasSelectionHelper.resolveTextBoxBounds(it, layoutsSnapshot).inflate(10f).contains(pt)
        }
        if (hitText != null) {
            val bounds = CanvasSelectionHelper.computeSelectionBounds(
                strokes = s.strokes,
                selectedStrokeIds = emptySet(),
                texts = s.texts,
                selectedTextIds = setOf(hitText.id),
                images = s.images,
                selectedImageIds = emptySet(),
                shapes = s.shapes,
                selectedShapeIds = emptySet(),
                textLayouts = layoutsSnapshot
            )
            _boardState.update {
                it.copy(
                    selectedStrokeIds = emptySet(),
                    selectedTextIds = setOf(hitText.id),
                    selectedImageIds = emptySet(),
                    selectedShapeIds = emptySet(),
                    selectionBoundsWorld = bounds,
                    selectedTextId = null,
                    editingTextId = null,
                    selectedImageId = null,
                    selectedShapeId = null,
                    editingShapeId = null
                )
            }
            return
        }

        // Check ink strokes
        val hitStroke = s.strokes.lastOrNull { stroke ->
            StrokeRenderer.hitTestStroke(stroke, worldX, worldY, 14f)
        }
        if (hitStroke != null) {
            val bounds = CanvasSelectionHelper.computeSelectionBounds(
                strokes = s.strokes,
                selectedStrokeIds = setOf(hitStroke.id),
                texts = s.texts,
                selectedTextIds = emptySet(),
                images = s.images,
                selectedImageIds = emptySet(),
                shapes = s.shapes,
                selectedShapeIds = emptySet(),
                textLayouts = layoutsSnapshot
            )
            _boardState.update {
                it.copy(
                    selectedStrokeIds = setOf(hitStroke.id),
                    selectedTextIds = emptySet(),
                    selectedImageIds = emptySet(),
                    selectedShapeIds = emptySet(),
                    selectionBoundsWorld = bounds,
                    selectedTextId = null,
                    editingTextId = null,
                    selectedImageId = null,
                    selectedShapeId = null,
                    editingShapeId = null
                )
            }
            return
        }

        // Check shapes
        val hitShape = s.shapes.lastOrNull { it.bounds().inflate(8f).contains(pt) }
        if (hitShape != null) {
            val bounds = CanvasSelectionHelper.computeSelectionBounds(
                strokes = s.strokes,
                selectedStrokeIds = emptySet(),
                texts = s.texts,
                selectedTextIds = emptySet(),
                images = s.images,
                selectedImageIds = emptySet(),
                shapes = s.shapes,
                selectedShapeIds = setOf(hitShape.id),
                textLayouts = layoutsSnapshot
            )
            _boardState.update {
                it.copy(
                    selectedStrokeIds = emptySet(),
                    selectedTextIds = emptySet(),
                    selectedImageIds = emptySet(),
                    selectedShapeIds = setOf(hitShape.id),
                    selectionBoundsWorld = bounds,
                    selectedTextId = null,
                    editingTextId = null,
                    selectedImageId = null,
                    selectedShapeId = null,
                    editingShapeId = null
                )
            }
            return
        }

        // Check placed images
        val hitImg = s.images.lastOrNull { it.bounds().contains(pt) }
        if (hitImg != null) {
            val bounds = CanvasSelectionHelper.computeSelectionBounds(
                strokes = s.strokes,
                selectedStrokeIds = emptySet(),
                texts = s.texts,
                selectedTextIds = emptySet(),
                images = s.images,
                selectedImageIds = setOf(hitImg.id),
                shapes = s.shapes,
                selectedShapeIds = emptySet(),
                textLayouts = layoutsSnapshot
            )
            _boardState.update {
                it.copy(
                    selectedStrokeIds = emptySet(),
                    selectedTextIds = emptySet(),
                    selectedImageIds = setOf(hitImg.id),
                    selectedShapeIds = emptySet(),
                    selectionBoundsWorld = bounds,
                    selectedTextId = null,
                    editingTextId = null,
                    selectedImageId = null,
                    selectedShapeId = null,
                    editingShapeId = null
                )
            }
            return
        }

        clearLassoSelection()
    }

    /**
     * Commits a freeform lasso or rectangle marquee around handwritten strokes, partial typed text
     * words/characters, shapes, or placed images. Automatically splits strokes or multi-word text boxes if
     * only part was enclosed.
     */
    fun commitLassoSelection(lassoWorldPoints: List<Offset>) {
        if (lassoWorldPoints.size < 2) {
            clearLassoSelection()
            return
        }
        val s = _boardState.value
        val now = System.currentTimeMillis()
        val layoutsSnapshot = HashMap(textWorldLayouts)
        val partition = CanvasSelectionHelper.partitionSelectionByLasso(
            rawLassoPoints = lassoWorldPoints,
            strokes = s.strokes,
            texts = s.texts,
            images = s.images,
            shapes = s.shapes,
            selectionMode = s.selectionMode,
            textLayouts = layoutsSnapshot,
            nowMs = now
        )

        if (!partition.hasSelection) {
            clearLassoSelection()
            return
        }

        if (partition.replacedItemIds.isNotEmpty()) {
            pushUndoSnapshot()
            for (oldId in partition.replacedItemIds) {
                sessionDeletedItemIds[oldId] = now
                textWorldLayouts.remove(oldId)
            }
            isDirty = true
        }

        _boardState.update { state ->
            state.copy(
                strokes = partition.updatedStrokes,
                texts = partition.updatedTexts,
                selectedStrokeIds = partition.selectedStrokeIds,
                selectedTextIds = partition.selectedTextIds,
                selectedImageIds = partition.selectedImageIds,
                selectedShapeIds = partition.selectedShapeIds,
                selectionBoundsWorld = partition.selectionBoundsWorld,
                selectedTextId = null,
                editingTextId = null,
                selectedImageId = null,
                selectedShapeId = null,
                editingShapeId = null,
                canUndo = undoStack.isNotEmpty(),
                canRedo = if (partition.replacedItemIds.isNotEmpty()) false else state.canRedo
            )
        }

        if (partition.replacedItemIds.isNotEmpty()) {
            scheduleDebouncedSave()
        }
    }

    /**
     * Translates all selected strokes, text parts, shapes, and images by [worldDelta].
     */
    fun moveLassoSelection(worldDelta: Offset) {
        if (worldDelta.x == 0f && worldDelta.y == 0f) return
        val s = _boardState.value
        if (!s.hasLassoSelection) return

        val now = System.currentTimeMillis()
        isDirty = true

        // Keep measured text layout coordinates synchronized with the translation delta
        for (textId in s.selectedTextIds) {
            val prev = textWorldLayouts[textId]
            if (prev != null) {
                textWorldLayouts[textId] = prev.copy(
                    x = prev.x + worldDelta.x,
                    y = prev.y + worldDelta.y,
                    boxBoundsWorld = prev.boxBoundsWorld.translate(worldDelta.x, worldDelta.y),
                    charBoundsWorld = prev.charBoundsWorld.map { it.translate(worldDelta.x, worldDelta.y) }
                )
            }
        }

        _boardState.update { state ->
            val movedStrokes = if (state.selectedStrokeIds.isEmpty()) {
                state.strokes
            } else {
                state.strokes.map { stroke ->
                    if (stroke.id in state.selectedStrokeIds) {
                        stroke.copy(
                            points = stroke.points.map { pt ->
                                pt.copy(x = pt.x + worldDelta.x, y = pt.y + worldDelta.y)
                            },
                            updatedAt = now
                        )
                    } else {
                        stroke
                    }
                }
            }

            val movedTexts = if (state.selectedTextIds.isEmpty()) {
                state.texts
            } else {
                state.texts.map { txt ->
                    if (txt.id in state.selectedTextIds) {
                        txt.copy(
                            x = txt.x + worldDelta.x,
                            y = txt.y + worldDelta.y,
                            updatedAt = now
                        )
                    } else {
                        txt
                    }
                }
            }

            val movedImages = if (state.selectedImageIds.isEmpty()) {
                state.images
            } else {
                state.images.map { img ->
                    if (img.id in state.selectedImageIds) {
                        img.copy(
                            x = img.x + worldDelta.x,
                            y = img.y + worldDelta.y,
                            updatedAt = now
                        )
                    } else {
                        img
                    }
                }
            }

            val movedShapes = if (state.selectedShapeIds.isEmpty()) {
                state.shapes
            } else {
                state.shapes.map { sh ->
                    if (sh.id in state.selectedShapeIds) {
                        sh.copy(
                            x = sh.x + worldDelta.x,
                            y = sh.y + worldDelta.y,
                            updatedAt = now
                        )
                    } else {
                        sh
                    }
                }
            }

            val nextBounds = state.selectionBoundsWorld?.translate(worldDelta.x, worldDelta.y)
            state.copy(
                strokes = movedStrokes,
                texts = movedTexts,
                images = movedImages,
                shapes = movedShapes,
                selectionBoundsWorld = nextBounds,
                canUndo = undoStack.isNotEmpty(),
                canRedo = false
            )
        }
        scheduleDebouncedSave()
    }

    fun deleteLassoSelection() {
        val s = _boardState.value
        if (!s.hasLassoSelection) return
        pushUndoSnapshot()
        val now = System.currentTimeMillis()
        s.selectedStrokeIds.forEach { sessionDeletedItemIds[it] = now }
        s.selectedTextIds.forEach {
            sessionDeletedItemIds[it] = now
            textWorldLayouts.remove(it)
        }
        s.selectedImageIds.forEach { sessionDeletedItemIds[it] = now }
        s.selectedShapeIds.forEach { sessionDeletedItemIds[it] = now }
        isDirty = true

        _boardState.update { state ->
            state.copy(
                strokes = state.strokes.filterNot { it.id in state.selectedStrokeIds },
                texts = state.texts.filterNot { it.id in state.selectedTextIds },
                images = state.images.filterNot { it.id in state.selectedImageIds },
                shapes = state.shapes.filterNot { it.id in state.selectedShapeIds },
                selectedStrokeIds = emptySet(),
                selectedTextIds = emptySet(),
                selectedImageIds = emptySet(),
                selectedShapeIds = emptySet(),
                selectionBoundsWorld = null,
                canUndo = undoStack.isNotEmpty(),
                canRedo = false
            )
        }
        scheduleDebouncedSave()
    }

    // --- Text Boxes ---

    fun addOrSelectTextBoxAt(worldX: Float, worldY: Float) {
        val s = _boardState.value
        val hitExisting = s.texts.lastOrNull {
            it.approximateBounds().inflate(12f).contains(Offset(worldX, worldY))
        }
        if (hitExisting != null) {
            _boardState.update {
                it.copy(
                    selectedTextId = hitExisting.id,
                    editingTextId = hitExisting.id,
                    selectedImageId = null,
                    textColor = hitExisting.colorArgb,
                    textSize = hitExisting.fontSize,
                    activePopover = ActivePopover.NONE
                )
            }
            return
        }

        pushUndoSnapshot()
        isDirty = true
        val now = System.currentTimeMillis()
        val newBox = TextBoxItem(
            id = UUID.randomUUID().toString(),
            text = "",
            x = worldX,
            y = worldY - s.textSize * 0.6f,
            fontSize = s.textSize,
            scale = 1f,
            colorArgb = s.textColor,
            updatedAt = now
        )
        _boardState.update { state ->
            state.copy(
                texts = state.texts.filter { it.text.isNotBlank() } + newBox,
                selectedTextId = newBox.id,
                editingTextId = newBox.id,
                selectedImageId = null,
                activePopover = ActivePopover.NONE
            )
        }
    }

    fun selectTextBox(id: String, startEditing: Boolean) {
        _boardState.update { state ->
            val target = state.texts.find { it.id == id }
            state.copy(
                selectedTextId = id,
                editingTextId = if (startEditing) id else state.editingTextId,
                selectedImageId = null,
                textColor = target?.colorArgb ?: state.textColor,
                textSize = target?.fontSize ?: state.textSize
            )
        }
    }

    fun updateTextContent(id: String, newText: String) {
        val now = System.currentTimeMillis()
        isDirty = true
        _boardState.update { state ->
            state.copy(
                texts = state.texts.map {
                    if (it.id == id) it.copy(text = newText, updatedAt = now) else it
                }
            )
        }
        scheduleDebouncedSave()
    }

    fun transformTextBox(id: String, panDeltaWorld: Offset, scaleChange: Float) {
        val now = System.currentTimeMillis()
        isDirty = true
        _boardState.update { state ->
            state.copy(
                texts = state.texts.map { t ->
                    if (t.id == id) {
                        t.copy(
                            x = t.x + panDeltaWorld.x,
                            y = t.y + panDeltaWorld.y,
                            scale = (t.scale * scaleChange).coerceIn(0.4f, 5.0f),
                            updatedAt = now
                        )
                    } else t
                }
            )
        }
        scheduleDebouncedSave()
    }

    fun deleteTextBox(id: String) {
        pushUndoSnapshot()
        sessionDeletedItemIds[id] = System.currentTimeMillis()
        isDirty = true
        _boardState.update { state ->
            state.copy(
                texts = state.texts.filterNot { it.id == id },
                selectedTextId = if (state.selectedTextId == id) null else state.selectedTextId,
                editingTextId = if (state.editingTextId == id) null else state.editingTextId
            )
        }
        scheduleDebouncedSave()
    }

    // --- Shapes (with Built-In Centered Text Fields) ---

    fun placeOrCreateShape(startWorld: Offset, endWorld: Offset?) {
        val s = _boardState.value
        val isTap = endWorld == null || hypot(endWorld.x - startWorld.x, endWorld.y - startWorld.y) < 16f
        if (isTap) {
            val hitExisting = s.shapes.lastOrNull {
                it.bounds().inflate(6f).contains(startWorld)
            }
            if (hitExisting != null) {
                _boardState.update {
                    it.copy(
                        selectedShapeId = hitExisting.id,
                        editingShapeId = hitExisting.id,
                        selectedTextId = null,
                        editingTextId = null,
                        selectedImageId = null,
                        activeShapeKind = hitExisting.kind,
                        shapeColor = hitExisting.strokeColorArgb,
                        shapeStrokeWidth = hitExisting.strokeWidth,
                        shapeFillAlpha = hitExisting.fillAlpha,
                        shapeFontSize = hitExisting.fontSize,
                        activePopover = ActivePopover.NONE
                    )
                }
                return
            }
        }

        val defaultW = if (s.activeShapeKind == ShapeKind.CIRCLE || s.activeShapeKind == ShapeKind.DIAMOND) 168f else 210f
        val defaultH = if (s.activeShapeKind == ShapeKind.CIRCLE || s.activeShapeKind == ShapeKind.DIAMOND) 168f else 128f

        val (x, y, w, h) = if (isTap || endWorld == null) {
            listOf(
                startWorld.x - defaultW * 0.5f,
                startWorld.y - defaultH * 0.5f,
                defaultW,
                defaultH
            )
        } else {
            val rawLeft = min(startWorld.x, endWorld.x)
            val rawTop = min(startWorld.y, endWorld.y)
            val rawW = max(96f, abs(endWorld.x - startWorld.x))
            val rawH = max(64f, abs(endWorld.y - startWorld.y))
            listOf(rawLeft, rawTop, rawW, rawH)
        }

        pushUndoSnapshot()
        isDirty = true
        val now = System.currentTimeMillis()
        val newShape = ShapeItem(
            id = UUID.randomUUID().toString(),
            kind = s.activeShapeKind,
            x = x,
            y = y,
            width = w,
            height = h,
            strokeColorArgb = s.shapeColor,
            strokeWidth = s.shapeStrokeWidth,
            fillAlpha = s.shapeFillAlpha,
            text = "",
            fontSize = s.shapeFontSize,
            textColorArgb = s.shapeColor,
            updatedAt = now
        )
        _boardState.update { state ->
            state.copy(
                shapes = state.shapes + newShape,
                selectedShapeId = newShape.id,
                editingShapeId = newShape.id,
                selectedTextId = null,
                editingTextId = null,
                selectedImageId = null,
                activePopover = ActivePopover.NONE,
                canUndo = undoStack.isNotEmpty(),
                canRedo = false
            )
        }
        scheduleDebouncedSave()
    }

    fun selectShape(id: String, startEditing: Boolean) {
        _boardState.update { state ->
            val target = state.shapes.find { it.id == id }
            state.copy(
                selectedShapeId = id,
                editingShapeId = if (startEditing) id else state.editingShapeId,
                selectedTextId = null,
                editingTextId = null,
                selectedImageId = null,
                activePopover = ActivePopover.NONE,
                activeShapeKind = target?.kind ?: state.activeShapeKind,
                shapeColor = target?.strokeColorArgb ?: state.shapeColor,
                shapeStrokeWidth = target?.strokeWidth ?: state.shapeStrokeWidth,
                shapeFillAlpha = target?.fillAlpha ?: state.shapeFillAlpha,
                shapeFontSize = target?.fontSize ?: state.shapeFontSize
            )
        }
    }

    fun updateShapeText(id: String, newText: String) {
        val now = System.currentTimeMillis()
        isDirty = true
        _boardState.update { state ->
            state.copy(
                shapes = state.shapes.map {
                    if (it.id == id) it.copy(text = newText, updatedAt = now) else it
                }
            )
        }
        scheduleDebouncedSave()
    }

    fun moveShape(id: String, deltaWorld: Offset) {
        if (deltaWorld.x == 0f && deltaWorld.y == 0f) return
        val now = System.currentTimeMillis()
        isDirty = true
        _boardState.update { state ->
            state.copy(
                shapes = state.shapes.map { sh ->
                    if (sh.id == id) {
                        sh.copy(
                            x = sh.x + deltaWorld.x,
                            y = sh.y + deltaWorld.y,
                            updatedAt = now
                        )
                    } else sh
                }
            )
        }
        scheduleDebouncedSave()
    }

    fun resizeShape(id: String, widthDeltaWorld: Float, heightDeltaWorld: Float) {
        if (widthDeltaWorld == 0f && heightDeltaWorld == 0f) return
        val now = System.currentTimeMillis()
        isDirty = true
        _boardState.update { state ->
            state.copy(
                shapes = state.shapes.map { sh ->
                    if (sh.id == id) {
                        sh.copy(
                            width = (sh.width + widthDeltaWorld).coerceIn(84f, 2400f),
                            height = (sh.height + heightDeltaWorld).coerceIn(56f, 2400f),
                            updatedAt = now
                        )
                    } else sh
                }
            )
        }
        scheduleDebouncedSave()
    }

    fun deleteShape(id: String) {
        pushUndoSnapshot()
        sessionDeletedItemIds[id] = System.currentTimeMillis()
        isDirty = true
        _boardState.update { state ->
            state.copy(
                shapes = state.shapes.filterNot { it.id == id },
                selectedShapeId = if (state.selectedShapeId == id) null else state.selectedShapeId,
                editingShapeId = if (state.editingShapeId == id) null else state.editingShapeId,
                canUndo = undoStack.isNotEmpty(),
                canRedo = false
            )
        }
        scheduleDebouncedSave()
    }

    // --- Placed Images & Canvas Hold-to-Paste / Copy ---

    fun copyCurrentSelection(context: Context, copiedMessage: String) {
        val s = _boardState.value
        val strokesToCopy = if (s.selectedStrokeIds.isNotEmpty()) {
            s.strokes.filter { it.id in s.selectedStrokeIds }
        } else {
            emptyList()
        }
        val textsToCopy = when {
            s.selectedTextIds.isNotEmpty() -> s.texts.filter { it.id in s.selectedTextIds && it.text.isNotBlank() }
            s.selectedTextId != null -> s.texts.filter { it.id == s.selectedTextId && it.text.isNotBlank() }
            else -> emptyList()
        }
        val imagesToCopy = when {
            s.selectedImageIds.isNotEmpty() -> s.images.filter { it.id in s.selectedImageIds }
            s.selectedImageId != null -> s.images.filter { it.id == s.selectedImageId }
            else -> emptyList()
        }
        val shapesToCopy = when {
            s.selectedShapeIds.isNotEmpty() -> s.shapes.filter { it.id in s.selectedShapeIds }
            s.selectedShapeId != null -> s.shapes.filter { it.id == s.selectedShapeId }
            else -> emptyList()
        }

        if (strokesToCopy.isEmpty() && textsToCopy.isEmpty() && imagesToCopy.isEmpty() && shapesToCopy.isEmpty()) return

        var minX = Float.POSITIVE_INFINITY
        var minY = Float.POSITIVE_INFINITY
        var maxX = Float.NEGATIVE_INFINITY
        var maxY = Float.NEGATIVE_INFINITY
        val layoutsSnapshot = HashMap(textWorldLayouts)

        strokesToCopy.forEach { st ->
            val b = st.bounds()
            minX = min(minX, b.left); minY = min(minY, b.top)
            maxX = max(maxX, b.right); maxY = max(maxY, b.bottom)
        }
        textsToCopy.forEach { tx ->
            val b = CanvasSelectionHelper.resolveTextBoxBounds(tx, layoutsSnapshot)
            minX = min(minX, b.left); minY = min(minY, b.top)
            maxX = max(maxX, b.right); maxY = max(maxY, b.bottom)
        }
        imagesToCopy.forEach { im ->
            val b = im.bounds()
            minX = min(minX, b.left); minY = min(minY, b.top)
            maxX = max(maxX, b.right); maxY = max(maxY, b.bottom)
        }
        shapesToCopy.forEach { sh ->
            val b = sh.bounds()
            minX = min(minX, b.left); minY = min(minY, b.top)
            maxX = max(maxX, b.right); maxY = max(maxY, b.bottom)
        }

        val center = if (minX.isFinite() && maxX.isFinite()) {
            Offset((minX + maxX) * 0.5f, (minY + maxY) * 0.5f)
        } else {
            Offset.Zero
        }

        // Also mirror selected text (including text inside shapes) into Android ClipboardManager
        val combinedTextLines = textsToCopy.map { it.text } + shapesToCopy.mapNotNull { it.text.takeIf(String::isNotBlank) }
        if (combinedTextLines.isNotEmpty()) {
            try {
                val joinedText = combinedTextLines.joinToString("\n")
                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                cm?.setPrimaryClip(ClipData.newPlainText("Slate Note", joinedText))
            } catch (_: Exception) {
            }
        }

        internalClipboardSnapshot = BoardSnapshot(
            strokes = strokesToCopy,
            texts = textsToCopy,
            images = imagesToCopy,
            shapes = shapesToCopy
        )
        internalClipboardCenterWorld = center
        internalClipboardCopiedAtMs = System.currentTimeMillis() + 5L
        showToast(copiedMessage)
    }

    /**
     * Pastes clipboard content at [targetWorld] when the user holds on the drawing space and taps Paste
     * (or uses the top-right Paste action):
     * 1. If a newer internal board selection (strokes/text/images) was copied, duplicates it at [targetWorld].
     * 2. Else if Android ClipboardManager contains an image Uri, imports & places it at [targetWorld].
     * 3. Else if Android ClipboardManager contains text, places a new TextBoxItem at [targetWorld].
     * 4. Else falls back to internal board clipboard if available, or shows [emptyMessage].
     */
    fun pasteAtWorldPosition(
        context: Context,
        targetWorld: Offset,
        emptyMessage: String
    ) {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        val primaryClip = clipboard?.primaryClip
        val sysTimestamp = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && primaryClip != null) {
            primaryClip.description?.timestamp ?: 0L
        } else {
            0L
        }

        val internalSnap = internalClipboardSnapshot
        if (internalSnap != null && (primaryClip == null || internalClipboardCopiedAtMs >= sysTimestamp)) {
            pasteInternalSnapshotAt(internalSnap, internalClipboardCenterWorld, targetWorld)
            return
        }

        if (primaryClip != null) {
            // 1. Check for image URI on system clipboard
            for (i in 0 until primaryClip.itemCount) {
                val uri = primaryClip.getItemAt(i).uri
                if (uri != null) {
                    val mime = try {
                        context.contentResolver.getType(uri)
                    } catch (_: Exception) {
                        null
                    }
                    if (mime == null || mime.startsWith("image/")) {
                        importImageUri(uri, targetWorld)
                        return
                    }
                }
            }

            // 2. Check for plain/coerced text on system clipboard
            for (i in 0 until primaryClip.itemCount) {
                val rawText = try {
                    primaryClip.getItemAt(i).coerceToText(context)?.toString()
                } catch (_: Exception) {
                    null
                }
                val cleanText = rawText?.trim()
                if (!cleanText.isNullOrEmpty()) {
                    pasteTextAtWorld(cleanText, targetWorld)
                    return
                }
            }
        }

        if (internalSnap != null) {
            pasteInternalSnapshotAt(internalSnap, internalClipboardCenterWorld, targetWorld)
            return
        }

        showToast(emptyMessage)
    }

    fun pasteTextAtWorld(text: String, targetWorld: Offset) {
        val clean = text.trim()
        if (clean.isEmpty()) return
        pushUndoSnapshot()
        isDirty = true
        val now = System.currentTimeMillis()
        val s = _boardState.value
        val newBox = TextBoxItem(
            id = UUID.randomUUID().toString(),
            text = clean,
            x = targetWorld.x - 36f,
            y = targetWorld.y - s.textSize * 0.65f,
            fontSize = s.textSize,
            scale = 1f,
            colorArgb = s.textColor,
            updatedAt = now
        )
        _boardState.update { state ->
            state.copy(
                texts = state.texts.filter { it.text.isNotBlank() } + newBox,
                selectedTextId = newBox.id,
                editingTextId = null,
                selectedImageId = null,
                activePopover = ActivePopover.NONE,
                canUndo = undoStack.isNotEmpty(),
                canRedo = false
            )
        }
        scheduleDebouncedSave()
    }

    private fun pasteInternalSnapshotAt(
        snapshot: BoardSnapshot,
        sourceCenter: Offset,
        targetWorld: Offset
    ) {
        pushUndoSnapshot()
        isDirty = true
        val now = System.currentTimeMillis()
        val dx = targetWorld.x - sourceCenter.x
        val dy = targetWorld.y - sourceCenter.y

        val newStrokes = snapshot.strokes.map { st ->
            st.copy(
                id = UUID.randomUUID().toString(),
                points = st.points.map { pt -> pt.copy(x = pt.x + dx, y = pt.y + dy) },
                updatedAt = now
            )
        }
        val newTexts = snapshot.texts.map { tx ->
            tx.copy(
                id = UUID.randomUUID().toString(),
                x = tx.x + dx,
                y = tx.y + dy,
                updatedAt = now
            )
        }
        val newImages = snapshot.images.map { im ->
            im.copy(
                id = UUID.randomUUID().toString(),
                x = im.x + dx,
                y = im.y + dy,
                updatedAt = now
            )
        }
        val newShapes = snapshot.shapes.map { sh ->
            sh.copy(
                id = UUID.randomUUID().toString(),
                x = sh.x + dx,
                y = sh.y + dy,
                updatedAt = now
            )
        }

        val selStrokeIds = newStrokes.map { it.id }.toSet()
        val selTextIds = newTexts.map { it.id }.toSet()
        val selImageIds = newImages.map { it.id }.toSet()
        val selShapeIds = newShapes.map { it.id }.toSet()

        _boardState.update { state ->
            val updatedStrokes = state.strokes + newStrokes
            val updatedTexts = state.texts.filter { it.text.isNotBlank() } + newTexts
            val updatedImages = state.images + newImages
            val updatedShapes = state.shapes + newShapes
            val pastedBounds = CanvasSelectionHelper.computeSelectionBounds(
                strokes = updatedStrokes,
                selectedStrokeIds = selStrokeIds,
                texts = updatedTexts,
                selectedTextIds = selTextIds,
                images = updatedImages,
                selectedImageIds = selImageIds,
                shapes = updatedShapes,
                selectedShapeIds = selShapeIds,
                textLayouts = emptyMap()
            )
            state.copy(
                strokes = updatedStrokes,
                texts = updatedTexts,
                images = updatedImages,
                shapes = updatedShapes,
                activeTool = ToolType.SELECT,
                selectedStrokeIds = selStrokeIds,
                selectedTextIds = selTextIds,
                selectedImageIds = selImageIds,
                selectedShapeIds = selShapeIds,
                selectionBoundsWorld = pastedBounds,
                selectedImageId = null,
                selectedTextId = null,
                editingTextId = null,
                selectedShapeId = null,
                editingShapeId = null,
                activePopover = ActivePopover.NONE,
                canUndo = undoStack.isNotEmpty(),
                canRedo = false
            )
        }
        scheduleDebouncedSave()
    }

    fun importImageUri(uri: Uri, viewportCenterWorld: Offset) {
        viewModelScope.launch {
            val imported = repository.importImageFromUri(uri) ?: return@launch
            placeImportedImage(imported.first, imported.second.first, imported.second.second, viewportCenterWorld)
        }
    }

    fun importClipboardBitmap(bitmap: Bitmap, viewportCenterWorld: Offset) {
        viewModelScope.launch {
            val imported = repository.importBitmapDirectly(bitmap) ?: return@launch
            placeImportedImage(imported.first, imported.second.first, imported.second.second, viewportCenterWorld)
        }
    }

    private fun placeImportedImage(fileName: String, rawW: Int, rawH: Int, centerWorld: Offset) {
        pushUndoSnapshot()
        isDirty = true
        val targetMaxWorld = 340f / _boardState.value.zoomScale.coerceAtLeast(0.4f)
        val ratio = min(targetMaxWorld / max(1, rawW), targetMaxWorld / max(1, rawH))
        val w = max(80f, rawW * ratio)
        val h = max(80f, rawH * ratio)
        val now = System.currentTimeMillis()

        val item = PlacedImageItem(
            id = UUID.randomUUID().toString(),
            fileName = fileName,
            x = centerWorld.x - w / 2f,
            y = centerWorld.y - h / 2f,
            width = w,
            height = h,
            scale = 1f,
            rotation = 0f,
            updatedAt = now
        )
        _boardState.update { state ->
            state.copy(
                images = state.images + item,
                selectedImageId = item.id,
                selectedTextId = null,
                editingTextId = null,
                selectedShapeId = null,
                editingShapeId = null,
                activePopover = ActivePopover.NONE
            )
        }
        scheduleDebouncedSave()
    }

    fun selectPlacedImage(id: String?) {
        _boardState.update {
            it.copy(
                selectedImageId = id,
                selectedTextId = if (id != null) null else it.selectedTextId,
                editingTextId = if (id != null) null else it.editingTextId,
                selectedShapeId = if (id != null) null else it.selectedShapeId,
                editingShapeId = if (id != null) null else it.editingShapeId,
                activePopover = ActivePopover.NONE
            )
        }
    }

    fun beginObjectTransformSnapshot() {
        pushUndoSnapshot()
    }

    fun transformPlacedImage(
        id: String,
        panDeltaWorld: Offset,
        scaleFactor: Float = 1f,
        rotationDeltaDeg: Float = 0f
    ) {
        val now = System.currentTimeMillis()
        isDirty = true
        _boardState.update { state ->
            state.copy(
                images = state.images.map { img ->
                    if (img.id == id) {
                        img.copy(
                            x = img.x + panDeltaWorld.x,
                            y = img.y + panDeltaWorld.y,
                            scale = (img.scale * scaleFactor).coerceIn(0.2f, 6.0f),
                            rotation = (img.rotation + rotationDeltaDeg) % 360f,
                            updatedAt = now
                        )
                    } else img
                }
            )
        }
        scheduleDebouncedSave()
    }

    fun deletePlacedImage(id: String) {
        pushUndoSnapshot()
        sessionDeletedItemIds[id] = System.currentTimeMillis()
        isDirty = true
        _boardState.update { state ->
            state.copy(
                images = state.images.filterNot { it.id == id },
                selectedImageId = if (state.selectedImageId == id) null else state.selectedImageId
            )
        }
        scheduleDebouncedSave()
    }

    // --- Export, Multi-Format Share & Shared Drive Link Collaboration ---

    private fun buildCurrentBoardDocumentSnapshot(): SlateDocument {
        val s = _boardState.value
        return SlateDocument(
            id = s.slateId,
            title = s.title,
            updatedAt = System.currentTimeMillis(),
            strokes = s.strokes,
            texts = s.texts.filter { it.text.isNotBlank() },
            images = s.images,
            shapes = s.shapes,
            version = openDocVersion,
            titleUpdatedAt = openDocTitleUpdatedAt,
            deletedItemIds = HashMap(sessionDeletedItemIds),
            folderId = openDocFolderId,
            folderUpdatedAt = openDocFolderUpdatedAt,
            pageTemplate = s.pageTemplate,
            templateUpdatedAt = openDocTemplateUpdatedAt,
            backupEnabled = s.backupEnabled,
            noteColorArgb = s.noteColorArgb,
            noteColorUpdatedAt = openDocColorUpdatedAt
        )
    }

    /**
     * Share Option 1: Exports the current slate in its original `.slate` format
     * (including any embedded `img_h_*.webp` assets) and delivers a shareable [Uri].
     */
    fun exportBoardOriginalSlate(onReady: (Uri) -> Unit) {
        val s = _boardState.value
        if (s.isExporting || s.slateId.isBlank()) return
        _boardState.update { it.copy(isExporting = true, activePopover = ActivePopover.NONE) }
        viewModelScope.launch {
            saveCurrentBoardInternal(showBadge = false)
            val doc = repository.loadSlate(s.slateId) ?: buildCurrentBoardDocumentSnapshot()
            val uri = repository.exportOriginalSlateToShareUri(doc)
            _boardState.update { it.copy(isExporting = false) }
            if (uri != null) {
                onReady(uri)
            }
        }
    }

    fun setPdfExportQuality(quality: SlateExportManager.PdfImageQuality) {
        _boardState.update { it.copy(selectedPdfQuality = quality) }
    }

    /**
     * Share Option 2: Exports the current drawing board as a **one-page** vector PDF
     * with one-by-one image decoding at [quality] and progress updates, then delivers
     * a shareable [FileProvider] Uri.
     */
    fun exportBoardPdfA4(
        solidBgColorArgb: Int,
        quality: SlateExportManager.PdfImageQuality = _boardState.value.selectedPdfQuality,
        onReady: (Uri) -> Unit
    ) {
        exportBoardSinglePagePdfInternal(
            solidBgColorArgb = solidBgColorArgb,
            quality = quality
        ) { uri, _ ->
            onReady(uri)
        }
    }

    /**
     * Exports the current drawing board as a **one-page** vector PDF to cache and delivers
     * both the cached [FileProvider] Uri and suggested file name for `CreateDocument`.
     */
    fun exportBoardPdfForSave(
        solidBgColorArgb: Int,
        quality: SlateExportManager.PdfImageQuality = _boardState.value.selectedPdfQuality,
        onReady: (Uri, String) -> Unit
    ) {
        exportBoardSinglePagePdfInternal(
            solidBgColorArgb = solidBgColorArgb,
            quality = quality,
            onReady = onReady
        )
    }

    private fun exportBoardSinglePagePdfInternal(
        solidBgColorArgb: Int,
        quality: SlateExportManager.PdfImageQuality,
        onReady: (Uri, String) -> Unit
    ) {
        val s = _boardState.value
        if (s.isExporting || s.slateId.isBlank()) return
        _boardState.update {
            it.copy(
                isExporting = true,
                activePopover = ActivePopover.NONE,
                selectedPdfQuality = quality,
                pdfExportProgress = SlateExportManager.PdfExportProgress(
                    stage = SlateExportManager.PdfExportStage.MEASURING,
                    fraction = 0.04f
                )
            )
        }
        viewModelScope.launch {
            saveCurrentBoardInternal(showBadge = false)
            val doc = buildCurrentBoardDocumentSnapshot()
            val result = repository.exportBoardSinglePagePdfToShareUri(
                document = doc,
                isDarkCanvas = _homeState.value.darkMode,
                solidBackgroundArgb = solidBgColorArgb,
                imageQuality = quality,
                onProgress = { progress ->
                    _boardState.update { state ->
                        if (state.isExporting) state.copy(pdfExportProgress = progress) else state
                    }
                }
            )
            _boardState.update { it.copy(isExporting = false, pdfExportProgress = null) }
            if (result != null) {
                onReady(result.first, result.second)
            }
        }
    }

    /**
     * Copies a cached single-page PDF [sourceUri] to the user-selected destination [destUri]
     * from the system file picker (`CreateDocument`).
     */
    fun saveExportedPdfToUri(
        sourceUri: Uri,
        destUri: Uri,
        successMessage: String,
        failureMessage: String
    ) {
        viewModelScope.launch {
            val saved = repository.copyExportedPdfToUri(sourceUri, destUri)
            showToast(if (saved) successMessage else failureMessage)
        }
    }

    /**
     * Share Option 3: Uploads/updates the current slate on Google Drive, sets `anyone` -> `writer`
     * permission so anyone with the link can co-edit the same file in Drive, and delivers the share URL.
     * If not yet signed in to Google Drive, initiates Drive OAuth sign-in and resumes automatically.
     */
    fun shareEditableDriveLink(
        activity: Activity?,
        onLaunchConsent: (PendingIntent) -> Unit,
        onLaunchActivityConsent: (Intent) -> Unit,
        preparingNotice: String,
        signInNeededNotice: String,
        onReady: (shareUrl: String, slateTitle: String) -> Unit
    ) {
        val s = _boardState.value
        if (s.isExporting || s.slateId.isBlank()) return
        val slateId = s.slateId
        val titleSnapshot = s.title

        _boardState.update { it.copy(activePopover = ActivePopover.NONE) }

        val drive = _homeState.value.driveSync
        if (!drive.isSignedIn) {
            if (activity != null) {
                showToast(signInNeededNotice)
                pendingPostAuthAction = {
                    executeEditableDriveLinkShare(
                        slateId = slateId,
                        slateTitle = titleSnapshot,
                        activity = activity,
                        onLaunchConsent = onLaunchConsent,
                        onLaunchActivityConsent = onLaunchActivityConsent,
                        preparingNotice = preparingNotice,
                        onReady = onReady
                    )
                }
                startDriveSignIn(activity, onLaunchConsent, onLaunchActivityConsent)
            } else {
                showToast(signInNeededNotice)
            }
            return
        }

        executeEditableDriveLinkShare(
            slateId = slateId,
            slateTitle = titleSnapshot,
            activity = activity,
            onLaunchConsent = onLaunchConsent,
            onLaunchActivityConsent = onLaunchActivityConsent,
            preparingNotice = preparingNotice,
            onReady = onReady
        )
    }

    private fun executeEditableDriveLinkShare(
        slateId: String,
        slateTitle: String,
        activity: Activity?,
        onLaunchConsent: (PendingIntent) -> Unit,
        onLaunchActivityConsent: (Intent) -> Unit,
        preparingNotice: String,
        onReady: (shareUrl: String, slateTitle: String) -> Unit
    ) {
        viewModelScope.launch {
            _boardState.update { it.copy(isExporting = true) }
            showToast(preparingNotice)
            saveCurrentBoardInternal(showBadge = false)

            val result = syncEngine.createEditableShareLink(slateId)
            _boardState.update { it.copy(isExporting = false) }

            result.fold(
                onSuccess = { url ->
                    onReady(url, slateTitle)
                },
                onFailure = { err ->
                    if (err is DriveRestClient.DriveException.AuthExpired && activity != null) {
                        val pendingPi = syncEngine.authManager.pendingResolutionIntent
                        val pendingAct = syncEngine.authManager.pendingFallbackActivityIntent
                        pendingPostAuthAction = {
                            executeEditableDriveLinkShare(
                                slateId = slateId,
                                slateTitle = slateTitle,
                                activity = activity,
                                onLaunchConsent = onLaunchConsent,
                                onLaunchActivityConsent = onLaunchActivityConsent,
                                preparingNotice = preparingNotice,
                                onReady = onReady
                            )
                        }
                        when {
                            pendingPi != null -> onLaunchConsent(pendingPi)
                            pendingAct != null -> onLaunchActivityConsent(pendingAct)
                            else -> startDriveSignIn(activity, onLaunchConsent, onLaunchActivityConsent)
                        }
                    } else {
                        showToast(err.localizedMessage ?: "Unable to create Drive share link")
                    }
                }
            )
        }
    }

    /**
     * Imports a `.slate` file opened via Android `ACTION_VIEW` / `ACTION_SEND` and navigates to it.
     */
    fun importExternalSlateUri(
        uri: Uri,
        importedNoticeTemplate: String,
        onImported: (String) -> Unit
    ) {
        viewModelScope.launch {
            val isDark = _homeState.value.darkMode
            val doc = repository.importSlateFromUri(uri, isDark) ?: return@launch
            syncEngine.onLocalSlateSaved(doc.id)
            refreshSlates()
            val notice = String.format(importedNoticeTemplate, doc.title)
            showHomeToast(notice)
            showToast(notice)
            // Force reload if currently viewing same slateId
            if (_boardState.value.slateId == doc.id) {
                _boardState.update { it.copy(slateId = "") }
            }
            if (_noteState.value.slateId == doc.id) {
                _noteState.update { it.copy(slateId = "") }
            }
            onImported(doc.id)
        }
    }

    /**
     * Opens a shared Google Drive file link (`https://drive.google.com/file/d/<id>/...` or raw file ID),
     * binds it so local edits sync back to the **same Drive file**, and navigates to the board.
     */
    fun openSharedDriveLink(
        rawLinkOrId: String,
        activity: Activity?,
        onLaunchConsent: (PendingIntent) -> Unit,
        onLaunchActivityConsent: (Intent) -> Unit,
        invalidLinkMessage: String,
        openingMessage: String,
        signInNeededMessage: String,
        openedNoticeTemplate: String,
        onOpened: (String) -> Unit
    ) {
        val fileId = SlateExportManager.extractDriveFileId(rawLinkOrId)
        if (fileId == null) {
            showHomeToast(invalidLinkMessage)
            showToast(invalidLinkMessage)
            return
        }

        val drive = _homeState.value.driveSync
        if (!drive.isSignedIn) {
            if (activity != null) {
                showHomeToast(signInNeededMessage)
                pendingPostAuthAction = {
                    executeOpenSharedDriveFile(
                        fileId = fileId,
                        activity = activity,
                        onLaunchConsent = onLaunchConsent,
                        onLaunchActivityConsent = onLaunchActivityConsent,
                        openingMessage = openingMessage,
                        openedNoticeTemplate = openedNoticeTemplate,
                        onOpened = onOpened
                    )
                }
                startDriveSignIn(activity, onLaunchConsent, onLaunchActivityConsent)
            } else {
                showHomeToast(signInNeededMessage)
            }
            return
        }

        executeOpenSharedDriveFile(
            fileId = fileId,
            activity = activity,
            onLaunchConsent = onLaunchConsent,
            onLaunchActivityConsent = onLaunchActivityConsent,
            openingMessage = openingMessage,
            openedNoticeTemplate = openedNoticeTemplate,
            onOpened = onOpened
        )
    }

    private fun executeOpenSharedDriveFile(
        fileId: String,
        activity: Activity?,
        onLaunchConsent: (PendingIntent) -> Unit,
        onLaunchActivityConsent: (Intent) -> Unit,
        openingMessage: String,
        openedNoticeTemplate: String,
        onOpened: (String) -> Unit
    ) {
        viewModelScope.launch {
            showHomeToast(openingMessage)
            val result = syncEngine.openSharedDriveFileById(fileId)
            result.fold(
                onSuccess = { doc ->
                    refreshSlates()
                    val msg = String.format(openedNoticeTemplate, doc.title)
                    showHomeToast(msg)
                    if (_boardState.value.slateId == doc.id) {
                        _boardState.update { it.copy(slateId = "") }
                    }
                    if (_noteState.value.slateId == doc.id) {
                        _noteState.update { it.copy(slateId = "") }
                    }
                    onOpened(doc.id)
                },
                onFailure = { err ->
                    if (err is DriveRestClient.DriveException.AuthExpired && activity != null) {
                        val pendingPi = syncEngine.authManager.pendingResolutionIntent
                        val pendingAct = syncEngine.authManager.pendingFallbackActivityIntent
                        pendingPostAuthAction = {
                            executeOpenSharedDriveFile(
                                fileId = fileId,
                                activity = activity,
                                onLaunchConsent = onLaunchConsent,
                                onLaunchActivityConsent = onLaunchActivityConsent,
                                openingMessage = openingMessage,
                                openedNoticeTemplate = openedNoticeTemplate,
                                onOpened = onOpened
                            )
                        }
                        when {
                            pendingPi != null -> onLaunchConsent(pendingPi)
                            pendingAct != null -> onLaunchActivityConsent(pendingAct)
                            else -> startDriveSignIn(activity, onLaunchConsent, onLaunchActivityConsent)
                        }
                    } else {
                        val msg = err.localizedMessage ?: "Unable to open shared Drive file"
                        showHomeToast(msg)
                        showToast(msg)
                    }
                }
            )
        }
    }

    // --- Text Notes Mode (Small-Screen View & Edit Mode) ---

    fun openNote(slateId: String) {
        activeRequestedNoteId = slateId
        if (isNoteSessionActive && _noteState.value.slateId == slateId) {
            startNoteAutoSaveLoop()
            return
        }
        isNoteSessionActive = true
        noteDebouncedSaveJob?.cancel()
        noteAutoSaveJob?.cancel()

        val prevSnapshot = if (_noteState.value.slateId.isNotEmpty() && noteIsDirty) {
            buildCurrentNoteDocumentSnapshot()
        } else {
            null
        }
        noteIsDirty = false
        noteUndoStack.clear()
        noteRedoStack.clear()
        _noteState.value = NoteUiState(
            slateId = "",
            content = "",
            isEditMode = false,
            updatedAt = 0L,
            driveSync = _homeState.value.driveSync
        )

        viewModelScope.launch {
            if (prevSnapshot != null) {
                val savedPrev = repository.saveSlate(prevSnapshot, isDarkCanvas = _homeState.value.darkMode)
                syncEngine.onLocalSlateSaved(savedPrev.id)
            }
            val existedBefore = repository.doesSlateExist(slateId)
            val doc = repository.loadSlate(slateId) ?: repository.createNewSlate(
                defaultTitle = "",
                mode = SlateMode.NOTE
            )
            if (!existedBefore) {
                syncEngine.onLocalSlateSaved(doc.id)
            }
            if (activeRequestedNoteId != slateId) return@launch

            noteUndoStack.clear()
            noteRedoStack.clear()
            noteOpenDocVersion = doc.version
            noteOpenDocFolderId = doc.folderId
            noteOpenDocFolderUpdatedAt = doc.folderUpdatedAt
            noteOpenDocNoteUpdatedAt = doc.noteUpdatedAt
            noteOpenDocColorUpdatedAt = doc.noteColorUpdatedAt
            noteIsDirty = false

            _noteState.update { prev ->
                prev.copy(
                    slateId = doc.id,
                    content = doc.noteText,
                    // Open new blank notes directly in Edit mode; open existing non-empty notes in clean View mode
                    isEditMode = doc.noteText.isBlank(),
                    backupEnabled = doc.backupEnabled,
                    noteColorArgb = doc.noteColorArgb,
                    canUndo = false,
                    canRedo = false,
                    showSavedBadge = false,
                    toastMessage = null,
                    isExporting = false,
                    updatedAt = doc.updatedAt
                )
            }
            startNoteAutoSaveLoop()
        }
    }

    private fun startNoteAutoSaveLoop() {
        noteAutoSaveJob?.cancel()
        noteAutoSaveJob = viewModelScope.launch {
            while (true) {
                delay(45_000L)
                if (_noteState.value.slateId.isNotEmpty() && noteIsDirty) {
                    saveCurrentNoteInternal(showBadge = true)
                }
            }
        }
    }

    private fun scheduleDebouncedNoteSave() {
        noteDebouncedSaveJob?.cancel()
        noteDebouncedSaveJob = viewModelScope.launch {
            delay(1_200L)
            if (_noteState.value.slateId.isNotEmpty() && noteIsDirty) {
                saveCurrentNoteInternal(showBadge = false)
                refreshSlates()
            }
        }
    }

    fun toggleNoteEditMode(editMode: Boolean? = null) {
        val current = _noteState.value
        val nextEdit = editMode ?: !current.isEditMode
        if (current.isEditMode == nextEdit) return
        _noteState.update { it.copy(isEditMode = nextEdit) }
        if (!nextEdit && noteIsDirty) {
            triggerImmediateNoteSave(showBadge = true)
        }
    }

    fun updateNoteContent(newContent: String) {
        val current = _noteState.value
        if (current.content == newContent) return
        if (noteUndoStack.isEmpty() || noteUndoStack.last() != current.content) {
            if (noteUndoStack.size >= 50) noteUndoStack.removeFirst()
            noteUndoStack.addLast(current.content)
        }
        noteRedoStack.clear()
        noteOpenDocNoteUpdatedAt = System.currentTimeMillis()
        noteIsDirty = true
        _noteState.update {
            it.copy(
                content = newContent,
                canUndo = noteUndoStack.isNotEmpty(),
                canRedo = false,
                updatedAt = noteOpenDocNoteUpdatedAt
            )
        }
        scheduleDebouncedNoteSave()
    }

    fun undoNote() {
        val current = _noteState.value
        if (noteUndoStack.isEmpty()) return
        val previous = noteUndoStack.removeLast()
        if (noteRedoStack.size >= 50) noteRedoStack.removeFirst()
        noteRedoStack.addLast(current.content)
        noteOpenDocNoteUpdatedAt = System.currentTimeMillis()
        noteIsDirty = true
        _noteState.update {
            it.copy(
                content = previous,
                canUndo = noteUndoStack.isNotEmpty(),
                canRedo = noteRedoStack.isNotEmpty(),
                updatedAt = noteOpenDocNoteUpdatedAt
            )
        }
        scheduleDebouncedNoteSave()
    }

    fun redoNote() {
        val current = _noteState.value
        if (noteRedoStack.isEmpty()) return
        val restored = noteRedoStack.removeLast()
        if (noteUndoStack.size >= 50) noteUndoStack.removeFirst()
        noteUndoStack.addLast(current.content)
        noteOpenDocNoteUpdatedAt = System.currentTimeMillis()
        noteIsDirty = true
        _noteState.update {
            it.copy(
                content = restored,
                canUndo = noteUndoStack.isNotEmpty(),
                canRedo = noteRedoStack.isNotEmpty(),
                updatedAt = noteOpenDocNoteUpdatedAt
            )
        }
        scheduleDebouncedNoteSave()
    }

    fun toggleChecklistLine(lineIndex: Int) {
        val lines = _noteState.value.content.split('\n').toMutableList()
        if (lineIndex !in lines.indices) return
        val line = lines[lineIndex]
        val updatedLine = when {
            line.startsWith("- [ ] ") -> "- [x] " + line.removePrefix("- [ ] ")
            line.startsWith("- [x] ") -> "- [ ] " + line.removePrefix("- [x] ")
            line.startsWith("- [X] ") -> "- [ ] " + line.removePrefix("- [X] ")
            else -> return
        }
        lines[lineIndex] = updatedLine
        updateNoteContent(lines.joinToString("\n"))
    }

    fun triggerImmediateNoteSave(showBadge: Boolean = true) {
        if (_noteState.value.slateId.isEmpty()) return
        noteDebouncedSaveJob?.cancel()
        noteDebouncedSaveJob = null
        viewModelScope.launch {
            if (noteIsDirty) {
                saveCurrentNoteInternal(showBadge = showBadge)
            }
            refreshSlates()
        }
    }

    fun stopNoteSessionAndSave(expectedSlateId: String? = null) {
        val current = _noteState.value
        if (current.slateId.isEmpty()) return
        if (expectedSlateId != null && current.slateId != expectedSlateId) return
        isNoteSessionActive = false
        if (activeRequestedNoteId == current.slateId) {
            activeRequestedNoteId = ""
        }
        noteAutoSaveJob?.cancel()
        noteAutoSaveJob = null
        noteDebouncedSaveJob?.cancel()
        noteDebouncedSaveJob = null
        val wasDirty = noteIsDirty
        val dirtyDoc = if (wasDirty) {
            noteIsDirty = false
            buildCurrentNoteDocumentSnapshot().copy(
                updatedAt = System.currentTimeMillis(),
                noteUpdatedAt = max(noteOpenDocNoteUpdatedAt, System.currentTimeMillis())
            )
        } else {
            null
        }
        val noteId = current.slateId
        val isDark = _homeState.value.darkMode
        viewModelScope.launch {
            if (dirtyDoc != null) {
                val saved = repository.saveSlate(dirtyDoc, isDarkCanvas = isDark)
                if (_noteState.value.slateId == saved.id) {
                    noteOpenDocVersion = saved.version
                    noteOpenDocFolderId = saved.folderId
                    noteOpenDocFolderUpdatedAt = saved.folderUpdatedAt
                    noteOpenDocNoteUpdatedAt = saved.noteUpdatedAt
                    noteOpenDocColorUpdatedAt = saved.noteColorUpdatedAt
                }
                syncEngine.onLocalSlateSaved(saved.id)
            } else {
                syncEngine.onLocalSlateSaved(noteId)
            }
            refreshSlates()
        }
    }

    private suspend fun saveCurrentNoteInternal(showBadge: Boolean) {
        val s = _noteState.value
        if (s.slateId.isEmpty()) return
        val now = System.currentTimeMillis()
        val doc = SlateDocument(
            id = s.slateId,
            title = "",
            updatedAt = now,
            version = noteOpenDocVersion,
            titleUpdatedAt = 0L,
            folderId = noteOpenDocFolderId,
            folderUpdatedAt = noteOpenDocFolderUpdatedAt,
            backupEnabled = s.backupEnabled,
            mode = SlateMode.NOTE,
            noteText = s.content,
            noteUpdatedAt = max(noteOpenDocNoteUpdatedAt, now),
            noteColorArgb = s.noteColorArgb,
            noteColorUpdatedAt = noteOpenDocColorUpdatedAt
        )
        val saved = repository.saveSlate(doc, isDarkCanvas = _homeState.value.darkMode)
        noteOpenDocVersion = saved.version
        noteOpenDocFolderId = saved.folderId
        noteOpenDocFolderUpdatedAt = saved.folderUpdatedAt
        noteOpenDocNoteUpdatedAt = saved.noteUpdatedAt
        noteOpenDocColorUpdatedAt = saved.noteColorUpdatedAt
        noteIsDirty = false
        _noteState.update { it.copy(updatedAt = saved.updatedAt, noteColorArgb = saved.noteColorArgb) }
        syncEngine.onLocalSlateSaved(saved.id)

        if (showBadge) {
            noteSavedBadgeJob?.cancel()
            _noteState.update { it.copy(showSavedBadge = true) }
            noteSavedBadgeJob = viewModelScope.launch {
                delay(1800L)
                _noteState.update { it.copy(showSavedBadge = false) }
            }
        }
    }

    fun showNoteToast(msg: String) {
        noteToastJob?.cancel()
        _noteState.update { it.copy(toastMessage = msg) }
        noteToastJob = viewModelScope.launch {
            delay(2500L)
            _noteState.update { it.copy(toastMessage = null) }
        }
    }

    fun toggleCurrentNoteBackup() {
        val currentId = _noteState.value.slateId
        if (currentId.isBlank()) return
        val next = !_noteState.value.backupEnabled
        _noteState.update { it.copy(backupEnabled = next) }
        viewModelScope.launch {
            repository.setSlateBackupEnabled(currentId, next)
            noteIsDirty = true
            scheduleDebouncedNoteSave()
            refreshSlates()
        }
        showNoteToast(if (next) "Drive backup enabled for this note" else "Drive backup disabled for this note")
    }

    fun deleteCurrentNote(onDeleted: () -> Unit) {
        val id = _noteState.value.slateId
        if (id.isBlank()) {
            onDeleted()
            return
        }
        noteAutoSaveJob?.cancel()
        noteDebouncedSaveJob?.cancel()
        noteIsDirty = false
        isNoteSessionActive = false
        activeRequestedNoteId = ""
        _noteState.update { NoteUiState() }
        viewModelScope.launch {
            repository.deleteSlate(id)
            syncEngine.onLocalSlateDeleted(id)
            refreshSlates()
            onDeleted()
        }
    }

    private fun buildCurrentNoteDocumentSnapshot(): SlateDocument {
        val s = _noteState.value
        return SlateDocument(
            id = s.slateId,
            title = "",
            updatedAt = System.currentTimeMillis(),
            version = noteOpenDocVersion,
            titleUpdatedAt = 0L,
            folderId = noteOpenDocFolderId,
            folderUpdatedAt = noteOpenDocFolderUpdatedAt,
            backupEnabled = s.backupEnabled,
            mode = SlateMode.NOTE,
            noteText = s.content,
            noteUpdatedAt = noteOpenDocNoteUpdatedAt,
            noteColorArgb = s.noteColorArgb,
            noteColorUpdatedAt = noteOpenDocColorUpdatedAt
        )
    }


    fun exportNotePdfA4(
        solidBgColorArgb: Int,
        onReady: (Uri) -> Unit
    ) {
        val s = _noteState.value
        if (s.isExporting || s.slateId.isBlank()) return
        _noteState.update { it.copy(isExporting = true) }
        viewModelScope.launch {
            saveCurrentNoteInternal(showBadge = false)
            val doc = buildCurrentNoteDocumentSnapshot()
            val uri = repository.exportPdfA4ToShareUri(
                document = doc,
                isDarkCanvas = _homeState.value.darkMode,
                solidBackgroundArgb = solidBgColorArgb
            )
            _noteState.update { it.copy(isExporting = false) }
            if (uri != null) {
                onReady(uri)
            }
        }
    }

    fun shareNoteEditableDriveLink(
        activity: Activity?,
        onLaunchConsent: (PendingIntent) -> Unit,
        onLaunchActivityConsent: (Intent) -> Unit,
        preparingNotice: String,
        signInNeededNotice: String,
        onReady: (shareUrl: String) -> Unit
    ) {
        val s = _noteState.value
        if (s.isExporting || s.slateId.isBlank()) return
        val slateId = s.slateId
        val drive = _homeState.value.driveSync
        if (!drive.isSignedIn) {
            if (activity != null) {
                showNoteToast(signInNeededNotice)
                pendingPostAuthAction = {
                    executeNoteEditableDriveLinkShare(
                        slateId = slateId,
                        activity = activity,
                        onLaunchConsent = onLaunchConsent,
                        onLaunchActivityConsent = onLaunchActivityConsent,
                        preparingNotice = preparingNotice,
                        onReady = onReady
                    )
                }
                startDriveSignIn(activity, onLaunchConsent, onLaunchActivityConsent)
            } else {
                showNoteToast(signInNeededNotice)
            }
            return
        }
        executeNoteEditableDriveLinkShare(
            slateId = slateId,
            activity = activity,
            onLaunchConsent = onLaunchConsent,
            onLaunchActivityConsent = onLaunchActivityConsent,
            preparingNotice = preparingNotice,
            onReady = onReady
        )
    }

    private fun executeNoteEditableDriveLinkShare(
        slateId: String,
        activity: Activity?,
        onLaunchConsent: (PendingIntent) -> Unit,
        onLaunchActivityConsent: (Intent) -> Unit,
        preparingNotice: String,
        onReady: (shareUrl: String) -> Unit
    ) {
        viewModelScope.launch {
            _noteState.update { it.copy(isExporting = true) }
            showNoteToast(preparingNotice)
            saveCurrentNoteInternal(showBadge = false)
            val result = syncEngine.createEditableShareLink(slateId)
            _noteState.update { it.copy(isExporting = false) }
            result.fold(
                onSuccess = { url -> onReady(url) },
                onFailure = { err ->
                    if (err is DriveRestClient.DriveException.AuthExpired && activity != null) {
                        val pendingPi = syncEngine.authManager.pendingResolutionIntent
                        val pendingAct = syncEngine.authManager.pendingFallbackActivityIntent
                        pendingPostAuthAction = {
                            executeNoteEditableDriveLinkShare(
                                slateId = slateId,
                                activity = activity,
                                onLaunchConsent = onLaunchConsent,
                                onLaunchActivityConsent = onLaunchActivityConsent,
                                preparingNotice = preparingNotice,
                                onReady = onReady
                            )
                        }
                        when {
                            pendingPi != null -> onLaunchConsent(pendingPi)
                            pendingAct != null -> onLaunchActivityConsent(pendingAct)
                            else -> startDriveSignIn(activity, onLaunchConsent, onLaunchActivityConsent)
                        }
                    } else {
                        showNoteToast(err.localizedMessage ?: "Unable to create Drive share link")
                    }
                }
            )
        }
    }
}
