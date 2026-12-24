package com.example

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import androidx.test.core.app.ApplicationProvider
import com.savindu.slate.data.SlateRepository
import com.savindu.slate.model.PlacedImageItem
import com.savindu.slate.model.SlateDocument
import com.savindu.slate.model.StrokeItem
import com.savindu.slate.model.StrokePoint
import com.savindu.slate.model.TextBoxItem
import com.savindu.slate.model.ToolType
import com.savindu.slate.sync.SlateCrdtMerger
import com.savindu.slate.sync.SyncMetadataStore
import com.savindu.slate.ui.canvas.StrokeRenderer
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ExampleRobolectricTest {

    @Test
    fun `app name string resource is Slate`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        assertEquals("Slate", appName)
    }

    @Test
    fun `slate repository saves v2 format with version and tombstones and deduplicates images by hash`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val repo = SlateRepository(context)
        val created = repo.createNewSlate("Design Notes")

        assertTrue(repo.getSlateBinaryFile(created.id).name == "slate_${created.id}.slate")
        assertTrue(repo.getThumbnailFile(created.id).name == "slate_${created.id}.png")

        val stroke = StrokeItem(
            id = "s1",
            tool = ToolType.PEN,
            colorArgb = 0xFF2563EBL,
            size = 6f,
            opacity = 1f,
            points = listOf(
                StrokePoint(10f, 10f, 0.8f),
                StrokePoint(45f, 30f, 0.9f),
                StrokePoint(90f, 75f, 0.7f)
            ),
            updatedAt = 1_700_000_100L
        )
        val note = TextBoxItem(
            id = "t1",
            text = "Liquid Glass UI",
            x = 120f,
            y = 140f,
            fontSize = 24f,
            scale = 1f,
            colorArgb = 0xFF181C24L,
            updatedAt = 1_700_000_200L
        )
        val updated = SlateDocument(
            id = created.id,
            title = "Design Notes",
            updatedAt = 1_700_000_500L,
            strokes = listOf(stroke),
            texts = listOf(note),
            images = emptyList(),
            version = created.version,
            titleUpdatedAt = 1_700_000_400L,
            deletedItemIds = mapOf("erased_stroke_99" to 1_700_000_300L)
        )
        val saved = repo.saveSlate(updated, isDarkCanvas = false)
        assertTrue(saved.version > created.version)

        val reloaded = repo.loadSlate(created.id)
        assertNotNull(reloaded)
        assertEquals("Design Notes", reloaded!!.title)
        assertEquals(saved.version, reloaded.version)
        assertEquals(1, reloaded.strokes.size)
        assertEquals(1_700_000_100L, reloaded.strokes[0].updatedAt)
        assertEquals(3, reloaded.strokes[0].points.size)
        assertEquals("Liquid Glass UI", reloaded.texts[0].text)
        assertEquals(1_700_000_300L, reloaded.deletedItemIds["erased_stroke_99"])
        assertTrue(StrokeRenderer.hitTestStroke(stroke, 45f, 30f, 8f))

        // Verify SHA-256 content-addressed image storage deduplicates identical images
        val bmpA = Bitmap.createBitmap(32, 32, Bitmap.Config.ARGB_8888).apply {
            eraseColor(Color.rgb(32, 144, 250))
        }
        val bmpB = Bitmap.createBitmap(32, 32, Bitmap.Config.ARGB_8888).apply {
            eraseColor(Color.rgb(32, 144, 250))
        }
        val importedA = repo.importBitmapDirectly(bmpA)
        val importedB = repo.importBitmapDirectly(bmpB)
        assertNotNull(importedA)
        assertNotNull(importedB)
        assertEquals(importedA!!.first, importedB!!.first)
        assertTrue(importedA.first.startsWith("img_h_") && importedA.first.endsWith(".webp"))
    }

    @Test
    fun `crdt merger combines concurrent items honors tombstones and applies LWW on move and scale`() {
        val sharedStroke = StrokeItem(
            id = "stroke_shared",
            tool = ToolType.PEN,
            colorArgb = 0xFF000000L,
            size = 4f,
            opacity = 1f,
            points = listOf(StrokePoint(0f, 0f, 0.5f), StrokePoint(10f, 10f, 0.5f)),
            updatedAt = 1000L
        )
        val localStroke = sharedStroke.copy(id = "stroke_local_only", updatedAt = 1200L)
        val remoteStroke = sharedStroke.copy(id = "stroke_remote_only", updatedAt = 1300L)

        val imageLocal = PlacedImageItem(
            id = "img_1",
            fileName = "img_h_abc.webp",
            x = 50f,
            y = 60f,
            width = 200f,
            height = 150f,
            scale = 1.0f,
            rotation = 0f,
            updatedAt = 1500L
        )
        // Remote collaborator moved & scaled img_1 later at t=2200L
        val imageRemoteNewer = imageLocal.copy(
            x = 240f,
            y = 310f,
            scale = 1.75f,
            rotation = 15f,
            updatedAt = 2200L
        )

        val localDoc = SlateDocument(
            id = "board_1",
            title = "Local Title",
            updatedAt = 2000L,
            strokes = listOf(sharedStroke, localStroke),
            texts = listOf(
                TextBoxItem("txt_1", "Draft", 10f, 20f, 20f, 1f, 0xFF000000L, updatedAt = 2500L)
            ),
            images = listOf(imageLocal),
            version = 3L,
            titleUpdatedAt = 2600L,
            deletedItemIds = emptyMap()
        )

        val remoteDoc = SlateDocument(
            id = "board_1",
            title = "Older Remote Title",
            updatedAt = 2300L,
            strokes = listOf(remoteStroke),
            texts = listOf(
                TextBoxItem("txt_1", "Old", 10f, 20f, 20f, 1f, 0xFF000000L, updatedAt = 1800L)
            ),
            images = listOf(imageRemoteNewer),
            version = 4L,
            titleUpdatedAt = 1900L,
            // Remote erased stroke_shared at t=1900L (> 1000L)
            deletedItemIds = mapOf("stroke_shared" to 1900L)
        )

        val merged = SlateCrdtMerger.mergeDocuments(localDoc, remoteDoc)

        // Title uses LWW (local 2600L > remote 1900L)
        assertEquals("Local Title", merged.title)
        assertEquals(5L, merged.version) // max(3, 4) + 1

        // stroke_shared was tombstoned; stroke_local_only & stroke_remote_only both survive
        val strokeIds = merged.strokes.map { it.id }.toSet()
        assertFalse("stroke_shared" in strokeIds)
        assertTrue("stroke_local_only" in strokeIds)
        assertTrue("stroke_remote_only" in strokeIds)

        // txt_1 keeps local's newer edit ("Draft" at 2500L > "Old" at 1800L)
        assertEquals("Draft", merged.texts.single().text)

        // img_1 adopts remote's newer move/scale/rotation (2200L > 1500L)
        val mergedImg = merged.images.single()
        assertEquals(240f, mergedImg.x, 0.01f)
        assertEquals(310f, mergedImg.y, 0.01f)
        assertEquals(1.75f, mergedImg.scale, 0.01f)
        assertEquals(15f, mergedImg.rotation, 0.01f)
    }

    @Test
    fun `sync metadata store persists dirty queue tombstones and resets remote ids on account switch`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val store = SyncMetadataStore(context)
        store.bindAuthorizedAccount(
            email = "first@example.com",
            displayName = "First User",
            accessToken = "tok_1",
            tokenExpiresAtMs = System.currentTimeMillis() + 60_000L
        )
        store.updateState {
            it.copy(
                slateFolderId = "folder_1",
                records = mapOf(
                    "slate_abc" to SyncMetadataStore.SlateSyncRecord(
                        slateId = "slate_abc",
                        driveFileId = "drive_file_1",
                        dirtyOffline = false
                    )
                )
            )
        }
        store.markSlateDirty("slate_abc")
        store.recordLocalSlateDeletion("slate_deleted_1", deletedAtMs = 99_000L)

        val reloadedStore = SyncMetadataStore(context)
        val state = reloadedStore.readState()
        assertEquals("first@example.com", state.signedInEmail)
        assertTrue(state.records["slate_abc"]?.dirtyOffline == true)
        assertEquals(99_000L, state.deletedSlates["slate_deleted_1"])

        // Switching to a second Google account clears previous account's remote IDs so local slates upload fresh
        reloadedStore.bindAuthorizedAccount(
            email = "second@example.com",
            displayName = "Second User",
            accessToken = "tok_2",
            tokenExpiresAtMs = System.currentTimeMillis() + 60_000L
        )
        val switched = reloadedStore.readState()
        assertEquals("second@example.com", switched.signedInEmail)
        assertEquals(null, switched.slateFolderId)
        assertTrue(switched.records.isEmpty())
    }

    @Test
    fun `drive auth manager handles non ok consent intent result without throwing error 8`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val store = SyncMetadataStore(context)
        val authManager = com.savindu.slate.sync.DriveAuthManager(context, store)

        // Null data + RESULT_CANCELED should return Cancelled cleanly rather than Failed(8)
        val cancelledResult = authManager.handleConsentIntentResult(
            resultCode = android.app.Activity.RESULT_CANCELED,
            data = null,
            pendingEmail = null,
            pendingDisplayName = null
        )
        assertTrue(cancelledResult is com.savindu.slate.sync.DriveAuthManager.AuthStepResult.Cancelled)

        // Non-null empty intent + RESULT_CANCELED previously threw ApiException(8) in getAuthorizationResultFromIntent;
        // verify it no longer surfaces Failed("Drive permission failed (8)")
        val emptyIntentResult = authManager.handleConsentIntentResult(
            resultCode = android.app.Activity.RESULT_CANCELED,
            data = android.content.Intent(),
            pendingEmail = "user@example.com",
            pendingDisplayName = "User"
        )
        assertFalse(
            emptyIntentResult is com.savindu.slate.sync.DriveAuthManager.AuthStepResult.Failed &&
                emptyIntentResult.message.contains("Drive permission failed (8)")
        )
    }

    @Test
    fun `select tool splits partial text and partial strokes by lasso and moves selected parts`() {
        // Multi-word typed text box: "Hello World" at (100, 100)
        val note = TextBoxItem(
            id = "note_1",
            text = "Hello World",
            x = 100f,
            y = 100f,
            fontSize = 22f,
            scale = 1f,
            colorArgb = 0xFF181C24L
        )
        // Continuous horizontal handwritten stroke spanning from x=100 to x=300 at y=200
        val stroke = StrokeItem(
            id = "stroke_long",
            tool = ToolType.PEN,
            colorArgb = 0xFF2563EBL,
            size = 5f,
            opacity = 1f,
            points = listOf(
                StrokePoint(100f, 200f, 1f),
                StrokePoint(180f, 200f, 1f),
                StrokePoint(280f, 200f, 1f)
            )
        )

        // Lasso enclosing only "World" (approx x=170..260, y=90..150) and the right half of the stroke (x=190..300, y=180..220)
        val lassoForTextPart = listOf(
            androidx.compose.ui.geometry.Offset(168f, 90f),
            androidx.compose.ui.geometry.Offset(270f, 90f),
            androidx.compose.ui.geometry.Offset(270f, 150f),
            androidx.compose.ui.geometry.Offset(168f, 150f)
        )

        val textPartition = com.savindu.slate.ui.canvas.CanvasSelectionHelper.partitionSelectionByLasso(
            rawLassoPoints = lassoForTextPart,
            strokes = emptyList(),
            texts = listOf(note),
            images = emptyList()
        )
        assertTrue(textPartition.hasSelection)
        assertEquals(2, textPartition.updatedTexts.size)
        val selectedWord = textPartition.updatedTexts.single { it.id in textPartition.selectedTextIds }
        val remainingWord = textPartition.updatedTexts.single { it.id !in textPartition.selectedTextIds }
        assertEquals("World", selectedWord.text)
        assertEquals("Hello", remainingWord.text)
        assertTrue(selectedWord.x > remainingWord.x)

        // Partial stroke lasso enclosing right half of stroke (x=200..300, y=185..215)
        val lassoForStrokePart = listOf(
            androidx.compose.ui.geometry.Offset(200f, 185f),
            androidx.compose.ui.geometry.Offset(300f, 185f),
            androidx.compose.ui.geometry.Offset(300f, 215f),
            androidx.compose.ui.geometry.Offset(200f, 215f)
        )
        val strokePartition = com.savindu.slate.ui.canvas.CanvasSelectionHelper.partitionSelectionByLasso(
            rawLassoPoints = lassoForStrokePart,
            strokes = listOf(stroke),
            texts = emptyList(),
            images = emptyList()
        )
        assertTrue(strokePartition.hasSelection)
        assertTrue(strokePartition.updatedStrokes.size >= 2)
        assertEquals(1, strokePartition.selectedStrokeIds.size)
    }

    @Test
    fun `customizable favourites persist variable number of presets across sessions`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val repo = SlateRepository(context)
        val customPresets = listOf(
            com.savindu.slate.model.ToolPreset(ToolType.PEN, 0xFF181C24L, 4f, 1f),
            com.savindu.slate.model.ToolPreset(ToolType.PEN, 0xFF10B981L, 8f, 0.9f),
            com.savindu.slate.model.ToolPreset(ToolType.PEN, 0xFFF43F5EL, 12f, 0.85f),
            com.savindu.slate.model.ToolPreset(ToolType.HIGHLIGHTER, 0xFFF59E0BL, 28f, 0.4f),
            com.savindu.slate.model.ToolPreset(ToolType.PEN, 0xFF8B5CF6L, 6f, 1f)
        )
        repo.savePreferences(
            SlateRepository.AppPreferences(
                darkModeOverride = false,
                favourites = customPresets,
                activeFavouriteIndex = 4,
                handDrawEnabled = true
            )
        )

        val loaded = repo.loadPreferences()
        assertEquals(5, loaded.favourites.size)
        assertEquals(4, loaded.activeFavouriteIndex)
        assertTrue(loaded.favourites[4].matches(customPresets[4]))
        assertTrue(loaded.handDrawEnabled)
    }

    @Test
    fun `select tool supports toggling between freeform lasso and rectangle marquee modes`() {
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        val vm = com.savindu.slate.viewmodel.SlateViewModel(app)

        // Select tool activates cleanly on 1st touch WITHOUT showing the mode bar, defaulting to FREEFORM
        vm.onToolTapped(ToolType.SELECT)
        assertEquals(ToolType.SELECT, vm.boardState.value.activeTool)
        assertEquals(com.savindu.slate.model.SelectionMode.FREEFORM, vm.boardState.value.selectionMode)
        org.junit.Assert.assertFalse(vm.boardState.value.showSelectionModeBar)

        // Second touch of Select tool opens the Freeform / Rectangle selection bar
        vm.onToolTapped(ToolType.SELECT)
        assertTrue(vm.boardState.value.showSelectionModeBar)

        // Tapping mode toggle switches to RECTANGLE and back to FREEFORM
        vm.setSelectionMode(com.savindu.slate.model.SelectionMode.RECTANGLE)
        assertEquals(com.savindu.slate.model.SelectionMode.RECTANGLE, vm.boardState.value.selectionMode)
        vm.setSelectionMode(com.savindu.slate.model.SelectionMode.FREEFORM)
        assertEquals(com.savindu.slate.model.SelectionMode.FREEFORM, vm.boardState.value.selectionMode)

        // Third touch of Select tool hides the mode bar
        vm.onToolTapped(ToolType.SELECT)
        org.junit.Assert.assertFalse(vm.boardState.value.showSelectionModeBar)

        // Verify Rectangle mode selects with just 2 corner points (start -> end) vs Freeform mode
        val leftNote = TextBoxItem("n_left", "Alpha", 40f, 50f, 22f, 1f, 0xFF181C24L)
        val rightNote = TextBoxItem("n_right", "Beta", 320f, 50f, 22f, 1f, 0xFF181C24L)

        val rectSelection = com.savindu.slate.ui.canvas.CanvasSelectionHelper.partitionSelectionByLasso(
            rawLassoPoints = listOf(
                androidx.compose.ui.geometry.Offset(30f, 40f),
                androidx.compose.ui.geometry.Offset(180f, 120f)
            ),
            strokes = emptyList(),
            texts = listOf(leftNote, rightNote),
            images = emptyList(),
            selectionMode = com.savindu.slate.model.SelectionMode.RECTANGLE
        )
        assertTrue(rectSelection.hasSelection)
        assertEquals(setOf("n_left"), rectSelection.selectedTextIds)

        // Verify measured TextWorldLayout splits high-DPI rendered multi-word text accurately
        val measuredText = "Design System"
        val charRects = measuredText.indices.map { idx ->
            val left = 100f + 28f + idx * 30f
            androidx.compose.ui.geometry.Rect(left, 118f, left + 28f, 174f)
        }
        val measuredLayout = com.savindu.slate.model.TextWorldLayout(
            text = measuredText,
            x = 100f,
            y = 100f,
            fontSize = 22f,
            scale = 1f,
            boxBoundsWorld = androidx.compose.ui.geometry.Rect(100f, 100f, 540f, 192f),
            padLeftWorld = 28f,
            padTopWorld = 18f,
            charBoundsWorld = charRects
        )
        val highDpiNote = TextBoxItem("n_dpi", measuredText, 100f, 100f, 22f, 1f, 0xFF181C24L)
        // Rectangle around "System" (indices 7..12 => x ~ 338..518)
        val dpiSplit = com.savindu.slate.ui.canvas.CanvasSelectionHelper.partitionSelectionByLasso(
            rawLassoPoints = listOf(
                androidx.compose.ui.geometry.Offset(330f, 95f),
                androidx.compose.ui.geometry.Offset(535f, 195f)
            ),
            strokes = emptyList(),
            texts = listOf(highDpiNote),
            images = emptyList(),
            selectionMode = com.savindu.slate.model.SelectionMode.RECTANGLE,
            textLayouts = mapOf("n_dpi" to measuredLayout)
        )
        assertTrue(dpiSplit.hasSelection)
        val detachedWord = dpiSplit.updatedTexts.single { it.id in dpiSplit.selectedTextIds }
        val keptWord = dpiSplit.updatedTexts.single { it.id !in dpiSplit.selectedTextIds }
        assertEquals("System", detachedWord.text)
        assertEquals("Design", keptWord.text)
    }

    @Test
    fun `folder explorer supports creating nested folders moving slates and cycle safe folder moves`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val repo = SlateRepository(context)

        val workFolder = repo.createFolder("Work", parentId = null)
        val designSubfolder = repo.createFolder("UI Explorations", parentId = workFolder.id)
        val archiveFolder = repo.createFolder("Archive", parentId = null)

        val rootSlate = repo.createNewSlate("Root Sketch", folderId = null)
        val workSlate = repo.createNewSlate("Sprint Architecture", folderId = workFolder.id)

        val allFolders = repo.listFolders()
        val allSlates = repo.listSlates()

        val rootUi = com.savindu.slate.viewmodel.HomeUiState(
            slates = allSlates,
            folders = allFolders,
            currentFolderId = null
        )
        assertTrue(rootUi.visibleFolders.any { it.id == workFolder.id })
        assertTrue(rootUi.visibleSlates.any { it.id == rootSlate.id })
        assertFalse(rootUi.visibleSlates.any { it.id == workSlate.id })

        // Navigating into Work -> UI Explorations updates breadcrumbs and visible items
        val nestedUi = rootUi.copy(currentFolderId = designSubfolder.id)
        assertEquals(listOf(workFolder.id, designSubfolder.id), nestedUi.breadcrumbPath().map { it.id })

        // Move rootSlate into UI Explorations subfolder and verify V3 binary persistence
        assertTrue(repo.moveSlateToFolder(rootSlate.id, designSubfolder.id))
        val reloadedSlate = repo.loadSlate(rootSlate.id)
        assertNotNull(reloadedSlate)
        assertEquals(designSubfolder.id, reloadedSlate!!.folderId)

        // Prevent moving Work folder into its own descendant UI Explorations
        assertFalse(repo.moveFolder(workFolder.id, designSubfolder.id))
        assertFalse(repo.moveFolder(workFolder.id, workFolder.id))

        // Allow moving Archive folder into Work folder
        assertTrue(repo.moveFolder(archiveFolder.id, workFolder.id))
        val movedArchive = repo.listFolders().first { it.id == archiveFolder.id }
        assertEquals(workFolder.id, movedArchive.parentId)

        // Deleting UI Explorations re-parents rootSlate safely up into Work folder
        repo.deleteFolder(designSubfolder.id)
        val reparentedSlate = repo.loadSlate(rootSlate.id)
        assertEquals(workFolder.id, reparentedSlate?.folderId)
    }

    @Test
    fun `hold on drawing space pastes system clipboard text and copied board selections at target world point`() {
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        val clipboard = app.getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
        val vm = com.savindu.slate.viewmodel.SlateViewModel(app)

        // 1. Put plain text onto Android ClipboardManager and paste at (320, 440)
        clipboard.setPrimaryClip(android.content.ClipData.newPlainText("test", "Pasted from Hold"))
        val targetA = androidx.compose.ui.geometry.Offset(320f, 440f)
        vm.pasteAtWorldPosition(app, targetA, "Nothing to paste")

        val pastedNote = vm.boardState.value.texts.firstOrNull { it.text == "Pasted from Hold" }
        assertNotNull(pastedNote)
        assertEquals(320f - 36f, pastedNote!!.x, 0.5f)

        // 2. Draw a stroke, select it via Rectangle Select, Copy, and Paste at a new world point (700, 600)
        vm.onToolTapped(ToolType.PEN)
        vm.commitStroke(
            listOf(
                StrokePoint(50f, 60f, 0.8f),
                StrokePoint(90f, 80f, 0.8f),
                StrokePoint(130f, 100f, 0.8f)
            )
        )
        assertEquals(1, vm.boardState.value.strokes.size)

        vm.onToolTapped(ToolType.SELECT)
        vm.setSelectionMode(com.savindu.slate.model.SelectionMode.RECTANGLE)
        vm.commitLassoSelection(
            listOf(
                androidx.compose.ui.geometry.Offset(30f, 40f),
                androidx.compose.ui.geometry.Offset(150f, 120f)
            )
        )
        assertTrue(vm.boardState.value.hasCopyableSelection)

        vm.copyCurrentSelection(app, "Copied")
        val targetB = androidx.compose.ui.geometry.Offset(700f, 600f)
        vm.pasteAtWorldPosition(app, targetB, "Nothing to paste")

        assertEquals(2, vm.boardState.value.strokes.size)
        val duplicatedStroke = vm.boardState.value.strokes.last()
        val dupCenter = duplicatedStroke.bounds().center
        assertEquals(700f, dupCenter.x, 2f)
        assertEquals(600f, dupCenter.y, 2f)
    }

    @Test
    fun `shapes hold editable text persist in v4 format merge via crdt and zoom indicator resets around center`() = runTest {
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        val repo = SlateRepository(app)
        val vm = com.savindu.slate.viewmodel.SlateViewModel(app)

        // 1. Activate Shapes tool, open popover on second tap, configure Diamond shape
        vm.onToolTapped(ToolType.SHAPE)
        assertEquals(ToolType.SHAPE, vm.boardState.value.activeTool)
        vm.onToolTapped(ToolType.SHAPE)
        assertEquals(com.savindu.slate.viewmodel.ActivePopover.SHAPE, vm.boardState.value.activePopover)

        vm.updateShapeSettings(
            kind = com.savindu.slate.model.ShapeKind.DIAMOND,
            color = 0xFF2563EBL,
            strokeWidth = 4f,
            fillAlpha = 0.14f,
            fontSize = 22f
        )

        // 2. Drag to create a shape and type text inside its internal text field
        vm.placeOrCreateShape(
            startWorld = androidx.compose.ui.geometry.Offset(100f, 120f),
            endWorld = androidx.compose.ui.geometry.Offset(340f, 280f)
        )
        assertEquals(1, vm.boardState.value.shapes.size)
        val createdShape = vm.boardState.value.shapes.single()
        assertEquals(createdShape.id, vm.boardState.value.editingShapeId)
        assertEquals(com.savindu.slate.model.ShapeKind.DIAMOND, createdShape.kind)
        assertEquals(240f, createdShape.width, 0.1f)
        assertEquals(160f, createdShape.height, 0.1f)

        vm.updateShapeText(createdShape.id, "Decision Node")
        assertEquals("Decision Node", vm.boardState.value.shapes.single().text)

        // 3. Persist in V4 binary format and reload with text intact
        val doc = repo.createNewSlate("Flowchart Board")
        val savedDoc = repo.saveSlate(
            doc.copy(shapes = vm.boardState.value.shapes),
            isDarkCanvas = false
        )
        val reloaded = repo.loadSlate(savedDoc.id)
        assertNotNull(reloaded)
        assertEquals(1, reloaded!!.shapes.size)
        val reloadedShape = reloaded.shapes.single()
        assertEquals(com.savindu.slate.model.ShapeKind.DIAMOND, reloadedShape.kind)
        assertEquals("Decision Node", reloadedShape.text)
        assertEquals(0xFF2563EBL, reloadedShape.strokeColorArgb)

        // 4. Verify CRDT LWW merge preserves newer shape text & resized dimensions
        val remoteUpdatedShape = reloadedShape.copy(
            text = "Approved Node",
            width = 300f,
            updatedAt = reloadedShape.updatedAt + 5_000L
        )
        val merged = SlateCrdtMerger.mergeDocuments(
            reloaded,
            reloaded.copy(shapes = listOf(remoteUpdatedShape), version = reloaded.version + 1)
        )
        assertEquals("Approved Node", merged.shapes.single().text)
        assertEquals(300f, merged.shapes.single().width, 0.1f)

        // 5. Verify Zoom Level Indicator math & resetZoomToDefault preserves world point at viewport center
        val screenCenter = androidx.compose.ui.geometry.Offset(540f, 960f)
        vm.updateViewport(scale = 2.25f, offset = androidx.compose.ui.geometry.Offset(-210f, -340f))
        assertEquals(225, kotlin.math.round(vm.boardState.value.zoomScale * 100f).toInt())

        val worldBeforeReset = androidx.compose.ui.geometry.Offset(
            (screenCenter.x - vm.boardState.value.panOffset.x) / vm.boardState.value.zoomScale,
            (screenCenter.y - vm.boardState.value.panOffset.y) / vm.boardState.value.zoomScale
        )
        vm.resetZoomToDefault(screenCenter)
        assertEquals(1.0f, vm.boardState.value.zoomScale, 0.001f)
        val worldAfterReset = androidx.compose.ui.geometry.Offset(
            (screenCenter.x - vm.boardState.value.panOffset.x) / vm.boardState.value.zoomScale,
            (screenCenter.y - vm.boardState.value.panOffset.y) / vm.boardState.value.zoomScale
        )
        assertEquals(worldBeforeReset.x, worldAfterReset.x, 0.05f)
        assertEquals(worldBeforeReset.y, worldAfterReset.y, 0.05f)
    }

    @Test
    fun `horizontal folder drawer builds expandable tree and filters all slates unfiled and nested folders`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val repo = SlateRepository(context)

        val clinical = repo.createFolder("clinical", parentId = null)
        val icu = repo.createFolder("ICU", parentId = clinical.id)
        val ivog = repo.createFolder("IVOG", parentId = clinical.id)
        val appliedSci = repo.createFolder("applied science", parentId = null)
        val anatomy = repo.createFolder("Anatomy", parentId = appliedSci.id)

        val unfiledSlate = repo.createNewSlate("Quick Scratch", folderId = null)
        val icuSlate = repo.createNewSlate("Handwritten note 29/10", folderId = icu.id)
        val ivogSlate = repo.createNewSlate("OBGYN Ward", folderId = ivog.id)
        val anatomySlate = repo.createNewSlate("Thorax", folderId = anatomy.id)

        val folders = repo.listFolders()
        val slates = repo.listSlates()

        // 1. Expand "clinical" while keeping "applied science" collapsed in drawer tree
        val treeNodes = com.savindu.slate.ui.home.buildDrawerFolderTree(
            allFolders = folders,
            expandedIds = setOf(clinical.id)
        )
        assertEquals(
            listOf("applied science", "clinical", "ICU", "IVOG"),
            treeNodes.map { it.folder.name }
        )
        val appliedNode = treeNodes.first { it.folder.id == appliedSci.id }
        assertTrue(appliedNode.hasChildren)
        assertFalse(appliedNode.isExpanded)

        val icuNode = treeNodes.first { it.folder.id == icu.id }
        assertEquals(1, icuNode.depth)
        assertFalse(icuNode.hasChildren)

        // 2. Verify All Slates (default), Unfiled, and specific Folder views + subtree counts
        val allSlatesUi = com.savindu.slate.viewmodel.HomeUiState(
            slates = slates,
            folders = folders,
            currentFolderId = null,
            showUnfiledOnly = false
        )
        assertEquals(4, allSlatesUi.displayedSlates.size)
        assertEquals(1, allSlatesUi.unfiledSlateCount)
        assertEquals(2, allSlatesUi.countSlatesInFolderTree(clinical.id))
        assertEquals(1, allSlatesUi.countSlatesInFolderTree(icu.id))
        assertEquals(1, allSlatesUi.countSlatesInFolderTree(appliedSci.id))

        val unfiledUi = allSlatesUi.copy(showUnfiledOnly = true)
        assertEquals(listOf(unfiledSlate.id), unfiledUi.displayedSlates.map { it.id })

        val icuUi = allSlatesUi.copy(currentFolderId = icu.id, showUnfiledOnly = false)
        assertEquals(listOf(icuSlate.id), icuUi.displayedSlates.map { it.id })
        assertEquals(listOf("clinical", "ICU"), icuUi.breadcrumbPath().map { it.name })
    }

    @Test
    fun `page templates persist in v5 format merge via crdt and horizontal vertical scroll locks work independently`() = runTest {
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        val repo = SlateRepository(app)

        // 1. Persist each template type in V5 format and verify renameSlate preserves template
        val created = repo.createNewSlate("Lecture Notes")
        assertEquals(com.savindu.slate.model.PageTemplate.BLANK, created.pageTemplate)

        val cornellSaved = repo.saveSlate(
            created.copy(
                pageTemplate = com.savindu.slate.model.PageTemplate.CORNELL,
                templateUpdatedAt = 5_000L
            ),
            isDarkCanvas = false
        )
        assertEquals(com.savindu.slate.model.PageTemplate.CORNELL, cornellSaved.pageTemplate)

        repo.renameSlate(created.id, "Cornell Clinical Notes")
        val reloaded = repo.loadSlate(created.id)
        assertNotNull(reloaded)
        assertEquals("Cornell Clinical Notes", reloaded!!.title)
        assertEquals(com.savindu.slate.model.PageTemplate.CORNELL, reloaded.pageTemplate)
        assertEquals(5_000L, reloaded.templateUpdatedAt)

        // 2. Verify CRDT LWW merge for pageTemplate
        val remoteSquare = reloaded.copy(
            pageTemplate = com.savindu.slate.model.PageTemplate.SQUARE_GRID,
            templateUpdatedAt = 9_500L,
            version = reloaded.version + 1
        )
        assertTrue(SlateCrdtMerger.hasContentDifference(reloaded, remoteSquare))
        val merged = SlateCrdtMerger.mergeDocuments(reloaded, remoteSquare)
        assertEquals(com.savindu.slate.model.PageTemplate.SQUARE_GRID, merged.pageTemplate)
        assertEquals(9_500L, merged.templateUpdatedAt)

        // 3. Verify solid-background export renders template lines while transparent PNG stays transparent
        val solidBmp = StrokeRenderer.renderDocumentToBitmap(
            document = merged,
            imageLookup = { null },
            maxDimensionPx = 320,
            paddingWorld = 24f,
            solidBackgroundColorArgb = 0xFFF7F8FA.toInt(),
            isDarkCanvas = false
        )
        assertTrue(solidBmp.width >= 64 && solidBmp.height >= 64)

        val transparentBmp = StrokeRenderer.renderDocumentToBitmap(
            document = merged,
            imageLookup = { null },
            maxDimensionPx = 320,
            paddingWorld = 24f,
            solidBackgroundColorArgb = null,
            isDarkCanvas = false
        )
        assertEquals(0, Color.alpha(transparentBmp.getPixel(10, 10)))

        // 4. Verify separate Horizontal and Vertical Scroll Locks in SlateViewModel + AppPreferences
        val vm = com.savindu.slate.viewmodel.SlateViewModel(app)
        vm.updateViewport(1f, androidx.compose.ui.geometry.Offset(10f, 20f))
        assertEquals(10f, vm.boardState.value.panOffset.x, 0.01f)
        assertEquals(20f, vm.boardState.value.panOffset.y, 0.01f)

        // Lock Horizontal only -> X stays locked at 10f, Y pans freely to 85f
        vm.toggleHorizontalScrollLock()
        assertTrue(vm.boardState.value.lockHorizontalScroll)
        assertFalse(vm.boardState.value.lockVerticalScroll)
        vm.updateViewport(1f, androidx.compose.ui.geometry.Offset(140f, 85f))
        assertEquals(10f, vm.boardState.value.panOffset.x, 0.01f)
        assertEquals(85f, vm.boardState.value.panOffset.y, 0.01f)

        // Lock Vertical as well -> both X and Y stay locked
        vm.toggleVerticalScrollLock()
        assertTrue(vm.boardState.value.lockHorizontalScroll)
        assertTrue(vm.boardState.value.lockVerticalScroll)
        vm.updateViewport(1f, androidx.compose.ui.geometry.Offset(-50f, -90f))
        assertEquals(10f, vm.boardState.value.panOffset.x, 0.01f)
        assertEquals(85f, vm.boardState.value.panOffset.y, 0.01f)

        // Unlock Horizontal while keeping Vertical locked -> X pans freely to -40f, Y stays at 85f
        vm.toggleHorizontalScrollLock()
        assertFalse(vm.boardState.value.lockHorizontalScroll)
        assertTrue(vm.boardState.value.lockVerticalScroll)
        vm.updateViewport(1f, androidx.compose.ui.geometry.Offset(-40f, 300f))
        assertEquals(-40f, vm.boardState.value.panOffset.x, 0.01f)
        assertEquals(85f, vm.boardState.value.panOffset.y, 0.01f)
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
        vm.cancelPendingSavesForTest()

        // Verify AppPreferences round-trip for separate scroll locks
        repo.savePreferences(
            SlateRepository.AppPreferences(
                darkModeOverride = false,
                favourites = com.savindu.slate.model.DefaultFavourites,
                activeFavouriteIndex = 0,
                handDrawEnabled = true,
                lockHorizontalScroll = true,
                lockVerticalScroll = false
            )
        )
        val loadedPrefs = repo.loadPreferences()
        assertTrue(loadedPrefs.lockHorizontalScroll)
        assertFalse(loadedPrefs.lockVerticalScroll)
    }

    @Test
    fun `zoom lock locks zoom scale and reset while allowing pan and persists in preferences`() = runTest {
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        val repo = SlateRepository(app)
        val vm = com.savindu.slate.viewmodel.SlateViewModel(app)

        // Ensure unlocked initially -> zoom and pan both update
        vm.updateViewport(1.8f, androidx.compose.ui.geometry.Offset(25f, 40f))
        assertEquals(1.8f, vm.boardState.value.zoomScale, 0.01f)
        assertEquals(25f, vm.boardState.value.panOffset.x, 0.01f)
        assertEquals(40f, vm.boardState.value.panOffset.y, 0.01f)

        // Toggle Zoom Lock ON -> zoomScale stays locked at 1.8f even if pinch attempts 3.2f, while 2-finger pan updates
        vm.toggleZoomLock("Zoom locked", "Zoom unlocked")
        assertTrue(vm.boardState.value.zoomLocked)
        vm.updateViewport(3.2f, androidx.compose.ui.geometry.Offset(120f, -65f))
        assertEquals(1.8f, vm.boardState.value.zoomScale, 0.01f)
        assertEquals(120f, vm.boardState.value.panOffset.x, 0.01f)
        assertEquals(-65f, vm.boardState.value.panOffset.y, 0.01f)

        // Tapping zoom reset while locked keeps zoom at 1.8f
        vm.resetZoomToDefault(androidx.compose.ui.geometry.Offset(540f, 960f), "Zoom locked")
        assertEquals(1.8f, vm.boardState.value.zoomScale, 0.01f)

        // Unlock Zoom -> resetZoomToDefault restores 1.0f cleanly
        vm.toggleZoomLock("Zoom locked", "Zoom unlocked")
        assertFalse(vm.boardState.value.zoomLocked)
        vm.resetZoomToDefault(androidx.compose.ui.geometry.Offset(540f, 960f), "Zoom locked")
        assertEquals(1.0f, vm.boardState.value.zoomScale, 0.01f)

        // Verify zoomLocked persists in AppPreferences
        repo.savePreferences(
            SlateRepository.AppPreferences(
                darkModeOverride = false,
                favourites = com.savindu.slate.model.DefaultFavourites,
                activeFavouriteIndex = 0,
                handDrawEnabled = false,
                lockHorizontalScroll = false,
                lockVerticalScroll = false,
                zoomLocked = true
            )
        )
        assertTrue(repo.loadPreferences().zoomLocked)
    }

    @Test
    fun `original slate format export embeds image assets and imports cleanly and pdf exports multi page A4`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val repo = SlateRepository(context)

        // 1. Import an image and build a tall multi-page note with strokes, shapes, text, and image
        val sampleBmp = Bitmap.createBitmap(48, 36, Bitmap.Config.ARGB_8888).apply {
            eraseColor(Color.rgb(16, 185, 129))
        }
        val importedImg = repo.importBitmapDirectly(sampleBmp)
        assertNotNull(importedImg)
        val (imgFileName, dims) = importedImg!!

        val doc = SlateDocument(
            id = "export_test_doc",
            title = "Cardiology Lecture",
            updatedAt = 1_710_000_000L,
            strokes = listOf(
                StrokeItem(
                    id = "st_top",
                    tool = ToolType.PEN,
                    colorArgb = 0xFF181C24L,
                    size = 5f,
                    opacity = 1f,
                    points = listOf(StrokePoint(80f, 120f, 0.8f), StrokePoint(260f, 180f, 0.9f))
                ),
                StrokeItem(
                    id = "st_page2",
                    tool = ToolType.HIGHLIGHTER,
                    colorArgb = 0xFFFACC15L,
                    size = 20f,
                    opacity = 0.45f,
                    // Far down vertically -> spans onto page 2+ of A4
                    points = listOf(StrokePoint(100f, 1950f, 0.8f), StrokePoint(420f, 2050f, 0.8f))
                )
            ),
            texts = listOf(
                TextBoxItem("tx_1", "Murmur grading notes", 90f, 240f, 22f, 1f, 0xFF181C24L)
            ),
            images = listOf(
                PlacedImageItem(
                    id = "im_1",
                    fileName = imgFileName,
                    x = 120f,
                    y = 340f,
                    width = dims.first.toFloat(),
                    height = dims.second.toFloat()
                )
            ),
            shapes = listOf(
                com.savindu.slate.model.ShapeItem(
                    id = "sh_1",
                    kind = com.savindu.slate.model.ShapeKind.ROUNDED_RECT,
                    x = 100f,
                    y = 520f,
                    width = 240f,
                    height = 110f,
                    strokeColorArgb = 0xFF2563EBL,
                    text = "A4 Diagram Box"
                )
            ),
            pageTemplate = com.savindu.slate.model.PageTemplate.RULED
        )

        // 2. Encode & decode .slate with embedded image assets (Share Option 1)
        val exportedBytes = com.savindu.slate.data.SlateExportManager.encodeSlateWithEmbeddedAssets(doc) { name ->
            repo.getImageFile(name).takeIf { it.exists() }?.readBytes()
        }
        assertTrue(exportedBytes.isNotEmpty())

        // Delete local image file to prove import restores it from embedded SAST trailer
        repo.getImageFile(imgFileName).delete()
        assertFalse(repo.getImageFile(imgFileName).exists())

        val importedDoc = repo.importSlateFromBytes(exportedBytes, isDarkCanvas = false)
        assertNotNull(importedDoc)
        assertEquals("Cardiology Lecture", importedDoc!!.title)
        assertEquals(2, importedDoc.strokes.size)
        assertEquals(1, importedDoc.shapes.size)
        assertTrue(repo.getImageFile(imgFileName).exists())

        // 3. Single-page vector PDF export for drawing boards (while A4 rect helper remains for legacy checks)
        val pageRects = com.savindu.slate.data.SlateExportManager.computeA4PageWorldRects(doc)
        assertTrue("Tall vertical note should paginate into >= 2 A4 rects", pageRects.size >= 2)
        val firstRatio = pageRects.first().height / pageRects.first().width
        val expectedA4Ratio = com.savindu.slate.data.SlateExportManager.A4_HEIGHT_PT.toFloat() /
            com.savindu.slate.data.SlateExportManager.A4_WIDTH_PT.toFloat()
        assertEquals(expectedA4Ratio, firstRatio, 0.02f)

        val pdfOut = java.io.File(context.cacheDir, "test_board_single_page.pdf")
        val progressEvents = mutableListOf<com.savindu.slate.data.SlateExportManager.PdfExportProgress>()
        val pageCount = com.savindu.slate.data.SlateExportManager.renderBoardToSinglePagePdfFile(
            context = context,
            document = doc,
            imageFileLookup = { name -> repo.getImageFile(name).takeIf { it.exists() } },
            isDarkCanvas = false,
            solidBackgroundArgb = 0xFFF7F8FA.toInt(),
            imageQuality = com.savindu.slate.data.SlateExportManager.PdfImageQuality.HIGH_180,
            outFile = pdfOut,
            onProgress = { progressEvents.add(it) }
        )
        assertEquals("Drawing boards must export as exactly 1 PDF page", 1, pageCount)
        assertTrue(pdfOut.exists() && pdfOut.length() > 256L)
        val pdfBytes = pdfOut.readBytes()
        val pdfHeader = String(pdfBytes, 0, 5, Charsets.US_ASCII)
        assertEquals("%PDF-", pdfHeader)
        val pdfAscii = String(pdfBytes, Charsets.ISO_8859_1)
        assertTrue("Single-page PDF catalog must have /Count 1", pdfAscii.contains("/Count 1"))
        assertTrue(
            "Progress callbacks should report measuring, images, drawing, and writing",
            progressEvents.any { it.stage == com.savindu.slate.data.SlateExportManager.PdfExportStage.MEASURING } &&
                progressEvents.any { it.stage == com.savindu.slate.data.SlateExportManager.PdfExportStage.PREPARING_IMAGES } &&
                progressEvents.any { it.stage == com.savindu.slate.data.SlateExportManager.PdfExportStage.DRAWING } &&
                progressEvents.any { it.stage == com.savindu.slate.data.SlateExportManager.PdfExportStage.WRITING && it.fraction >= 1f }
        )
        pdfOut.delete()

        // 4. Share link URL parsing & external shared sync metadata persistence (Share Option 3)
        assertEquals(
            "1AbCdEfGhIjKlMnOpQrStUvWxYz012345",
            com.savindu.slate.data.SlateExportManager.extractDriveFileId(
                "https://drive.google.com/file/d/1AbCdEfGhIjKlMnOpQrStUvWxYz012345/view?usp=sharing"
            )
        )
        assertEquals(
            "1AbCdEfGhIjKlMnOpQrStUvWxYz012345",
            com.savindu.slate.data.SlateExportManager.extractDriveFileId(
                "Edit \"Cardiology Lecture\" in Google Drive with Slate:\nhttps://drive.google.com/file/d/1AbCdEfGhIjKlMnOpQrStUvWxYz012345/view?usp=sharing"
            )
        )

        val syncStore = SyncMetadataStore(context)
        syncStore.updateState { s ->
            s.copy(
                records = s.records + (
                    "shared_collab_1" to SyncMetadataStore.SlateSyncRecord(
                        slateId = "shared_collab_1",
                        driveFileId = "1AbCdEfGhIjKlMnOpQrStUvWxYz012345",
                        isSharedExternal = true
                    )
                )
            )
        }
        val reloadedSync = SyncMetadataStore(context).readState()
        assertEquals(true, reloadedSync.records["shared_collab_1"]?.isSharedExternal)

        // Deleting an external shared slate locally must NOT queue owner's Drive file for trashing
        syncStore.recordLocalSlateDeletion("shared_collab_1", deletedAtMs = 55_000L)
        val afterDelete = SyncMetadataStore(context).readState()
        assertFalse("1AbCdEfGhIjKlMnOpQrStUvWxYz012345" in afterDelete.pendingTrashFileIds)
    }

    @Test
    fun `samsung spen hold to erase and moveable favourites bar placement persist and work`() = runTest {
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        val repo = SlateRepository(app)
        val vm = com.savindu.slate.viewmodel.SlateViewModel(app)
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()

        // 1. Samsung device detection helper
        assertTrue(com.savindu.slate.viewmodel.SlateViewModel.checkIsSamsungDevice("samsung", "samsung"))
        assertTrue(com.savindu.slate.viewmodel.SlateViewModel.checkIsSamsungDevice("Samsung", "Galaxy"))
        assertFalse(com.savindu.slate.viewmodel.SlateViewModel.checkIsSamsungDevice("Google", "google"))

        // 2. Stylus side button hold-to-erase gating using real Android MotionEvent.BUTTON_STYLUS_PRIMARY
        val stylusBtnPressed = androidx.compose.ui.input.pointer.PointerButtons(
            android.view.MotionEvent.BUTTON_STYLUS_PRIMARY
        )
        val noBtnPressed = androidx.compose.ui.input.pointer.PointerButtons(0)

        assertTrue(
            com.savindu.slate.ui.board.isStylusHoldEraseActive(
                pointerType = androidx.compose.ui.input.pointer.PointerType.Stylus,
                buttons = stylusBtnPressed,
                isSamsungDevice = true,
                sPenHoldToErase = true
            )
        )
        assertTrue(
            com.savindu.slate.ui.board.isStylusHoldEraseActive(
                pointerType = androidx.compose.ui.input.pointer.PointerType.Eraser,
                buttons = noBtnPressed,
                isSamsungDevice = true,
                sPenHoldToErase = true
            )
        )
        assertFalse(
            com.savindu.slate.ui.board.isStylusHoldEraseActive(
                pointerType = androidx.compose.ui.input.pointer.PointerType.Stylus,
                buttons = stylusBtnPressed,
                isSamsungDevice = false,
                sPenHoldToErase = true
            )
        )
        assertFalse(
            com.savindu.slate.ui.board.isStylusHoldEraseActive(
                pointerType = androidx.compose.ui.input.pointer.PointerType.Stylus,
                buttons = stylusBtnPressed,
                isSamsungDevice = true,
                sPenHoldToErase = false
            )
        )
        assertFalse(
            com.savindu.slate.ui.board.isStylusHoldEraseActive(
                pointerType = androidx.compose.ui.input.pointer.PointerType.Stylus,
                buttons = noBtnPressed,
                isSamsungDevice = true,
                sPenHoldToErase = true
            )
        )

        // 3. Toggle S-Pen hold to erase & verify state + disk persistence
        assertTrue(vm.homeState.value.sPenHoldToErase)
        vm.toggleSPenHoldToErase()
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
        assertFalse(vm.homeState.value.sPenHoldToErase)
        assertFalse(vm.boardState.value.sPenHoldToErase)
        for (i in 0 until 40) {
            org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
            if (!repo.loadPreferences().sPenHoldToErase) break
            Thread.sleep(20)
        }
        assertFalse(repo.loadPreferences().sPenHoldToErase)

        vm.toggleSPenHoldToErase()
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
        assertTrue(vm.homeState.value.sPenHoldToErase)
        for (i in 0 until 40) {
            org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
            if (repo.loadPreferences().sPenHoldToErase) break
            Thread.sleep(20)
        }
        assertTrue(repo.loadPreferences().sPenHoldToErase)

        // 4. Moveable favourites bar docking (left/right) and vertical bias persistence
        assertFalse(vm.boardState.value.favouritesOnLeft)
        assertEquals(0.5f, vm.boardState.value.favouritesVerticalBias, 0.01f)

        vm.updateFavouritesBarPlacement(onLeft = true, verticalBias = 0.24f)
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
        assertTrue(vm.boardState.value.favouritesOnLeft)
        assertEquals(0.24f, vm.boardState.value.favouritesVerticalBias, 0.01f)

        for (i in 0 until 40) {
            org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
            if (repo.loadPreferences().favouritesOnLeft) break
            Thread.sleep(20)
        }
        val reloadedPrefs = repo.loadPreferences()
        assertTrue(reloadedPrefs.favouritesOnLeft)
        assertEquals(0.24f, reloadedPrefs.favouritesVerticalBias, 0.01f)

        // 5. Commit S-Pen hold-to-erase stroke while PEN remains the active tool
        val created = repo.createNewSlate("S-Pen Test")
        vm.openBoard(created.id)
        for (i in 0 until 30) {
            org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
            if (vm.boardState.value.slateId == created.id) break
            Thread.sleep(20)
        }

        assertEquals(ToolType.PEN, vm.boardState.value.activeTool)
        vm.commitStroke(
            points = listOf(StrokePoint(50f, 80f, 0.8f), StrokePoint(160f, 80f, 0.8f)),
            forceEraser = false
        )
        vm.commitStroke(
            points = listOf(StrokePoint(100f, 50f, 0.8f), StrokePoint(100f, 120f, 0.8f)),
            forceEraser = true
        )
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()

        val strokes = vm.boardState.value.strokes
        assertEquals(2, strokes.size)
        assertEquals(ToolType.PEN, strokes[0].tool)
        assertEquals(ToolType.ERASER, strokes[1].tool)
        // Active tool remains PEN after lifting S-Pen
        assertEquals(ToolType.PEN, vm.boardState.value.activeTool)
        vm.stopBoardSessionAndSave()
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
    }

    @Test
    fun `renaming untitled slate clears default title automatically and restores fallback when blank`() = runTest {
        // 1. Helper function clears default untitled titles while keeping custom titles intact
        assertEquals("", com.savindu.slate.model.initialRenameDraftForTitle("Untitled Slate"))
        assertEquals("", com.savindu.slate.model.initialRenameDraftForTitle("  untitled slate  "))
        assertEquals("", com.savindu.slate.model.initialRenameDraftForTitle("Untitled Slide"))
        assertEquals("", com.savindu.slate.model.initialRenameDraftForTitle("   "))
        assertEquals("Cardiology Lecture", com.savindu.slate.model.initialRenameDraftForTitle("Cardiology Lecture"))

        // 2. Board title rename workflow via SlateViewModel
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        val repo = SlateRepository(app)
        val vm = com.savindu.slate.viewmodel.SlateViewModel(app)
        val created = repo.createNewSlate() // defaults to "Untitled Slate"
        assertEquals("Untitled Slate", created.title)

        vm.openBoard(created.id)
        for (i in 0 until 80) {
            org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
            if (vm.boardState.value.slateId == created.id) break
            Thread.sleep(20)
        }
        assertEquals(created.id, vm.boardState.value.slateId)
        assertEquals("Untitled Slate", vm.boardState.value.title)

        // Starting title edit automatically clears "Untitled Slate"
        vm.beginTitleEdit()
        assertEquals("", vm.boardState.value.title)

        // Committing while still empty safely restores "Untitled Slate"
        vm.commitTitleEdit()
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
        assertEquals("Untitled Slate", vm.boardState.value.title)

        // Starting title edit again clears it, and typing a real name persists the custom name
        vm.beginTitleEdit()
        assertEquals("", vm.boardState.value.title)
        vm.updateBoardTitle("Organic Chemistry")
        vm.commitTitleEdit()
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
        assertEquals("Organic Chemistry", vm.boardState.value.title)

        // Editing an already-named slate preserves its existing custom title
        vm.beginTitleEdit()
        assertEquals("Organic Chemistry", vm.boardState.value.title)
        vm.stopBoardSessionAndSave()
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
    }

    @Test
    @org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
    fun `five pen types persist in v6 format preferences favourites and render distinct strokes and icons`() = runTest {
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        val repo = SlateRepository(app)
        val vm = com.savindu.slate.viewmodel.SlateViewModel(app)
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()

        // 1. Verify each of the 5 pen types maps to its own distinct icon
        val allPenTypes = com.savindu.slate.model.PenType.entries
        assertEquals(5, allPenTypes.size)
        val distinctIcons = allPenTypes.map { com.savindu.slate.ui.components.penTypeToIcon(it) }.toSet()
        assertEquals(5, distinctIcons.size)

        // 2. Open a board and commit strokes with all 5 pen types + speed data
        val slate = repo.createNewSlate("Pen Showcase")
        vm.openBoard(slate.id)
        for (i in 0 until 80) {
            org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
            if (vm.boardState.value.slateId == slate.id) break
            Thread.sleep(20)
        }
        assertEquals(slate.id, vm.boardState.value.slateId)

        allPenTypes.forEachIndexed { idx, pType ->
            vm.updatePenSettings(penType = pType, size = 8f + idx, color = 0xFF181C24L)
            assertEquals(pType, vm.boardState.value.penType)
            val baseY = 60f + idx * 45f
            vm.commitStroke(
                points = listOf(
                    StrokePoint(30f, baseY, pressure = 0.25f, speed = 0.3f),
                    StrokePoint(110f, baseY + 12f, pressure = 0.85f, speed = 1.4f),
                    StrokePoint(200f, baseY, pressure = 0.40f, speed = 2.1f)
                )
            )
        }
        assertEquals(5, vm.boardState.value.strokes.size)

        vm.stopBoardSessionAndSave()
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
        for (i in 0 until 100) {
            org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
            val diskDoc = repo.loadSlate(slate.id)
            if (diskDoc != null && diskDoc.strokes.size == 5) break
            Thread.sleep(25)
        }

        val reloaded = repo.loadSlate(slate.id)
        assertNotNull(reloaded)
        assertEquals(5, reloaded!!.strokes.size)
        allPenTypes.forEachIndexed { idx, expectedType ->
            assertEquals(expectedType, reloaded.strokes[idx].penType)
        }
        assertEquals(1.4f, reloaded.strokes[1].points[1].speed, 0.01f)

        // 3. Preferences & Favourites persist activePenType and per-slot penType
        val favPresets = listOf(
            com.savindu.slate.model.ToolPreset(ToolType.PEN, 0xFF181C24L, 5f, 1f, com.savindu.slate.model.PenType.PEN),
            com.savindu.slate.model.ToolPreset(ToolType.PEN, 0xFF2563EBL, 6f, 1f, com.savindu.slate.model.PenType.FOUNTAIN_PEN),
            com.savindu.slate.model.ToolPreset(ToolType.PEN, 0xFF8B5CF6L, 12f, 0.95f, com.savindu.slate.model.PenType.BRUSH),
            com.savindu.slate.model.ToolPreset(ToolType.PEN, 0xFF334155L, 7f, 0.9f, com.savindu.slate.model.PenType.PENCIL),
            com.savindu.slate.model.ToolPreset(ToolType.PEN, 0xFFE11D48L, 16f, 1f, com.savindu.slate.model.PenType.MARKER)
        )
        repo.savePreferences(
            SlateRepository.AppPreferences(
                darkModeOverride = false,
                favourites = favPresets,
                activeFavouriteIndex = 2,
                handDrawEnabled = false,
                activePenType = com.savindu.slate.model.PenType.BRUSH
            )
        )
        val loadedPrefs = repo.loadPreferences()
        assertEquals(com.savindu.slate.model.PenType.BRUSH, loadedPrefs.activePenType)
        allPenTypes.forEachIndexed { idx, expectedType ->
            assertEquals(expectedType, loadedPrefs.favourites[idx].penType)
        }

        // 4. Verify Android Canvas rendering works for all 5 pen types and Pencil responds to pressure darkness
        val scratchPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
        val bmpLightPencil = Bitmap.createBitmap(160, 80, Bitmap.Config.ARGB_8888)
        val bmpHardPencil = Bitmap.createBitmap(160, 80, Bitmap.Config.ARGB_8888)
        val lightPencilStroke = StrokeItem(
            id = "p_light",
            tool = ToolType.PEN,
            penType = com.savindu.slate.model.PenType.PENCIL,
            colorArgb = 0xFF181C24L,
            size = 12f,
            opacity = 1f,
            points = listOf(StrokePoint(20f, 40f, 0.15f), StrokePoint(80f, 40f, 0.15f), StrokePoint(140f, 40f, 0.15f))
        )
        val hardPencilStroke = lightPencilStroke.copy(
            id = "p_hard",
            points = listOf(StrokePoint(20f, 40f, 0.98f), StrokePoint(80f, 40f, 0.98f), StrokePoint(140f, 40f, 0.98f))
        )
        StrokeRenderer.drawAndroidStroke(
            canvas = android.graphics.Canvas(bmpLightPencil),
            stroke = lightPencilStroke,
            isDarkCanvas = false,
            paint = scratchPaint
        )
        StrokeRenderer.drawAndroidStroke(
            canvas = android.graphics.Canvas(bmpHardPencil),
            stroke = hardPencilStroke,
            isDarkCanvas = false,
            paint = scratchPaint
        )

        var lightAlphaSum = 0L
        var hardAlphaSum = 0L
        for (y in 0 until 80) {
            for (x in 0 until 160) {
                lightAlphaSum += Color.alpha(bmpLightPencil.getPixel(x, y))
                hardAlphaSum += Color.alpha(bmpHardPencil.getPixel(x, y))
            }
        }
        assertTrue("Pencil should render visible grain on light press", lightAlphaSum > 0L)
        assertTrue("Harder pencil press should look darker than lighter press", hardAlphaSum > lightAlphaSum)

        // Ensure all 5 strokes from the saved document render non-empty ink to bitmap
        for (s in reloaded.strokes) {
            val testBmp = Bitmap.createBitmap(260, 320, Bitmap.Config.ARGB_8888)
            StrokeRenderer.drawAndroidStroke(
                canvas = android.graphics.Canvas(testBmp),
                stroke = s,
                isDarkCanvas = false,
                paint = scratchPaint
            )
            var inkPixels = 0
            for (y in 0 until testBmp.height step 2) {
                for (x in 0 until testBmp.width step 2) {
                    if (Color.alpha(testBmp.getPixel(x, y)) > 0) inkPixels++
                }
            }
            assertTrue("Expected visible ink for penType=${s.penType}", inkPixels > 0)
        }
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
    }

    @Test
    fun `auto straighten lines snaps near-horizontal, vertical and diagonal strokes`() {
        // 1. Near horizontal stroke (y varies slightly between 100 and 106 across 400px length)
        val rawHorizontal = (0..10).map { i ->
            StrokePoint(x = i * 40f, y = 100f + (i % 3) * 2f, pressure = 0.5f)
        }
        val straightenedH = com.savindu.slate.model.straightenStrokePoints(rawHorizontal)
        // All y values should be snapped to exact same average y
        val expectedY = straightenedH.first().y
        for (p in straightenedH) {
            assertEquals(expectedY, p.y, 0.001f)
        }

        // 2. Near vertical stroke (x varies slightly between 200 and 205 across 300px height)
        val rawVertical = (0..10).map { i ->
            StrokePoint(x = 200f + (i % 2) * 3f, y = i * 30f, pressure = 0.5f)
        }
        val straightenedV = com.savindu.slate.model.straightenStrokePoints(rawVertical)
        val expectedX = straightenedV.first().x
        for (p in straightenedV) {
            assertEquals(expectedX, p.x, 0.001f)
        }

        // 3. Near 45-degree diagonal stroke
        val rawDiag = (0..10).map { i ->
            StrokePoint(
                x = 100f + i * 30f,
                y = 100f + i * 30f + if (i in 1..9) ((i % 2) - 0.5f) * 2f else 0f,
                pressure = 0.5f
            )
        }
        val straightenedDiag = com.savindu.slate.model.straightenStrokePoints(rawDiag)
        for (p in straightenedDiag) {
            assertEquals(p.x, p.y, 0.05f)
        }
    }

    @Test
    fun `per slate backup toggle persists across reloads and quick summary respects disabled set`() = runTest {
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        val repo = SlateRepository(app)

        val docA = repo.createNewSlate("Doc With Backup")
        val docB = repo.createNewSlate("Doc Without Backup")

        assertTrue("Default slate should have backupEnabled=true", docA.backupEnabled)
        assertTrue("Default slate should have backupEnabled=true", repo.isSlateBackupEnabled(docA.id))

        repo.setSlateBackupEnabled(docB.id, false)
        assertFalse("Disabled backup should return false", repo.isSlateBackupEnabled(docB.id))

        val reloadedB = repo.loadSlate(docB.id)
        assertNotNull(reloadedB)
        assertFalse("Reloaded slate should have backupEnabled=false", reloadedB!!.backupEnabled)

        val summaries = repo.listSlates()
        val summaryA = summaries.first { it.id == docA.id }
        val summaryB = summaries.first { it.id == docB.id }
        assertTrue(summaryA.backupEnabled)
        assertFalse(summaryB.backupEnabled)
    }

    @Test
    fun `a4 pdf export partitions canvas into discrete pages`() = runTest {
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        val repo = SlateRepository(app)

        val doc = repo.createNewSlate("Multi-Page Report")
        val strokePage1 = StrokeItem(
            id = "s1",
            tool = ToolType.PEN,
            colorArgb = 0xFF181C24L,
            size = 4f,
            opacity = 1f,
            points = listOf(StrokePoint(100f, 100f), StrokePoint(200f, 200f))
        )
        val strokePage2 = StrokeItem(
            id = "s2",
            tool = ToolType.PEN,
            colorArgb = 0xFF181C24L,
            size = 4f,
            opacity = 1f,
            points = listOf(StrokePoint(100f, 1400f), StrokePoint(200f, 1500f))
        )
        repo.saveSlate(doc.copy(strokes = listOf(strokePage1, strokePage2)), isDarkCanvas = false)

        // Export PDF for drawing board -> strictly 1 page even when strokes span tall vertical space
        val pdfFile = java.io.File(app.cacheDir, "test_export.pdf")
        val pageCount = com.savindu.slate.data.SlateExportManager.renderDocumentToA4PdfFile(
            context = app,
            document = repo.loadSlate(doc.id)!!,
            imageLookup = { null },
            isDarkCanvas = false,
            solidBackgroundArgb = android.graphics.Color.WHITE,
            outFile = pdfFile
        )
        assertEquals("Drawing board PDF export should be 1 page", 1, pageCount)
        assertTrue("Exported PDF file should be non-empty", pdfFile.exists() && pdfFile.length() > 0L)
        val pdfAscii = String(pdfFile.readBytes(), Charsets.ISO_8859_1)
        assertTrue("Drawing board PDF should contain /Count 1", pdfAscii.contains("/Count 1"))
        pdfFile.delete()
    }

    @Test
    fun `single page pdf layout adds 24px margin caps at 14400pt and downscales images`() = runTest {
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()

        // 1. Standard board bounding box + 24px margin -> PDF points
        val normalDoc = SlateDocument(
            id = "normal_board",
            title = "Normal Board",
            updatedAt = 1L,
            strokes = listOf(
                StrokeItem(
                    id = "s1",
                    tool = ToolType.PEN,
                    penType = com.savindu.slate.model.PenType.FOUNTAIN_PEN,
                    colorArgb = 0xFF181C24L,
                    size = 4f,
                    opacity = 1f,
                    points = listOf(
                        StrokePoint(100f, 120f, pressure = 0.4f),
                        StrokePoint(500f, 620f, pressure = 1.0f)
                    )
                )
            ),
            texts = listOf(
                com.savindu.slate.model.TextBoxItem(
                    id = "t1",
                    text = "Line one\nLine two with StaticLayout",
                    x = 120f,
                    y = 140f,
                    fontSize = 18f
                )
            )
        )
        val normalLayout = com.savindu.slate.data.SlateExportManager.computeSinglePagePdfLayout(
            document = normalDoc,
            marginPx = 24f,
            baseDpi = 160f,
            maxSidePt = 14_400f
        )
        val raw = normalDoc.contentBounds()!!
        assertEquals(raw.left - 24f, normalLayout.worldBounds.left, 0.01f)
        assertEquals(raw.top - 24f, normalLayout.worldBounds.top, 0.01f)
        assertEquals(raw.right + 24f, normalLayout.worldBounds.right, 0.01f)
        assertEquals(raw.bottom + 24f, normalLayout.worldBounds.bottom, 0.01f)
        assertFalse(normalLayout.wasScaledDown)
        assertEquals(normalLayout.rawWidthPt, normalLayout.pageWidthPt.toFloat(), 1f)

        // 2. Oversized board exceeding 14,400 pt scales uniformly down preserving aspect ratio
        val hugeDoc = SlateDocument(
            id = "huge_board",
            title = "Huge Board",
            updatedAt = 1L,
            strokes = listOf(
                StrokeItem(
                    id = "s_huge",
                    tool = ToolType.PEN,
                    colorArgb = 0xFF181C24L,
                    size = 4f,
                    opacity = 1f,
                    points = listOf(StrokePoint(0f, 0f), StrokePoint(40_000f, 20_000f))
                )
            )
        )
        val hugeLayout = com.savindu.slate.data.SlateExportManager.computeSinglePagePdfLayout(
            document = hugeDoc,
            marginPx = 24f,
            baseDpi = 160f,
            maxSidePt = 14_400f
        )
        assertTrue("Oversized board should scale down", hugeLayout.wasScaledDown)
        assertTrue("Max PDF side must be <= 14,400 pt", maxOf(hugeLayout.pageWidthPt, hugeLayout.pageHeightPt) <= 14_400)
        assertEquals(14_400, hugeLayout.pageWidthPt)
        val expectedRatio = hugeLayout.worldBounds.height / hugeLayout.worldBounds.width
        val actualRatio = hugeLayout.pageHeightPt.toFloat() / hugeLayout.pageWidthPt.toFloat()
        assertEquals("Uniform scaling must preserve aspect ratio", expectedRatio, actualRatio, 0.01f)

        // 3. Image decode downscaling at 120 DPI vs 180 DPI vs Original (never upscales)
        val largeImgFile = java.io.File(app.cacheDir, "pdf_quality_test.png")
        val srcBmp = android.graphics.Bitmap.createBitmap(1000, 600, android.graphics.Bitmap.Config.ARGB_8888)
        srcBmp.eraseColor(android.graphics.Color.BLUE)
        java.io.FileOutputStream(largeImgFile).use { fos ->
            srcBmp.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, fos)
        }
        srcBmp.recycle()

        val bmp120 = com.savindu.slate.data.SlateExportManager.decodeAndScaleImageForPdf(
            file = largeImgFile,
            targetWidthPx = 200,
            targetHeightPx = 120,
            quality = com.savindu.slate.data.SlateExportManager.PdfImageQuality.STANDARD_120
        )
        val bmp180 = com.savindu.slate.data.SlateExportManager.decodeAndScaleImageForPdf(
            file = largeImgFile,
            targetWidthPx = 300,
            targetHeightPx = 180,
            quality = com.savindu.slate.data.SlateExportManager.PdfImageQuality.HIGH_180
        )
        val bmpOrig = com.savindu.slate.data.SlateExportManager.decodeAndScaleImageForPdf(
            file = largeImgFile,
            targetWidthPx = 200,
            targetHeightPx = 120,
            quality = com.savindu.slate.data.SlateExportManager.PdfImageQuality.ORIGINAL
        )
        assertNotNull(bmp120)
        assertNotNull(bmp180)
        assertNotNull(bmpOrig)
        assertEquals(200, bmp120!!.width)
        assertEquals(120, bmp120.height)
        assertEquals(300, bmp180!!.width)
        assertEquals(180, bmp180.height)
        assertEquals(1000, bmpOrig!!.width)
        assertEquals(600, bmpOrig.height)
        bmp120.recycle()
        bmp180.recycle()
        bmpOrig.recycle()
        largeImgFile.delete()
    }

    @Test
    fun `notes mode persists in v8 merges crdt toggles view and edit modes checks items and exports a4 pdf`() = runTest {
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        val repo = SlateRepository(app)

        // 1. Default untitled note helper check
        assertTrue(com.savindu.slate.model.isDefaultUntitledSlateTitle("Untitled Note"))
        assertEquals("", com.savindu.slate.model.initialRenameDraftForTitle("Untitled Note"))

        // 2. Create and persist a titleless Text Note (V8 binary + note_docs.bin quick summary)
        val noteDoc = repo.createNewSlate(
            defaultTitle = "",
            mode = com.savindu.slate.model.SlateMode.NOTE
        )
        assertEquals(com.savindu.slate.model.SlateMode.NOTE, noteDoc.mode)
        assertEquals("", noteDoc.title)
        assertTrue(repo.isNoteSlateSync(noteDoc.id))

        val populated = noteDoc.copy(
            updatedAt = 20_000L,
            noteText = "# Market\n- [ ] Apples\n- [x] Coffee",
            noteUpdatedAt = 20_000L
        )
        repo.saveSlate(populated, isDarkCanvas = false)

        val loaded = repo.loadSlate(noteDoc.id)
        assertNotNull(loaded)
        assertEquals(com.savindu.slate.model.SlateMode.NOTE, loaded!!.mode)
        assertEquals("", loaded.title)
        assertEquals("# Market\n- [ ] Apples\n- [x] Coffee", loaded.noteText)

        val noteSummary = repo.listSlates().first { it.id == noteDoc.id }
        assertEquals(com.savindu.slate.model.SlateMode.NOTE, noteSummary.mode)
        assertTrue(noteSummary.notePreview.contains("Apples"))

        // 3. CRDT LWW merge keeps newer noteText while preserving mode
        val remoteTs = loaded.noteUpdatedAt + 5_000L
        val remoteNewer = loaded.copy(
            version = loaded.version + 1,
            updatedAt = remoteTs,
            noteText = "# Market\n- [x] Apples\n- [x] Coffee\n- Tea",
            noteUpdatedAt = remoteTs
        )
        val merged = com.savindu.slate.sync.SlateCrdtMerger.mergeDocuments(loaded, remoteNewer)
        assertEquals(com.savindu.slate.model.SlateMode.NOTE, merged.mode)
        assertTrue(merged.noteText.contains("- Tea"))
        assertEquals(remoteTs, merged.noteUpdatedAt)

        // 4. ViewModel Note workflow: non-empty opens in View mode; empty opens in Edit mode
        val vm = com.savindu.slate.viewmodel.SlateViewModel(app)
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()

        val blankNote = repo.createNewSlate("", mode = com.savindu.slate.model.SlateMode.NOTE)
        vm.openNote(blankNote.id)
        for (i in 0 until 60) {
            org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
            if (vm.noteState.value.slateId == blankNote.id) break
            Thread.sleep(20)
        }
        assertTrue("Blank note should open directly in Edit mode", vm.noteState.value.isEditMode)
        vm.updateNoteContent("Quick titleless note")
        assertEquals("Quick titleless note", vm.noteState.value.content)
        vm.stopNoteSessionAndSave()
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()

        // Reopen populated note -> opens in View mode
        vm.openNote(noteDoc.id)
        for (i in 0 until 60) {
            org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
            if (vm.noteState.value.slateId == noteDoc.id) break
            Thread.sleep(20)
        }
        assertFalse("Populated note should open in View mode", vm.noteState.value.isEditMode)

        // Toggle Edit mode on & test content + Undo/Redo
        vm.toggleNoteEditMode(true)
        assertTrue(vm.noteState.value.isEditMode)
        vm.updateNoteContent("# Market\n- [ ] Apples\n- [x] Coffee\n- Bread")
        assertTrue(vm.noteState.value.canUndo)
        assertTrue(vm.noteState.value.content.contains("Bread"))

        vm.undoNote()
        assertFalse(vm.noteState.value.content.contains("Bread"))
        assertTrue(vm.noteState.value.canRedo)

        vm.redoNote()
        assertTrue(vm.noteState.value.content.contains("Bread"))

        // Switch back to View mode and toggle checklist line interactively
        vm.toggleNoteEditMode(false)
        assertFalse(vm.noteState.value.isEditMode)
        vm.toggleChecklistLine(1) // "- [ ] Apples" -> "- [x] Apples"
        assertTrue(vm.noteState.value.content.lines()[1].startsWith("- [x] "))

        // 5. Multi-page A4 PDF export for long text note
        val longBody = (1..120).joinToString("\n") { idx ->
            "Line $idx: Reviewing small screen note readability and pagination for A4 PDF export."
        }
        val longDoc = loaded.copy(noteText = longBody)
        val notePdfFile = java.io.File(app.cacheDir, "test_note_export.pdf")
        val notePages = com.savindu.slate.data.SlateExportManager.renderDocumentToA4PdfFile(
            context = app,
            document = longDoc,
            imageLookup = { null },
            isDarkCanvas = false,
            solidBackgroundArgb = android.graphics.Color.WHITE,
            outFile = notePdfFile
        )
        assertTrue("Long text note should export multiple A4 pages", notePages >= 2)
        assertTrue("Exported note PDF file should exist and be non-empty", notePdfFile.exists() && notePdfFile.length() > 0L)
        vm.cancelPendingSavesForTest()
    }

    @Test
    fun `note card color persists in v10 format quick summary index and crdt merge`() = runTest {
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        val repo = SlateRepository(app)

        val note = repo.createNewSlate(
            defaultTitle = "Color Test",
            mode = com.savindu.slate.model.SlateMode.NOTE
        )
        repo.saveSlate(
            note.copy(noteText = "Pastel card note body", noteUpdatedAt = System.currentTimeMillis()),
            isDarkCanvas = false
        )

        val lime = 0xFFDCE775L
        val updated = repo.setNoteCardColor(note.id, lime)
        assertNotNull(updated)
        assertEquals(lime, updated!!.noteColorArgb)

        val reloaded = repo.loadSlate(note.id)
        assertEquals(lime, reloaded!!.noteColorArgb)

        // Fresh repository instance reloads note_docs.bin V3 with color intact
        val freshRepo = SlateRepository(app)
        val summary = freshRepo.listSlates().first { it.id == note.id }
        assertEquals(lime, summary.noteColorArgb)

        // Drawing Slate (CANVAS) card color also persists across fresh repository restarts
        val canvasDoc = repo.createNewSlate("Colored Drawing Slate", mode = com.savindu.slate.model.SlateMode.CANVAS)
        val peach = 0xFFFFAB91L
        val coloredCanvas = repo.setNoteCardColor(canvasDoc.id, peach)
        assertEquals(peach, coloredCanvas!!.noteColorArgb)
        val freshRepo2 = SlateRepository(app)
        val canvasSummary = freshRepo2.listSlates().first { it.id == canvasDoc.id }
        assertEquals(peach, canvasSummary.noteColorArgb)

        // CRDT LWW picks newer noteColorUpdatedAt
        val sky = 0xFF81D4FAL
        val remote = reloaded.copy(
            version = reloaded.version + 1L,
            noteColorArgb = sky,
            noteColorUpdatedAt = reloaded.noteColorUpdatedAt + 5_000L
        )
        val merged = com.savindu.slate.sync.SlateCrdtMerger.mergeDocuments(reloaded, remote)
        assertEquals(sky, merged.noteColorArgb)
    }

    @Test
    fun `arrangeSlatesForGrid eliminates empty spaces next to slates`() {
        fun item(id: String, mode: com.savindu.slate.model.SlateMode) = com.savindu.slate.model.SlateSummary(
            id = id,
            title = id,
            updatedAt = 0L,
            strokeCount = 0,
            mode = mode
        )
        // [S1, N1, N2, S2, S3, N3] on 2-column grid -> S1 pairs with S2; N1, N2, N3 full width; leftover S3 at end
        val twoCol = com.savindu.slate.model.arrangeSlatesForGrid(
            listOf(
                item("S1", com.savindu.slate.model.SlateMode.CANVAS),
                item("N1", com.savindu.slate.model.SlateMode.NOTE),
                item("N2", com.savindu.slate.model.SlateMode.NOTE),
                item("S2", com.savindu.slate.model.SlateMode.CANVAS),
                item("S3", com.savindu.slate.model.SlateMode.CANVAS),
                item("N3", com.savindu.slate.model.SlateMode.NOTE)
            ),
            columns = 2
        )
        assertEquals(listOf("S1", "S2", "N1", "N2", "N3", "S3"), twoCol.map { it.id })

        // Tablet 3-column grid: [N1, S1, N2, S2, S3] -> [N1, S1, S2, S3, N2]
        val threeCol = com.savindu.slate.model.arrangeSlatesForGrid(
            listOf(
                item("N1", com.savindu.slate.model.SlateMode.NOTE),
                item("S1", com.savindu.slate.model.SlateMode.CANVAS),
                item("N2", com.savindu.slate.model.SlateMode.NOTE),
                item("S2", com.savindu.slate.model.SlateMode.CANVAS),
                item("S3", com.savindu.slate.model.SlateMode.CANVAS)
            ),
            columns = 3
        )
        assertEquals(listOf("N1", "S1", "S2", "S3", "N2"), threeCol.map { it.id })
    }

    @Test
    fun `canvas preview captures top 100 percent viewport without zooming out to distant lower strokes`() = runTest {
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        val repo = SlateRepository(app)

        val doc = repo.createNewSlate("Top View Preview Slate")
        // Stroke inside the opening top-100% viewport (around y=120)
        val topStroke = StrokeItem(
            id = "top_s",
            tool = ToolType.PEN,
            colorArgb = 0xFF000000L,
            size = 28f,
            opacity = 1f,
            points = listOf(StrokePoint(80f, 120f), StrokePoint(360f, 120f))
        )
        // Distant lower stroke far below the opening 100% viewport (around y=4200)
        val distantLowerStroke = StrokeItem(
            id = "bottom_s",
            tool = ToolType.PEN,
            colorArgb = 0xFFE11D48L,
            size = 32f,
            opacity = 1f,
            points = listOf(StrokePoint(80f, 4200f), StrokePoint(480f, 4200f))
        )
        repo.saveSlate(doc.copy(strokes = listOf(topStroke, distantLowerStroke)), isDarkCanvas = false)

        val thumb = repo.getThumbnailBitmapSync(doc.id)
        assertNotNull("Canvas thumbnail should be generated", thumb)
        val bmp = thumb!!

        // Verify dark ink from topStroke exists in top third AND red ink from distantLowerStroke is NOT pulled into frame
        var blackTopPixels = 0
        var redBottomPixels = 0
        for (y in 0 until bmp.height) {
            for (x in 0 until bmp.width) {
                val px = bmp.getPixel(x, y)
                val r = Color.red(px)
                val g = Color.green(px)
                val b = Color.blue(px)
                if (r < 60 && g < 60 && b < 60 && y < bmp.height / 2) {
                    blackTopPixels++
                }
                if (r > 180 && g < 90 && b < 130) {
                    redBottomPixels++
                }
            }
        }
        assertTrue("Top viewport stroke should be clearly rendered near top of preview", blackTopPixels > 20)
        assertEquals("Distant lower stroke outside 100% top view should not appear in preview", 0, redBottomPixels)
    }

    @Test
    fun `text notes save strictly as txt files and never create slate files`() = runTest {
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        val repo = SlateRepository(app)

        val note = repo.createNewSlate(defaultTitle = "", mode = com.savindu.slate.model.SlateMode.NOTE)
        val txtFile = repo.getNoteTxtFile(note.id)
        val binaryFile = repo.getSlateBinaryFile(note.id)

        assertTrue("New text note should create a .txt file", txtFile.exists() && txtFile.name == "note_${note.id}.txt")
        assertFalse("New text note must NOT create a .slate file", binaryFile.exists())

        val body = "Shopping list\n- Coffee\n- Matcha"
        val saved = repo.saveSlate(
            note.copy(noteText = body, noteUpdatedAt = System.currentTimeMillis()),
            isDarkCanvas = false
        )
        assertEquals(body, txtFile.readText(Charsets.UTF_8))
        assertFalse("Saving text note must NOT create a .slate file", binaryFile.exists())

        // Changing color and backup flag keeps note stored only as .txt
        repo.setNoteCardColor(saved.id, 0xFFDCE775L)
        repo.setSlateBackupEnabled(saved.id, false)
        assertFalse("Updating note color/backup must NOT create a .slate file", binaryFile.exists())

        val freshRepo = SlateRepository(app)
        val reloaded = freshRepo.loadSlate(saved.id)
        assertNotNull(reloaded)
        assertEquals(body, reloaded!!.noteText)
        assertEquals(0xFFDCE775L, reloaded.noteColorArgb)
        assertFalse(reloaded.backupEnabled)

        freshRepo.deleteSlate(saved.id)
        assertFalse("Deleting text note should delete its .txt file", txtFile.exists())
        assertFalse(binaryFile.exists())
    }

    @Test
    fun `horizontal toolbar visibility and collapse state persist in preferences`() = runTest {
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        val repo = SlateRepository(app)

        repo.savePreferences(
            SlateRepository.AppPreferences(
                darkModeOverride = false,
                favourites = com.savindu.slate.model.DefaultFavourites,
                activeFavouriteIndex = 0,
                handDrawEnabled = false,
                autoStraightenLines = true,
                showHorizontalToolbar = false,
                horizontalToolbarCollapsed = true
            )
        )
        val loadedOff = repo.loadPreferences()
        assertTrue(loadedOff.autoStraightenLines)
        assertFalse(loadedOff.showHorizontalToolbar)
        assertTrue(loadedOff.horizontalToolbarCollapsed)

        repo.savePreferences(
            loadedOff.copy(
                showHorizontalToolbar = true,
                horizontalToolbarCollapsed = false
            )
        )
        val loadedOn = repo.loadPreferences()
        assertTrue(loadedOn.autoStraightenLines)
        assertTrue(loadedOn.showHorizontalToolbar)
        assertFalse(loadedOn.horizontalToolbarCollapsed)
    }
}



