package com.example

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import com.savindu.slate.MainActivity
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.math.abs

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w360dp-h640dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class NotesUiRobolectricTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun `notes have no 3 dot button slates support color change and grid packs slates without empty spaces`() {
        composeRule.waitUntil(timeoutMillis = 10_000L) {
            composeRule.onAllNodesWithTag("home_new_slate_button").fetchSemanticsNodes().isNotEmpty()
        }

        // Verify Home Settings has no external folder option
        composeRule.onNodeWithTag("home_settings_button").performClick()
        composeRule.waitUntil(timeoutMillis = 5_000L) {
            composeRule.onAllNodesWithTag("theme_toggle_button").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onAllNodesWithTag("settings_external_folder_toggle", useUnmergedTree = true).assertCountEquals(0)
        // Close Home Settings via scrim/button
        composeRule.onNodeWithTag("home_settings_button").performClick()

        // 0. Create first Drawing Slate (Canvas 1) and verify Select tool 2nd-touch bar, Board Settings & Share export options
        composeRule.onNodeWithTag("home_new_slate_button").performClick()
        composeRule.waitUntil(timeoutMillis = 5_000L) {
            composeRule.onAllNodesWithTag("home_new_slate_option_button").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("home_new_slate_option_button").performClick()
        composeRule.waitUntil(timeoutMillis = 10_000L) {
            composeRule.onAllNodesWithTag("board_settings_button").fetchSemanticsNodes().isNotEmpty()
        }

        // First touch of Select tool does NOT show Freeform/Rectangle bar; second touch DOES
        composeRule.onNodeWithTag("tool_select_button").performClick()
        composeRule.waitForIdle()
        composeRule.onAllNodesWithTag("selection_mode_toggle_bar", useUnmergedTree = true).assertCountEquals(0)
        composeRule.onNodeWithTag("tool_select_button").performClick()
        composeRule.waitUntil(timeoutMillis = 5_000L) {
            composeRule.onAllNodesWithTag("selection_mode_toggle_bar").fetchSemanticsNodes().isNotEmpty()
        }

        // Horizontal toolbar collapses to compact pill and expands back out
        composeRule.onNodeWithTag("collapse_horizontal_toolbar_button").performClick()
        composeRule.waitUntil(timeoutMillis = 5_000L) {
            composeRule.onAllNodesWithTag("expand_horizontal_toolbar_button").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onAllNodesWithTag("top_center_tools_capsule", useUnmergedTree = true).assertCountEquals(0)
        composeRule.onNodeWithTag("expand_horizontal_toolbar_button").performClick()
        composeRule.waitUntil(timeoutMillis = 5_000L) {
            composeRule.onAllNodesWithTag("top_center_tools_capsule").fetchSemanticsNodes().isNotEmpty()
        }

        // Board Settings has NO color swatches; Horizontal toolbar toggle hides & shows toolbar; Share popover has NO PNG option
        composeRule.onNodeWithTag("board_settings_button").performClick()
        composeRule.waitUntil(timeoutMillis = 5_000L) {
            composeRule.onAllNodesWithTag("board_settings_share_button").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onAllNodes(hasTestTagPrefix("board_popover_color_"), useUnmergedTree = true).assertCountEquals(0)
        composeRule.onNodeWithTag("settings_horizontal_toolbar_toggle").performClick()
        composeRule.waitUntil(timeoutMillis = 5_000L) {
            composeRule.onAllNodesWithTag("top_center_tools_capsule").fetchSemanticsNodes().isEmpty()
        }
        composeRule.onAllNodesWithTag("expand_horizontal_toolbar_button", useUnmergedTree = true).assertCountEquals(0)
        composeRule.onNodeWithTag("settings_horizontal_toolbar_toggle").performClick()
        composeRule.waitUntil(timeoutMillis = 5_000L) {
            composeRule.onAllNodesWithTag("top_center_tools_capsule").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("board_settings_share_button").performClick()
        composeRule.waitUntil(timeoutMillis = 5_000L) {
            composeRule.onAllNodesWithTag("share_original_slate_button").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onAllNodesWithTag("share_image_png_button", useUnmergedTree = true).assertCountEquals(0)
        composeRule.onNodeWithTag("pdf_quality_120_button").assertIsDisplayed()
        composeRule.onNodeWithTag("pdf_quality_180_button").assertIsDisplayed()
        composeRule.onNodeWithTag("pdf_quality_original_button").assertIsDisplayed()
        composeRule.onNodeWithTag("share_pdf_a4_button").assertIsDisplayed()
        composeRule.onNodeWithTag("save_pdf_button").assertIsDisplayed()
        composeRule.onNodeWithTag("share_drive_link_button").assertIsDisplayed()

        composeRule.onNodeWithTag("board_back_button").performClick()
        composeRule.waitUntil(timeoutMillis = 10_000L) {
            composeRule.onAllNodesWithTag("home_new_slate_button").fetchSemanticsNodes().isNotEmpty()
        }

        // 1. Tap New -> Text Note (short 1-line note, sits chronologically BETWEEN Canvas 1 and Canvas 2)
        composeRule.onNodeWithTag("home_new_slate_button").performClick()
        composeRule.waitUntil(timeoutMillis = 5_000L) {
            composeRule.onAllNodesWithTag("home_new_note_button").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("home_new_note_button").performClick()

        // Blank note opens directly in Edit mode with NO title input
        composeRule.waitUntil(timeoutMillis = 10_000L) {
            composeRule.onAllNodesWithTag("note_body_input").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onAllNodesWithTag("note_title_input", useUnmergedTree = true).assertCountEquals(0)
        composeRule.onAllNodesWithTag("note_title_display", useUnmergedTree = true).assertCountEquals(0)

        composeRule.onNodeWithTag("note_body_input").performTextReplacement("# Groceries\n- [ ] Milk\n- Bread")

        // Switch to View mode — preview text wrapped in SelectionContainer, still NO title display
        composeRule.onNodeWithTag("note_view_mode_button").performClick()
        composeRule.waitUntil(timeoutMillis = 5_000L) {
            composeRule.onAllNodesWithTag("note_fab_edit").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("note_fab_edit").assertIsDisplayed()
        composeRule.onNodeWithTag("note_preview_selection_container", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onAllNodesWithTag("note_title_display", useUnmergedTree = true).assertCountEquals(0)

        // Note Settings has NO color picker, NO dark mode toggle, and opens a SEPARATE Share card
        composeRule.onNodeWithTag("note_settings_button").performClick()
        composeRule.waitUntil(timeoutMillis = 5_000L) {
            composeRule.onAllNodesWithTag("note_settings_share_button").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onAllNodes(hasTestTagPrefix("note_popover_color_"), useUnmergedTree = true).assertCountEquals(0)
        composeRule.onAllNodesWithTag("note_theme_toggle_button", useUnmergedTree = true).assertCountEquals(0)
        composeRule.onAllNodesWithTag("note_share_text_button", useUnmergedTree = true).assertCountEquals(0)
        composeRule.onNodeWithTag("note_settings_share_button").performClick()
        composeRule.waitUntil(timeoutMillis = 5_000L) {
            composeRule.onAllNodesWithTag("note_share_text_button").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("note_share_text_button").assertIsDisplayed()
        composeRule.onAllNodesWithTag("note_copy_text_button", useUnmergedTree = true).assertCountEquals(0)
        composeRule.onAllNodesWithTag("note_share_slate_button", useUnmergedTree = true).assertCountEquals(0)
        composeRule.onNodeWithTag("note_share_pdf_button").assertIsDisplayed()
        composeRule.onNodeWithTag("note_share_link_button").assertIsDisplayed()
        // Dismiss Note Share popover
        composeRule.onNodeWithTag("note_settings_button").performClick()
        composeRule.waitForIdle()

        // Toggle checklist item directly in View mode
        composeRule.onNodeWithTag("note_checklist_row_1").performClick()

        // Toggle back to Edit mode via FAB
        composeRule.onNodeWithTag("note_fab_edit").performClick()
        composeRule.waitUntil(timeoutMillis = 5_000L) {
            composeRule.onAllNodesWithTag("note_edit_toolbar").fetchSemanticsNodes().isNotEmpty()
        }

        composeRule.onNodeWithTag("note_body_input").performTextReplacement("Short one-line reminder")

        // Return Home — short note card renders full-width body with NO title and NO 3-dot icon
        composeRule.onNodeWithTag("note_back_button").performClick()
        composeRule.waitUntil(timeoutMillis = 10_000L) {
            composeRule.onAllNodesWithTag("slates_grid").fetchSemanticsNodes().isNotEmpty() &&
                composeRule.onAllNodesWithText("Short one-line reminder", substring = true).fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onAllNodesWithText("Untitled Note").assertCountEquals(0)
        composeRule.onAllNodesWithContentDescription("Note options").assertCountEquals(0)
        composeRule.onAllNodes(hasTestTagPrefix("note_card_menu_button_")).assertCountEquals(0)

        // Long-press the Text Note card -> Change color works, Rename is absent
        composeRule.onNode(hasText("Short one-line reminder", substring = true)).performTouchInput { longClick() }
        composeRule.waitUntil(timeoutMillis = 5_000L) {
            composeRule.onAllNodesWithTag("context_change_color_button").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onAllNodesWithTag("context_rename_button").assertCountEquals(0)
        composeRule.onNodeWithTag("context_change_color_button").performClick()
        composeRule.waitUntil(timeoutMillis = 5_000L) {
            composeRule.onAllNodesWithTag("note_color_picker_dialog").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("note_color_option_${0xFFDCE775L}").performClick()

        // 2. Create a second Drawing Slate (Canvas 2, newer than the Note!) -> Canvas 2 & Canvas 1 must pair together on the SAME row!
        composeRule.onNodeWithTag("home_new_slate_button").performClick()
        composeRule.waitUntil(timeoutMillis = 5_000L) {
            composeRule.onAllNodesWithTag("home_new_slate_option_button").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("home_new_slate_option_button").performClick()
        composeRule.waitUntil(timeoutMillis = 10_000L) {
            composeRule.onAllNodesWithTag("board_back_button").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("board_back_button").performClick()
        composeRule.waitUntil(timeoutMillis = 10_000L) {
            composeRule.onAllNodes(hasTestTagPrefix("slate_card_date_")).fetchSemanticsNodes().size >= 2
        }

        // Verify both Drawing Slate cards show Note-style date footers and sit side-by-side on the SAME row (zero empty space!)
        val canvasDateNodes = composeRule.onAllNodes(hasTestTagPrefix("slate_card_date_"))
        val canvas1DateBounds = canvasDateNodes[0].getUnclippedBoundsInRoot()
        val canvas2DateBounds = canvasDateNodes[1].getUnclippedBoundsInRoot()
        assertTrue(
            "Both drawing slates should share the same grid row to avoid empty gaps (tops: ${canvas1DateBounds.top.value}, ${canvas2DateBounds.top.value})",
            abs(canvas1DateBounds.top.value - canvas2DateBounds.top.value) < 12f
        )

        // Verify Drawing Slate long-press menu ALSO includes Change color
        composeRule.onAllNodes(hasTestTagPrefix("slate_card_date_"))[0].performTouchInput { longClick() }
        composeRule.waitUntil(timeoutMillis = 5_000L) {
            composeRule.onAllNodesWithTag("context_change_color_button").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("context_change_color_button").performClick()
        composeRule.waitUntil(timeoutMillis = 5_000L) {
            composeRule.onAllNodesWithTag("note_color_picker_dialog").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("note_color_option_${0xFFFFAB91L}").performClick()

        // 3. Create a long (>3 lines) Text Note and confirm dynamic card height > short card height & full width
        composeRule.onNodeWithTag("home_new_slate_button").performClick()
        composeRule.waitUntil(timeoutMillis = 5_000L) {
            composeRule.onAllNodesWithTag("home_new_note_button").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("home_new_note_button").performClick()
        composeRule.waitUntil(timeoutMillis = 10_000L) {
            composeRule.onAllNodesWithTag("note_body_input").fetchSemanticsNodes().isNotEmpty()
        }
        val multiLineText = "First line of a longer note\nSecond line with details\nThird line continues\nFourth hidden line\nFifth hidden line\nSixth hidden line"
        composeRule.onNodeWithTag("note_body_input").performTextReplacement(multiLineText)
        composeRule.onNodeWithTag("note_back_button").performClick()
        composeRule.waitUntil(timeoutMillis = 10_000L) {
            composeRule.onAllNodesWithText("First line of a longer note", substring = true)
                .fetchSemanticsNodes().isNotEmpty()
        }

        val gridBounds = composeRule.onNodeWithTag("slates_grid").getUnclippedBoundsInRoot()
        val shortPreview = composeRule.onNode(hasText("Short one-line reminder", substring = true)).getUnclippedBoundsInRoot()
        val longPreview = composeRule.onNode(hasText("First line of a longer note", substring = true)).getUnclippedBoundsInRoot()

        val shortHeight = shortPreview.bottom.value - shortPreview.top.value
        val longHeight = longPreview.bottom.value - longPreview.top.value
        val longWidth = longPreview.right.value - longPreview.left.value
        val gridWidth = gridBounds.right.value - gridBounds.left.value

        assertTrue(
            "Multi-line note preview ($longHeight) should be taller than 1-line note preview ($shortHeight)",
            longHeight > shortHeight
        )
        assertTrue(
            "Full-width note preview ($longWidth) should exceed half of grid width ($gridWidth)",
            longWidth > gridWidth * 0.55f
        )
    }

    private fun hasTestTagPrefix(prefix: String) =
        SemanticsMatcher("TestTag starts with $prefix") { node ->
            val tag = node.config.getOrNull(SemanticsProperties.TestTag)
            tag != null && tag.startsWith(prefix)
        }
}
