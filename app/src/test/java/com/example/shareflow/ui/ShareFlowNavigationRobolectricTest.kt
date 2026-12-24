package com.example.shareflow.ui

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import com.example.MainActivity
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ShareFlowNavigationRobolectricTest {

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
                .onAllNodesWithTag("home_send_button", useUnmergedTree = true)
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
        waitForTag("home_send_button")
    }

    @Test
    fun `home dashboard hides top device card and displays compact header actions and all sections`() {
        enterHomeDashboard()

        // Top device card & header settings shortcut must be completely hidden
        org.junit.Assert.assertTrue(
            composeTestRule.onAllNodesWithTag("home_hero_card", useUnmergedTree = true)
                .fetchSemanticsNodes()
                .isEmpty()
        )
        org.junit.Assert.assertTrue(
            composeTestRule.onAllNodesWithTag("home_settings_shortcut", useUnmergedTree = true)
                .fetchSemanticsNodes()
                .isEmpty()
        )

        // Compact Header: brand wordmark + compact invite button (connection status pill removed)
        composeTestRule.onNodeWithTag("home_brand_title").assertIsDisplayed()
        composeTestRule.onNodeWithTag("home_invite_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("home_connection_status").assertDoesNotExist()

        // Main actions: Prominent equal-size Send & Receive (usage hint removed per user request)
        composeTestRule.onNodeWithTag("home_send_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("home_receive_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("home_unified_transfer_hint").assertDoesNotExist()
        composeTestRule.onNodeWithTag("shareflow_navigation_bar").assertIsDisplayed()

        // Disconnected Nearby section must NOT exist on Home — sending/receiving live strictly in SEND & RECEIVE
        org.junit.Assert.assertTrue(
            composeTestRule.onAllNodesWithTag("home_section_nearby_devices", useUnmergedTree = true)
                .fetchSemanticsNodes()
                .isEmpty()
        )

        // Scroll through Home Dashboard sections
        val list = composeTestRule.onNodeWithTag("home_dashboard_list")
        org.junit.Assert.assertTrue(
            composeTestRule.onAllNodesWithTag("home_section_recent_transfers", useUnmergedTree = true)
                .fetchSemanticsNodes()
                .isEmpty()
        )
        org.junit.Assert.assertTrue(
            composeTestRule.onAllNodesWithTag("home_recent_transfers_empty", useUnmergedTree = true)
                .fetchSemanticsNodes()
                .isEmpty()
        )

        // Recent Files card must NOT appear on the Home Dashboard
        org.junit.Assert.assertTrue(
            composeTestRule.onAllNodesWithTag("home_section_recent_files", useUnmergedTree = true)
                .fetchSemanticsNodes()
                .isEmpty()
        )
        org.junit.Assert.assertTrue(
            composeTestRule.onAllNodesWithTag("home_recent_files_empty", useUnmergedTree = true)
                .fetchSemanticsNodes()
                .isEmpty()
        )

        list.performScrollToNode(hasTestTag("home_section_storage"))
        composeTestRule.onNodeWithTag("home_section_storage").assertIsDisplayed()

        list.performScrollToNode(hasTestTag("home_section_quick_tools"))
        composeTestRule.onNodeWithTag("home_section_quick_tools").assertIsDisplayed()
    }

    @Test
    fun `navigates across all four bottom navigation tabs and verifies unified files and media hub`() {
        enterHomeDashboard()

        // Media tab is merged into Files & Media — no separate nav_item_media tab
        composeTestRule.onNodeWithTag("nav_item_media").assertDoesNotExist()

        // 1. Unified Files & Media tab — Media Studio players + inline filters (Categories section removed)
        composeTestRule.onNodeWithTag("nav_item_files").performClick()
        waitForTag("files_screen_list")
        val filesList = composeTestRule.onNodeWithTag("files_screen_list")
        composeTestRule.onNodeWithTag("files_unified_media_players").assertIsDisplayed()
        composeTestRule.onNodeWithTag("media_card_photos").assertIsDisplayed()
        composeTestRule.onNodeWithTag("media_card_videos").assertIsDisplayed()
        composeTestRule.onNodeWithTag("media_card_music").assertIsDisplayed()
        composeTestRule.onNodeWithTag("media_card_photos").performClick()
        waitForTag("top_bar_back_button")
        composeTestRule.onNodeWithTag("top_bar_back_button").performClick()
        waitForTag("files_screen_list")

        listOf(
            "files_category_images",
            "files_category_videos",
            "files_category_audio",
            "files_category_documents",
            "files_category_archives",
            "files_category_apk_files",
            "files_category_downloads",
            "files_category_other_files"
        ).forEach { categoryTag ->
            org.junit.Assert.assertTrue(
                "Removed category card $categoryTag must not appear in Files & Media",
                composeTestRule.onAllNodesWithTag(categoryTag, useUnmergedTree = true)
                    .fetchSemanticsNodes()
                    .isEmpty()
            )
        }
        filesList.performScrollToNode(hasTestTag("files_inline_category_filters"))
        composeTestRule.onNodeWithTag("files_inline_category_filters").assertIsDisplayed()

        // 2. Tools tab — redesigned 2-column grid with core tools + requested real tools, no Ready badges
        composeTestRule.onNodeWithTag("nav_item_tools").performClick()
        waitForTag("tools_screen_list")
        val toolsList = composeTestRule.onNodeWithTag("tools_screen_list")
        listOf(
            "tools_card_private_vault",
            "tools_card_storage_analyzer",
            "tools_card_phone_migration",
            "tools_card_transfer_history",
            "tools_card_compression",
            "tools_card_pdf_reader",
            "tools_card_connection_diagnostics"
        ).forEach { toolTag ->
            toolsList.performScrollToNode(hasTestTag(toolTag))
            composeTestRule.onNodeWithTag(toolTag).assertIsDisplayed()
        }
        listOf(
            "tools_card_send_files",
            "tools_card_receive_files",
            "tools_card_qr_scanner",
            "tools_card_qr_pairing",
            "tools_card_file_transfer",
            "tools_card_file_manager",
            "tools_card_app_sharing",
            "tools_card_image_tools",
            "tools_card_video_tools",
            "tools_card_recent_files",
            "tools_card_music_player",
            "tools_card_duplicate_finder",
            "tools_card_large_files",
            "tools_card_favorites",
            "tools_category_filter_row"
        ).forEach { removedToolTag ->
            composeTestRule.onNodeWithTag(removedToolTag).assertDoesNotExist()
        }
        org.junit.Assert.assertTrue(
            "Ready badge must not appear on Tools cards",
            composeTestRule.onAllNodes(
                androidx.compose.ui.test.hasText("جاهز", substring = false)
                    .or(androidx.compose.ui.test.hasText("Ready", substring = false)),
                useUnmergedTree = true
            ).fetchSemanticsNodes().isEmpty()
        )

        // Open Storage Analyzer real screen
        toolsList.performScrollToNode(hasTestTag("tools_card_storage_analyzer"))
        composeTestRule.onNodeWithTag("tools_card_storage_analyzer").performClick()
        waitForTag("storage_analyzer_screen")
        composeTestRule.onNodeWithTag("storage_analyzer_indicator").assertIsDisplayed()
        composeTestRule.onNodeWithTag("top_bar_back_button").performClick()
        waitForTag("tools_screen_list")

        // Open Transfer History from Tools (scroll to bottom spacer so card clears floating glass nav bar)
        toolsList.performScrollToNode(hasTestTag("tools_bottom_spacer"))
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("tools_card_transfer_history").performClick()
        waitForTag("history_empty_state")
        composeTestRule.onNodeWithTag("history_empty_state").assertIsDisplayed()
        composeTestRule.onNodeWithTag("top_bar_back_button").performClick()
        waitForTag("tools_screen_list")

        // 4. Settings tab — unified Language/Appearance/Device card, no Local Data Management, App Update inside About above Reset
        composeTestRule.onNodeWithTag("nav_item_settings").performClick()
        waitForTag("settings_list")
        val settingsList = composeTestRule.onNodeWithTag("settings_list")
        settingsList.performScrollToNode(hasTestTag("settings_card_general_device"))
        composeTestRule.onNodeWithTag("settings_card_general_device").assertIsDisplayed()
        val generalCardBounds = composeTestRule.onNodeWithTag("settings_card_general_device").fetchSemanticsNode().boundsInRoot
        listOf(
            "settings_section_language",
            "settings_section_appearance",
            "settings_section_device_info"
        ).forEach { innerSectionTag ->
            composeTestRule.onNodeWithTag(innerSectionTag).assertIsDisplayed()
            val innerBounds = composeTestRule.onNodeWithTag(innerSectionTag).fetchSemanticsNode().boundsInRoot
            org.junit.Assert.assertTrue(
                "$innerSectionTag must be contained inside settings_card_general_device",
                innerBounds.top >= generalCardBounds.top - 1f && innerBounds.bottom <= generalCardBounds.bottom + 1f
            )
        }
        listOf(
            "settings_section_permissions",
            "settings_section_about"
        ).forEach { sectionTag ->
            settingsList.performScrollToNode(hasTestTag(sectionTag))
            composeTestRule.onNodeWithTag(sectionTag).assertIsDisplayed()
        }
        composeTestRule.onNodeWithTag("settings_app_update_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("settings_reset_button").assertIsDisplayed()
        val updateBounds = composeTestRule.onNodeWithTag("settings_app_update_button").fetchSemanticsNode().boundsInRoot
        val resetBounds = composeTestRule.onNodeWithTag("settings_reset_button").fetchSemanticsNode().boundsInRoot
        org.junit.Assert.assertTrue(
            "App Update button must appear directly above Reset Settings button",
            updateBounds.bottom <= resetBounds.top + 1f
        )

        listOf(
            "settings_section_local_data",
            "settings_clear_cache_button",
            "settings_clear_history_button",
            "settings_clear_favorites_button",
            "settings_revoke_trusted_button",
            "settings_section_transfer",
            "settings_section_privacy",
            "settings_section_cloud_update",
            "settings_accent_cobalt",
            "settings_dynamic_color_switch",
            "settings_conn_auto",
            "settings_visibility_everyone_nearby",
            "settings_open_official_website_button",
            "settings_open_updates_center_button"
        ).forEach { removedTag ->
            composeTestRule.onNodeWithTag(removedTag).assertDoesNotExist()
        }

        // 5. Return to Home tab (scroll up / allow auto-hide bottom bar to reveal)
        settingsList.performScrollToNode(hasTestTag("settings_card_general_device"))
        waitForTag("nav_item_home")
        composeTestRule.onNodeWithTag("nav_item_home").performClick()
        waitForTag("home_send_button")
        composeTestRule.onNodeWithTag("home_send_button").assertIsDisplayed()
    }

    @Test
    fun `navigates to send receive and settings tab from home`() {
        enterHomeDashboard()

        // Send screen
        composeTestRule.onNodeWithTag("home_send_button").performClick()
        waitForTag("send_screen_list")
        composeTestRule.onNodeWithTag("send_category_selector").assertIsDisplayed()
        composeTestRule.onNodeWithTag("send_selected_counter").assertIsDisplayed()
        composeTestRule.onNodeWithTag("send_total_size").assertIsDisplayed()
        composeTestRule.onNodeWithTag("send_continue_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("send_continue_button").assertIsNotEnabled()
        composeTestRule.onNodeWithTag("top_bar_back_button").performClick()
        waitForTag("home_send_button")

        // Unified Receive screen (inline controls only — no disconnected bottom QR jump-out card)
        composeTestRule.onNodeWithTag("home_receive_button").performClick()
        waitForTag("receive_screen_list")
        composeTestRule.waitForIdle()
        val receiveList = composeTestRule.onNodeWithTag("receive_screen_list")
        composeTestRule.onNodeWithTag("receive_toggle_button").performScrollTo().assertIsDisplayed()
        receiveList.performScrollToNode(hasTestTag("receive_connection_status_card"))
        composeTestRule.onNodeWithTag("receive_connection_status_card").assertIsDisplayed()
        receiveList.performScrollToNode(hasTestTag("receive_discovery_status_card"))
        composeTestRule.onNodeWithTag("receive_discovery_status_card").assertIsDisplayed()
        org.junit.Assert.assertTrue(
            composeTestRule.onAllNodesWithTag("receive_qr_card", useUnmergedTree = true)
                .fetchSemanticsNodes()
                .isEmpty()
        )

        // Navigate back to Home
        composeTestRule.onNodeWithTag("top_bar_back_button").performClick()
        waitForTag("home_send_button")

        // Settings accessed via bottom navigation Settings tab
        composeTestRule.onNodeWithTag("nav_item_settings").performClick()
        waitForTag("settings_list")
        composeTestRule.onNodeWithTag("settings_section_appearance").assertIsDisplayed()
    }

    @Test
    fun `unified glass bottom navigation bar stays consistently displayed across all four tabs and rapid switches`() {
        enterHomeDashboard()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("shareflow_navigation_bar").assertIsDisplayed()
        composeTestRule.onNodeWithTag("nav_item_media").assertDoesNotExist()

        val tabSequence = listOf(
            "nav_item_files" to "files_screen_list",
            "nav_item_tools" to "tools_screen_list",
            "nav_item_settings" to "settings_list",
            "nav_item_home" to "home_send_button",
            // Rapid reverse & cross-tab switching
            "nav_item_settings" to "settings_list",
            "nav_item_files" to "files_screen_list",
            "nav_item_tools" to "tools_screen_list",
            "nav_item_home" to "home_send_button"
        )

        tabSequence.forEach { (navTag, screenTag) ->
            composeTestRule.onNodeWithTag(navTag).performClick()
            waitForTag(screenTag)
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("shareflow_navigation_bar").assertIsDisplayed()
        }
    }
}
