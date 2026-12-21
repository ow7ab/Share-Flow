package com.example.shareflow.ui.discovery

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import com.example.MainActivity
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SmartConnectionUiRobolectricTest {

    @get:Rule
    val composeTestRule = createAndroidComposeRule<MainActivity>()

    private fun waitForTag(tag: String, timeoutMillis: Long = 5_000L) {
        composeTestRule.waitUntil(timeoutMillis = timeoutMillis) {
            composeTestRule
                .onAllNodesWithTag(tag, useUnmergedTree = true)
                .fetchSemanticsNodes()
                .isNotEmpty()
        }
    }

    private fun enterHomeDashboard() {
        composeTestRule.waitUntil(timeoutMillis = 5_000L) {
            val hasOnboarding = composeTestRule
                .onAllNodesWithTag("onboarding_skip_button", useUnmergedTree = true)
                .fetchSemanticsNodes()
                .isNotEmpty()
            val hasHome = composeTestRule
                .onAllNodesWithTag("home_receive_button", useUnmergedTree = true)
                .fetchSemanticsNodes()
                .isNotEmpty()
            hasOnboarding || hasHome
        }
        if (
            composeTestRule
                .onAllNodesWithTag("onboarding_skip_button", useUnmergedTree = true)
                .fetchSemanticsNodes()
                .isNotEmpty()
        ) {
            composeTestRule.onNodeWithTag("onboarding_skip_button").performClick()
        }
        waitForTag("home_receive_button")
    }

    @Test
    fun `receive screen hides premature smart QR and opens diagnostics screen cleanly`() {
        enterHomeDashboard()
        composeTestRule.onNodeWithTag("home_receive_button").performClick()
        waitForTag("receive_screen_list")
        composeTestRule.waitForIdle()

        // Smart phase pill and hotspot toggle must be displayed; premature QR must NOT appear before ready
        composeTestRule.onNodeWithTag("receive_smart_phase_pill").assertIsDisplayed()
        composeTestRule.onNodeWithTag("receive_hotspot_switch").assertIsDisplayed()
        composeTestRule.onNodeWithTag("receive_diagnostics_button").assertIsDisplayed()
        assertTrue(
            "Smart QR must not render before hotspot & TCP server are verified ready",
            composeTestRule.onAllNodesWithTag("receive_live_smart_qr_card", useUnmergedTree = true)
                .fetchSemanticsNodes()
                .isEmpty()
        )

        // Open Connection Diagnostics from Receive top bar
        composeTestRule.onNodeWithTag("receive_diagnostics_button").performClick()
        waitForTag("connection_diagnostics_screen")
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("diagnostics_phase_pill").assertIsDisplayed()
        composeTestRule.onNodeWithTag("diagnostics_test_connection_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("diagnostics_copy_report_button").assertIsDisplayed()

        // Run Test Connection action and verify result row renders cleanly
        composeTestRule.onNodeWithTag("diagnostics_test_connection_button").performClick()
        composeTestRule.waitForIdle()
        val diagList = composeTestRule.onNodeWithTag("connection_diagnostics_screen")
        diagList.performScrollToNode(hasTestTag("diagnostics_test_result_row"))
        composeTestRule.onNodeWithTag("diagnostics_test_result_row").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun `unified receive keeps QR inline and tools omits removed utilities`() {
        enterHomeDashboard()
        composeTestRule.onNodeWithTag("home_receive_button").performClick()
        waitForTag("receive_screen_list")
        composeTestRule.waitForIdle()

        // Redundant bottom QR jump-out card must be absent; all receiving stays inline
        assertTrue(
            composeTestRule.onAllNodesWithTag("receive_qr_card", useUnmergedTree = true)
                .fetchSemanticsNodes()
                .isEmpty()
        )
        composeTestRule.onNodeWithTag("receive_toggle_button").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("receive_direct_p2p_badge").performScrollTo().assertIsDisplayed()

        // Navigate back to Home -> Tools -> verify unrequested legacy cards remain absent and core/redesigned tools display cleanly
        composeTestRule.onNodeWithTag("top_bar_back_button").performClick()
        waitForTag("nav_item_tools")
        composeTestRule.onNodeWithTag("nav_item_tools").performClick()
        waitForTag("tools_screen_list")

        listOf(
            "tools_card_duplicate_finder",
            "tools_card_large_files",
            "tools_card_favorites",
            "tools_card_qr_scanner",
            "tools_card_app_sharing"
        ).forEach { removedTag ->
            assertTrue(
                "$removedTag must be absent from Tools tab",
                composeTestRule.onAllNodesWithTag(removedTag, useUnmergedTree = true)
                    .fetchSemanticsNodes()
                    .isEmpty()
            )
        }

        val toolsList = composeTestRule.onNodeWithTag("tools_screen_list")
        toolsList.performScrollToNode(hasTestTag("tools_card_private_vault"))
        composeTestRule.onNodeWithTag("tools_card_private_vault").assertIsDisplayed()
        toolsList.performScrollToNode(hasTestTag("tools_card_storage_analyzer"))
        composeTestRule.onNodeWithTag("tools_card_storage_analyzer").assertIsDisplayed()
        toolsList.performScrollToNode(hasTestTag("tools_card_phone_migration"))
        composeTestRule.onNodeWithTag("tools_card_phone_migration").assertIsDisplayed()
        toolsList.performScrollToNode(hasTestTag("tools_card_connection_diagnostics"))
        composeTestRule.onNodeWithTag("tools_card_connection_diagnostics").assertIsDisplayed()
    }

    @Test
    fun `receive shows quick pairing guide and settings places app update cleanly inside about card`() {
        enterHomeDashboard()
        composeTestRule.onNodeWithTag("home_receive_button").performClick()
        waitForTag("receive_screen_list")
        composeTestRule.waitForIdle()

        val receiveList = composeTestRule.onNodeWithTag("receive_screen_list")
        receiveList.performScrollToNode(hasTestTag("receive_quick_guide_card"))
        composeTestRule.onNodeWithTag("receive_quick_guide_card").assertIsDisplayed()

        // Return Home and open Settings
        composeTestRule.onNodeWithTag("top_bar_back_button").performClick()
        waitForTag("nav_item_settings")
        composeTestRule.onNodeWithTag("nav_item_settings").performClick()
        waitForTag("settings_list")
        composeTestRule.waitForIdle()

        val settingsList = composeTestRule.onNodeWithTag("settings_list")
        settingsList.performScrollToNode(hasTestTag("settings_section_about"))
        composeTestRule.onNodeWithTag("settings_section_about").assertIsDisplayed()
        composeTestRule.onNodeWithTag("settings_app_update_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("settings_reset_button").assertIsDisplayed()

        val updateBounds = composeTestRule.onNodeWithTag("settings_app_update_button").fetchSemanticsNode().boundsInRoot
        val resetBounds = composeTestRule.onNodeWithTag("settings_reset_button").fetchSemanticsNode().boundsInRoot
        org.junit.Assert.assertTrue(updateBounds.bottom <= resetBounds.top + 1f)

        // Standalone Cloud Update card, website link, and release log shortcuts are removed from Settings
        listOf(
            "settings_section_cloud_update",
            "settings_open_official_website_button",
            "settings_open_updates_center_button",
            "settings_update_url_input"
        ).forEach { removedTag ->
            org.junit.Assert.assertTrue(
                composeTestRule.onAllNodesWithTag(removedTag, useUnmergedTree = true)
                    .fetchSemanticsNodes()
                    .isEmpty()
            )
        }
    }
}
