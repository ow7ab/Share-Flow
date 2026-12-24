package com.example.shareflow.ui.home

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import com.example.shareflow.core.designsystem.theme.ShareFlowTheme
import com.example.shareflow.data.invite.InvitePackageInfo
import com.example.shareflow.domain.model.AppLanguage
import com.example.shareflow.domain.model.AppSettings
import com.example.shareflow.domain.model.ConnectionState
import com.example.shareflow.domain.model.StorageSummary
import com.example.shareflow.domain.model.ThemeMode
import com.example.shareflow.network.DeviceNetworkStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class InviteShareSheetRobolectricTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private fun readyHomeState() = HomeUiState.Ready(
        settings = AppSettings(),
        totalTransferCount = 0,
        trustedDeviceCount = 0,
        recentTransfers = emptyList(),
        nearbyDevices = emptyList(),
        recentFiles = emptyList(),
        storageSummary = StorageSummary(
            totalBytes = 128_000_000_000L,
            usedBytes = 42_000_000_000L,
            availableBytes = 86_000_000_000L,
            breakdown = emptyList()
        ),
        connectionState = ConnectionState.Idle,
        networkStatus = DeviceNetworkStatus(
            isWifiConnected = false,
            localIpv4Address = null,
            isWifiEnabled = true,
            hasCheckedInitialState = true
        )
    )

    @Test
    fun `Home top bar shows exact Arabic invite button label on narrow screen in Light Mode`() {
        var clicked = false
        composeTestRule.setContent {
            ShareFlowTheme(themeMode = ThemeMode.LIGHT) {
                Box(modifier = Modifier.width(340.dp)) {
                    HomeDashboardContent(
                        uiState = readyHomeState(),
                        onNavigateToRoute = {},
                        onInviteClick = { clicked = true }
                    )
                }
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("home_invite_button")
            .assertIsDisplayed()
            .assertHeightIsAtLeast(48.dp)
        composeTestRule.onNodeWithText("دعوة").assertIsDisplayed()
        composeTestRule.onNodeWithTag("home_brand_title").assertIsDisplayed()
        composeTestRule.onNodeWithTag("home_connection_status").assertDoesNotExist()

        composeTestRule.onNodeWithTag("home_invite_button").performClick()
        assertTrue(clicked)
    }

    @Test
    fun `Home top bar shows exact Arabic invite button on wide screen in Dark Mode`() {
        composeTestRule.setContent {
            ShareFlowTheme(themeMode = ThemeMode.DARK) {
                Box(modifier = Modifier.width(840.dp)) {
                    HomeDashboardContent(
                        uiState = readyHomeState(),
                        onNavigateToRoute = {}
                    )
                }
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("home_invite_button")
            .assertIsDisplayed()
            .assertHeightIsAtLeast(48.dp)
        composeTestRule.onNodeWithText("دعوة").assertIsDisplayed()
    }

    @Test
    @Config(sdk = [36], qualifiers = "ar")
    fun `InviteShareSheet displays exact Arabic title, subtitle, badges, and all 4 options`() {
        var selectedOption: InviteOption? = null
        val pkgInfo = InvitePackageInfo(
            packageName = "com.share.ow7ab",
            appName = "ShareFlow",
            versionName = "0.0.6",
            versionCode = 6L,
            isSplitApk = true,
            totalSizeBytes = 24_000_000L,
            splitCount = 2,
            isExtractable = true
        )

        composeTestRule.setContent {
            ShareFlowTheme(themeMode = ThemeMode.LIGHT, appLanguage = AppLanguage.ARABIC) {
                InviteShareSheet(
                    packageInfo = pkgInfo,
                    activeOption = null,
                    statusMessage = null,
                    isErrorMessage = false,
                    onSelectOption = { selectedOption = it },
                    onDismissRequest = {}
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText("مشاركة تطبيق ShareFlow").assertIsDisplayed()
        composeTestRule.onNodeWithText("شارك التطبيق مع أصحابك بسهولة").assertIsDisplayed()
        composeTestRule.onNodeWithTag("invite_option_shareflow").performScrollTo().assertIsDisplayed().performClick()
        assertEquals(InviteOption.SHAREFLOW, selectedOption)

        composeTestRule.onNodeWithTag("invite_option_quick_share").performScrollTo().assertIsDisplayed().performClick()
        assertEquals(InviteOption.QUICK_SHARE, selectedOption)
        composeTestRule.onNodeWithText("المشاركة عن قرب").assertIsDisplayed()

        composeTestRule.onNodeWithTag("invite_option_bluetooth").performScrollTo().assertIsDisplayed().performClick()
        assertEquals(InviteOption.BLUETOOTH, selectedOption)
        composeTestRule.onNodeWithText("البلوتوث").assertIsDisplayed()

        composeTestRule.onNodeWithTag("invite_option_download_link").performScrollTo().assertIsDisplayed().performClick()
        assertEquals(InviteOption.DOWNLOAD_LINK, selectedOption)
    }

    @Test
    @Config(sdk = [36], qualifiers = "ar")
    fun `InviteShareSheet renders cleanly in Dark Mode with status feedback`() {
        composeTestRule.setContent {
            ShareFlowTheme(themeMode = ThemeMode.DARK, appLanguage = AppLanguage.ARABIC) {
                InviteShareSheet(
                    packageInfo = InvitePackageInfo(
                        packageName = "com.share.ow7ab",
                        appName = "ShareFlow",
                        versionName = "0.0.6",
                        versionCode = 6L,
                        isSplitApk = false,
                        totalSizeBytes = 18_500_000L,
                        splitCount = 0,
                        isExtractable = true
                    ),
                    activeOption = InviteOption.DOWNLOAD_LINK,
                    statusMessage = "جارٍ جلب أحدث رابط تحميل رسمي…",
                    isErrorMessage = false,
                    onSelectOption = {},
                    onDismissRequest = {}
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText("مشاركة تطبيق ShareFlow").assertIsDisplayed()
        composeTestRule.onNodeWithTag("invite_sheet_status_banner").assertIsDisplayed()
        composeTestRule.onNodeWithTag("invite_option_download_link").performScrollTo().assertIsDisplayed()
    }
}
