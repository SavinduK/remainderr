package com.example

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Color
import android.os.SystemClock
import android.view.InputDevice
import android.view.MotionEvent
import android.view.View
import androidx.compose.runtime.getValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.height
import androidx.compose.ui.unit.width
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.test.core.app.ApplicationProvider
import com.savindu.slate.data.SlateRepository
import com.savindu.slate.model.PlacedImageItem
import com.savindu.slate.ui.board.BoardScreen
import com.savindu.slate.ui.theme.DarkSlatePalette
import com.savindu.slate.ui.theme.LightSlatePalette
import com.savindu.slate.ui.theme.SlateTheme
import com.savindu.slate.viewmodel.SlateViewModel
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w800dp-h1280dp")
class BoardImageInteractionTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private var activeVm: SlateViewModel? = null

    @After
    fun tearDown() {
        activeVm?.cancelPendingSavesForTest()
        activeVm = null
    }

    private data class TestBoardFixture(
        val vm: SlateViewModel,
        val slateId: String,
        val placed: PlacedImageItem
    )

    private fun prepareBoardWithImage(fingerDraws: Boolean = false): TestBoardFixture {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val repo = SlateRepository(app)
        val bmp = Bitmap.createBitmap(160, 120, Bitmap.Config.ARGB_8888).apply {
            eraseColor(Color.LTGRAY)
        }
        val placed = PlacedImageItem(
            id = "img_1",
            fileName = runBlocking {
                val (fileName, _) = repo.importBitmapDirectly(bmp)!!
                fileName
            },
            x = 140f,
            y = 180f,
            width = 260f,
            height = 200f
        )
        val created = runBlocking {
            val doc = repo.createNewSlate("Image Canvas")
            repo.saveSlate(doc.copy(images = listOf(placed)), isDarkCanvas = false)
        }

        val vm = SlateViewModel(app)
        activeVm = vm
        Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
        if (fingerDraws) {
            vm.setFingerDraws(true)
        }

        return TestBoardFixture(vm = vm, slateId = created.id, placed = placed)
    }

    private fun waitForBoardLoaded(vm: SlateViewModel) {
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
            vm.boardState.value.images.isNotEmpty()
        }
        composeTestRule.waitForIdle()
    }

    @Test
    fun `selected image shows reduced resize handles and finger drag moves image while blocking scroll`() {
        val fixture = prepareBoardWithImage(fingerDraws = false)
        val vm = fixture.vm
        val placed = fixture.placed

        composeTestRule.setContent {
            val state by vm.boardState.collectAsStateWithLifecycle()
            SlateTheme(darkTheme = false) {
                BoardScreen(
                    slateId = fixture.slateId,
                    uiState = state,
                    viewModel = vm,
                    onNavigateBack = {},
                    onNavigateToNewSlate = {}
                )
            }
        }

        waitForBoardLoaded(vm)

        // Tap inside the placed image to select it (since hand-draw is off)
        composeTestRule.onNodeWithTag("slate_board_canvas").performTouchInput {
            down(Offset(250f, 270f))
            advanceEventTime(30)
            up()
        }
        composeTestRule.waitForIdle()
        assertEquals(placed.id, vm.boardState.value.selectedImageId)

        // Verify corner resize handles are reduced by 80% (7.dp -> 1.4.dp, <= 2.5.dp)
        listOf(0, 2, 3).forEach { idx ->
            val bounds = composeTestRule
                .onNodeWithTag("image_resize_handle_${placed.id}_$idx", useUnmergedTree = true)
                .getUnclippedBoundsInRoot()
            assertTrue("Handle $idx width should be <= 2.5.dp, was ${bounds.width}", bounds.width.value <= 2.5f)
            assertTrue("Handle $idx height should be <= 2.5.dp, was ${bounds.height}", bounds.height.value <= 2.5f)
        }

        // Verify close button visual is reduced by 80% (26.dp -> 5.2.dp, <= 6.5.dp)
        val deleteVisualBounds = composeTestRule
            .onNodeWithTag("image_delete_button_${placed.id}", useUnmergedTree = true)
            .getUnclippedBoundsInRoot()
        assertTrue("Delete icon width should be <= 6.5.dp, was ${deleteVisualBounds.width}", deleteVisualBounds.width.value <= 6.5f)
        assertTrue("Delete icon height should be <= 6.5.dp, was ${deleteVisualBounds.height}", deleteVisualBounds.height.value <= 6.5f)

        // Verify menu glass palettes prevent background images from bleeding through text
        assertTrue("Light menu frosted surface alpha must be >= 0.85f", LightSlatePalette.menuGlassSurface.alpha >= 0.85f)
        assertTrue("Dark menu frosted surface alpha must be >= 0.85f", DarkSlatePalette.menuGlassSurface.alpha >= 0.85f)

        // Verify bottom-right screen coordinates pill starts at "0, 0"
        composeTestRule.onNodeWithTag("screen_coordinates_pill").assertIsDisplayed()
        composeTestRule.onNodeWithTag("screen_coordinates_indicator")
            .assertTextEquals("0, 0")

        // Drag on the selected image with finger -> moves image and blocks canvas scroll
        val beforeImg = vm.boardState.value.images.first()
        composeTestRule.onNodeWithTag("slate_board_canvas").performTouchInput {
            down(Offset(250f, 270f))
            moveBy(Offset(90f, 70f))
            moveBy(Offset(60f, 40f))
            up()
        }
        composeTestRule.waitForIdle()

        val afterImg = vm.boardState.value.images.first()
        assertTrue("Selected image X should increase after finger drag", afterImg.x > beforeImg.x + 80f)
        assertTrue("Selected image Y should increase after finger drag", afterImg.y > beforeImg.y + 60f)
        assertEquals(Offset.Zero, vm.boardState.value.panOffset)
        assertEquals(1f, vm.boardState.value.zoomScale, 0.001f)

        // Drag outside the selected image -> scroll remains blocked
        composeTestRule.onNodeWithTag("slate_board_canvas").performTouchInput {
            down(Offset(40f, 700f))
            moveBy(Offset(140f, -120f))
            up()
        }
        composeTestRule.waitForIdle()
        assertEquals(Offset.Zero, vm.boardState.value.panOffset)
        assertEquals(1f, vm.boardState.value.zoomScale, 0.001f)

        // Deselect image by tapping empty canvas, pan viewport, verify coordinates pill updates & tap resets to 0, 0
        composeTestRule.onNodeWithTag("slate_board_canvas").performTouchInput {
            down(Offset(40f, 700f))
            advanceEventTime(30)
            up()
        }
        composeTestRule.waitForIdle()
        assertNull(vm.boardState.value.selectedImageId)

        vm.updateViewport(2.0f, Offset(-300f, -400f))
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("screen_coordinates_indicator")
            .assertTextEquals("150, 200")

        composeTestRule.onNodeWithTag("screen_coordinates_indicator").performClick()
        composeTestRule.waitForIdle()
        assertEquals(Offset.Zero, vm.boardState.value.panOffset)
        composeTestRule.onNodeWithTag("screen_coordinates_indicator")
            .assertTextEquals("0, 0")
    }

    @Test
    fun `stylus writes directly on placed image whether unselected or selected and finger hand-draw writes on unselected image`() {
        val fixture = prepareBoardWithImage(fingerDraws = true)
        val vm = fixture.vm
        val placed = fixture.placed
        lateinit var hostView: View

        composeTestRule.setContent {
            hostView = LocalView.current
            val state by vm.boardState.collectAsStateWithLifecycle()
            SlateTheme(darkTheme = false) {
                BoardScreen(
                    slateId = fixture.slateId,
                    uiState = state,
                    viewModel = vm,
                    onNavigateBack = {},
                    onNavigateToNewSlate = {}
                )
            }
        }

        waitForBoardLoaded(vm)

        // 1. Select the image, then write right over it with a Stylus -> dismisses selection and commits stroke
        vm.selectPlacedImage(placed.id)
        composeTestRule.waitForIdle()
        assertEquals(placed.id, vm.boardState.value.selectedImageId)

        dispatchStylusStroke(
            view = hostView,
            points = listOf(
                Offset(190f, 240f),
                Offset(240f, 260f),
                Offset(310f, 290f)
            )
        )
        composeTestRule.waitForIdle()

        assertNull("Stylus writing on selected image clears selection handles cleanly", vm.boardState.value.selectedImageId)
        assertEquals("Stylus stroke on top of image should commit", 1, vm.boardState.value.strokes.size)
        val stylusStroke = vm.boardState.value.strokes.first()
        assertTrue(stylusStroke.points.any { it.x in 180f..320f && it.y in 230f..300f })

        // 2. While unselected and fingerDraws=true, dragging finger over image writes a second stroke on it
        composeTestRule.onNodeWithTag("slate_board_canvas").performTouchInput {
            down(Offset(200f, 320f))
            moveBy(Offset(70f, 15f))
            moveBy(Offset(60f, 15f))
            up()
        }
        composeTestRule.waitForIdle()

        assertEquals("Finger writing on unselected image should commit second stroke", 2, vm.boardState.value.strokes.size)

        // 3. Re-select the image; while selected, finger drag moves the image and blocks scroll (even with fingerDraws=true!)
        vm.selectPlacedImage(placed.id)
        composeTestRule.waitForIdle()
        val beforeMove = vm.boardState.value.images.first()

        composeTestRule.onNodeWithTag("slate_board_canvas").performTouchInput {
            down(Offset(240f, 270f))
            moveBy(Offset(80f, 50f))
            up()
        }
        composeTestRule.waitForIdle()

        val afterMove = vm.boardState.value.images.first()
        assertEquals("Finger drag on selected image must move image, not draw stroke", 2, vm.boardState.value.strokes.size)
        assertTrue(afterMove.x > beforeMove.x + 50f)
        assertTrue(afterMove.y > beforeMove.y + 30f)
        assertEquals(Offset.Zero, vm.boardState.value.panOffset)
        assertNotNull(vm.boardState.value.selectedImageId)

        // 4. Tapping the ergonomic close button touch target removes the selected image cleanly
        composeTestRule.onNodeWithTag("image_delete_touch_${placed.id}", useUnmergedTree = true).performClick()
        composeTestRule.waitForIdle()
        assertTrue("Clicking image close button should delete image", vm.boardState.value.images.isEmpty())
        assertNull(vm.boardState.value.selectedImageId)
    }

    private fun dispatchStylusStroke(view: View, points: List<Offset>) {
        val downTime = SystemClock.uptimeMillis()

        fun sendEvent(action: Int, pt: Offset, eventTime: Long) {
            val props = MotionEvent.PointerProperties().apply {
                id = 0
                toolType = MotionEvent.TOOL_TYPE_STYLUS
            }
            val coords = MotionEvent.PointerCoords().apply {
                x = pt.x
                y = pt.y
                pressure = 0.8f
                size = 0.1f
            }
            val ev = MotionEvent.obtain(
                downTime,
                eventTime,
                action,
                1,
                arrayOf(props),
                arrayOf(coords),
                0,
                0,
                1f,
                1f,
                0,
                0,
                InputDevice.SOURCE_STYLUS,
                0
            )
            composeTestRule.runOnUiThread {
                view.dispatchTouchEvent(ev)
            }
            ev.recycle()
        }

        sendEvent(MotionEvent.ACTION_DOWN, points.first(), downTime)
        points.drop(1).forEachIndexed { idx, pt ->
            sendEvent(MotionEvent.ACTION_MOVE, pt, downTime + (idx + 1) * 16L)
        }
        sendEvent(MotionEvent.ACTION_UP, points.last(), downTime + (points.size + 1) * 16L)
    }
}
