package com.example.shareflow.ui.tools

import android.app.Application
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.LayoutDirection
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.shareflow.core.designsystem.theme.ShareFlowTheme
import com.example.shareflow.domain.model.AppLanguage
import com.example.shareflow.domain.model.ThemeMode
import com.example.shareflow.navigation.ShareFlowRoutes
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], application = Application::class, qualifiers = "w412dp-h915dp-xhdpi")
class ToolsTabRedesignRobolectricTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun `every tool card navigates to its exact existing ShareFlow route`() {
        val clickedRoutes = mutableListOf<String>()

        composeTestRule.setContent {
            ShareFlowTheme(
                themeMode = ThemeMode.LIGHT,
                appLanguage = AppLanguage.ENGLISH
            ) {
                ToolsScreen(onNavigateToRoute = { clickedRoutes.add(it) })
            }
        }

        val expectedTagToRoute = listOf(
            "tools_card_send_files" to ShareFlowRoutes.SEND,
            "tools_card_receive_files" to ShareFlowRoutes.RECEIVE,
            "tools_card_qr_scanner" to ShareFlowRoutes.QR_SCANNER,
            "tools_card_qr_pairing" to ShareFlowRoutes.QR_PAIRING,
            "tools_card_file_transfer" to ShareFlowRoutes.TRANSFER_PROGRESS,
            "tools_card_connection_diagnostics" to ShareFlowRoutes.CONNECTION_DIAGNOSTICS,
            "tools_card_file_manager" to ShareFlowRoutes.FILES_HUB,
            "tools_card_app_sharing" to ShareFlowRoutes.APPLICATION_SHARING,
            "tools_card_image_tools" to ShareFlowRoutes.IMAGE_GALLERY,
            "tools_card_video_tools" to ShareFlowRoutes.VIDEO_PLAYER,
            "tools_card_recent_files" to ShareFlowRoutes.RECENT_FILES,
            "tools_card_music_player" to ShareFlowRoutes.MUSIC_PLAYER,
            "tools_card_compression" to ShareFlowRoutes.COMPRESSION,
            "tools_card_private_vault" to ShareFlowRoutes.PRIVATE_VAULT,
            "tools_card_storage_analyzer" to ShareFlowRoutes.STORAGE_ANALYZER,
            "tools_card_phone_migration" to ShareFlowRoutes.PHONE_MIGRATION,
            "tools_card_transfer_history" to ShareFlowRoutes.TRANSFER_HISTORY
        )

        val grid = composeTestRule.onNodeWithTag("tools_screen_list")
        expectedTagToRoute.forEach { (tag, expectedRoute) ->
            grid.performScrollToNode(hasTestTag(tag))
            composeTestRule.onNodeWithTag(tag).performClick()
            assertEquals("Route mismatch for $tag", expectedRoute, clickedRoutes.last())
        }
        assertEquals(expectedTagToRoute.size, clickedRoutes.size)
        grid.performScrollToNode(hasTestTag("tools_card_pdf_reader"))
        composeTestRule.onNodeWithTag("tools_card_pdf_reader").assertIsDisplayed()
    }

    @Test
    fun `search filters tools live and shows empty state with clear button`() {
        composeTestRule.setContent {
            ShareFlowTheme(
                themeMode = ThemeMode.DARK,
                appLanguage = AppLanguage.ENGLISH
            ) {
                ToolsScreen(onNavigateToRoute = {})
            }
        }

        val searchInput = composeTestRule.onNodeWithTag("tools_search_input")
        searchInput.performTextInput("QR")
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("tools_card_qr_scanner").assertIsDisplayed()
        composeTestRule.onNodeWithTag("tools_card_qr_pairing").assertIsDisplayed()
        composeTestRule.onNodeWithTag("tools_card_private_vault").assertDoesNotExist()

        searchInput.performTextClearance()
        searchInput.performTextInput("PDF")
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("tools_card_pdf_reader").assertIsDisplayed()
        composeTestRule.onNodeWithTag("tools_card_private_vault").assertDoesNotExist()

        searchInput.performTextClearance()
        searchInput.performTextInput("zzzz_nonexistent_tool")
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("tools_search_empty_state").assertIsDisplayed()
        composeTestRule.onNodeWithTag("tools_search_clear_button").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("tools_card_send_files").assertIsDisplayed()
    }

    @Test
    fun `arabic rtl layout renders header categories and supports arabic keyword search`() {
        composeTestRule.setContent {
            ShareFlowTheme(
                themeMode = ThemeMode.LIGHT,
                appLanguage = AppLanguage.ARABIC
            ) {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    ToolsScreen(onNavigateToRoute = {})
                }
            }
        }

        composeTestRule.onNodeWithTag("tools_header_title").assertIsDisplayed()
        composeTestRule.onNodeWithText("الأدوات").assertIsDisplayed()
        val searchInput = composeTestRule.onNodeWithTag("tools_search_input")
        searchInput.performTextInput("خزنة")
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("tools_card_private_vault").assertIsDisplayed()
        composeTestRule.onNodeWithTag("tools_card_send_files").assertDoesNotExist()

        searchInput.performTextClearance()
        searchInput.performTextInput("قارئ")
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("tools_card_pdf_reader").assertIsDisplayed()
        composeTestRule.onNodeWithTag("tools_card_private_vault").assertDoesNotExist()
    }

    @Test
    fun `category filter pills narrow visible tools and toggle back to all`() {
        composeTestRule.setContent {
            ShareFlowTheme(
                themeMode = ThemeMode.DARK,
                appLanguage = AppLanguage.ENGLISH
            ) {
                ToolsScreen(onNavigateToRoute = {})
            }
        }

        composeTestRule.onNodeWithTag("tools_category_filter_row")
            .performScrollToNode(hasTestTag("tools_filter_security_storage"))
        composeTestRule.onNodeWithTag("tools_filter_security_storage").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("tools_card_private_vault").assertIsDisplayed()
        composeTestRule.onNodeWithTag("tools_card_storage_analyzer").assertIsDisplayed()
        composeTestRule.onNodeWithTag("tools_card_send_files").assertDoesNotExist()

        composeTestRule.onNodeWithTag("tools_category_filter_row")
            .performScrollToNode(hasTestTag("tools_filter_all"))
        composeTestRule.onNodeWithTag("tools_filter_all").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("tools_card_send_files").assertIsDisplayed()
    }

    @Test
    @Config(sdk = [34], application = Application::class, qualifiers = "w840dp-h1100dp-xhdpi")
    fun `tablet layout renders tools grid cleanly without errors`() {
        composeTestRule.setContent {
            ShareFlowTheme(
                themeMode = ThemeMode.LIGHT,
                appLanguage = AppLanguage.ENGLISH
            ) {
                ToolsScreen(onNavigateToRoute = {})
            }
        }

        composeTestRule.onNodeWithTag("tools_screen_list").assertIsDisplayed()
        composeTestRule.onNodeWithTag("tools_card_send_files").assertIsDisplayed()
        composeTestRule.onNodeWithTag("tools_card_qr_scanner").assertIsDisplayed()
        composeTestRule.onNodeWithTag("tools_screen_list")
            .performScrollToNode(hasTestTag("tools_card_transfer_history"))
        composeTestRule.onNodeWithTag("tools_card_transfer_history").assertIsDisplayed()
    }
}
