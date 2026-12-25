package com.example.shareflow.ui.history

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import com.example.shareflow.core.common.AppResult
import com.example.shareflow.core.designsystem.theme.ShareFlowTheme
import com.example.shareflow.domain.model.AppLanguage
import com.example.shareflow.domain.model.ConnectionState
import com.example.shareflow.domain.model.ConnectionType
import com.example.shareflow.domain.model.PeerDevice
import com.example.shareflow.domain.model.ThemeMode
import com.example.shareflow.domain.model.TransferDirection
import com.example.shareflow.domain.model.TransferFileType
import com.example.shareflow.domain.model.TransferItem
import com.example.shareflow.domain.model.TransferRecord
import com.example.shareflow.domain.model.TransferSession
import com.example.shareflow.domain.model.TransferState
import com.example.shareflow.domain.model.TransferStatus
import com.example.shareflow.domain.repository.TransferHistoryRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class TransferHistoryRedesignRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val testDispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `header displays compact actions and all six primary horizontal filters`() {
        val sample = sampleRecord("r1", "s1", "notes.pdf", TransferDirection.SENT, TransferStatus.COMPLETED_VERIFIED, "Pixel 9")
        var settingsClicked = false
        var selectedFilter: HistoryFilter? = null

        composeRule.setContent {
            ShareFlowTheme(appLanguage = AppLanguage.ARABIC, themeMode = ThemeMode.LIGHT) {
                TransferHistoryContent(
                    uiState = TransferHistoryUiState(
                        isLoading = false,
                        allRecords = listOf(sample),
                        records = listOf(sample),
                        sessionFileCounts = mapOf("s1" to 1),
                        totalFilteredBytes = sample.fileSizeBytes,
                        distinctSessionCount = 1
                    ),
                    onFilterSelected = { selectedFilter = it },
                    onClearHistory = {},
                    onDeleteRecord = {},
                    onNavigateBack = {},
                    onNavigateToSettings = { settingsClicked = true }
                )
            }
        }

        composeRule.onNodeWithTag("history_header_title", useUnmergedTree = true).assertTextEquals("سجل النقل")
        composeRule.onNodeWithTag("top_bar_back_button").assertIsDisplayed()
        composeRule.onNodeWithTag("history_settings_button").assertIsDisplayed().performClick()
        assertTrue(settingsClicked)

        composeRule.onNodeWithTag("history_filter_all").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("history_filter_completed").performScrollTo().performClick()
        assertEquals(HistoryFilter.COMPLETED, selectedFilter)
        composeRule.onNodeWithTag("history_filter_active").performScrollTo().performClick()
        assertEquals(HistoryFilter.ACTIVE, selectedFilter)
        composeRule.onNodeWithTag("history_filter_cancelled").performScrollTo().performClick()
        assertEquals(HistoryFilter.CANCELLED, selectedFilter)
        composeRule.onNodeWithTag("history_filter_sent").performScrollTo().performClick()
        assertEquals(HistoryFilter.SENT, selectedFilter)
        composeRule.onNodeWithTag("history_filter_received").performScrollTo().performClick()
        assertEquals(HistoryFilter.RECEIVED, selectedFilter)
    }

    @Test
    fun `completed card shows single success mark and thin bar without speed eta or big 100 percent`() {
        val completed = sampleRecord(
            id = "c1",
            sessionId = "sc1",
            fileName = "vacation.jpg",
            direction = TransferDirection.RECEIVED,
            status = TransferStatus.COMPLETED_VERIFIED,
            peerName = "Galaxy S25",
            localUri = "file:///tmp/vacation.jpg"
        ).copy(averageSpeedBytesPerSec = 15_000_000L)

        composeRule.setContent {
            ShareFlowTheme(appLanguage = AppLanguage.ENGLISH, themeMode = ThemeMode.LIGHT) {
                TransferHistoryContent(
                    uiState = TransferHistoryUiState(
                        isLoading = false,
                        allRecords = listOf(completed),
                        records = listOf(completed),
                        sessionFileCounts = mapOf("sc1" to 1),
                        totalFilteredBytes = completed.fileSizeBytes,
                        distinctSessionCount = 1
                    ),
                    onClearHistory = {},
                    onDeleteRecord = {},
                    onNavigateBack = {}
                )
            }
        }

        composeRule.onNodeWithTag("history_list").performScrollToNode(hasTestTag("history_record_c1"))
        composeRule.onNodeWithTag("history_status_icon_c1", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithTag("history_completed_bar_c1", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithTag("history_record_count_c1", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithTag("history_record_time_c1", useUnmergedTree = true).assertIsDisplayed()
        // Completed record must NOT display live telemetry or big 100%
        composeRule.onNodeWithText("100%", substring = true).assertDoesNotExist()
        composeRule.onNodeWithText("/s", substring = true).assertDoesNotExist()
        composeRule.onNodeWithText("Connected", substring = true).assertDoesNotExist()
    }

    @Test
    fun `active transfer card displays percent speed eta bytes connection state and cancel`() {
        val activeItem = ActiveTransferUiItem(
            sessionId = "tx_live",
            itemId = "it_live",
            displayName = "archive.zip",
            fileName = "archive.zip",
            mimeType = "application/zip",
            fileType = TransferFileType.ARCHIVE,
            direction = TransferDirection.SENT,
            state = TransferState.TRANSFERRING,
            peerDeviceName = "Pixel 9 Pro",
            bytesTransferred = 5_000_000L,
            totalBytes = 10_000_000L,
            progressFraction = 0.5f,
            speedBytesPerSec = 2_500_000L,
            estimatedRemainingSeconds = 2L,
            fileCount = 3,
            completedFileCount = 1,
            isResumable = true,
            errorMessage = null,
            updatedAtEpochMillis = 1_700_000_010_000L,
            isApplicationPackage = false
        )
        var cancelledId: String? = null
        var pausedId: String? = null
        val peer = PeerDevice(
            deviceId = "p1",
            displayName = "Pixel 9 Pro",
            connectionType = ConnectionType.LOCAL_LAN_NSD,
            hostAddress = "192.168.1.5",
            port = 9000
        )

        composeRule.setContent {
            ShareFlowTheme(appLanguage = AppLanguage.ENGLISH, themeMode = ThemeMode.DARK) {
                TransferHistoryContent(
                    uiState = TransferHistoryUiState(
                        isLoading = false,
                        activeTransfers = listOf(activeItem),
                        connectionState = ConnectionState.Connected(peer = peer, sessionId = "tx_live", isEncrypted = true),
                        distinctSessionCount = 1,
                        totalFilteredBytes = activeItem.totalBytes
                    ),
                    onClearHistory = {},
                    onDeleteRecord = {},
                    onCancelActiveTransfer = { cancelledId = it },
                    onPauseActiveTransfer = { pausedId = it },
                    onNavigateBack = {}
                )
            }
        }

        composeRule.onNodeWithTag("history_list").performScrollToNode(hasTestTag("history_active_card_tx_live"))
        composeRule.onNodeWithTag("history_active_percent_tx_live", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithTag("history_active_bytes_tx_live", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithTag("history_active_speed_tx_live", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithTag("history_active_eta_tx_live", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithTag("history_active_connection_tx_live", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithTag("history_active_pause_tx_live").performClick()
        assertEquals("tx_live", pausedId)
        composeRule.onNodeWithTag("history_active_cancel_tx_live").performClick()
        assertEquals("tx_live", cancelledId)
    }

    @Test
    fun `failed and cancelled cards show distinct badges reason retry and details sheet`() {
        val failed = sampleRecord(
            id = "f1",
            sessionId = "sf1",
            fileName = "backup.zip",
            direction = TransferDirection.SENT,
            status = TransferStatus.FAILED,
            peerName = "MatePad",
            localUri = "file:///tmp/backup.zip"
        )
        val cancelled = sampleRecord(
            id = "x1",
            sessionId = "sx1",
            fileName = "video.mp4",
            direction = TransferDirection.RECEIVED,
            status = TransferStatus.CANCELLED,
            peerName = "iPad"
        )
        var retriedId: String? = null
        var deletedId: String? = null

        composeRule.setContent {
            ShareFlowTheme(appLanguage = AppLanguage.ENGLISH, themeMode = ThemeMode.LIGHT) {
                TransferHistoryContent(
                    uiState = TransferHistoryUiState(
                        isLoading = false,
                        allRecords = listOf(failed, cancelled),
                        records = listOf(failed, cancelled),
                        failureReasonsBySessionId = mapOf(
                            "sf1" to "Connection dropped",
                            "sx1" to "Cancelled by user"
                        ),
                        sessionFileCounts = mapOf("sf1" to 1, "sx1" to 1),
                        distinctSessionCount = 2
                    ),
                    onClearHistory = {},
                    onDeleteRecord = { deletedId = it },
                    onRetryFailedSelected = { retriedId = it.firstOrNull()?.id },
                    onNavigateBack = {}
                )
            }
        }

        composeRule.onNodeWithTag("history_list").performScrollToNode(hasTestTag("history_record_f1"))
        composeRule.onNodeWithTag("history_status_badge_f1", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithTag("history_record_reason_f1", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithTag("history_card_retry_f1").performClick()
        assertEquals("f1", retriedId)

        // Tap card to open full details sheet
        composeRule.onNodeWithTag("history_record_f1").performClick()
        composeRule.onNodeWithTag("history_details_sheet").assertIsDisplayed()
        composeRule.onNodeWithTag("history_detail_delete_button").performScrollTo().performClick()
        composeRule.onNodeWithTag("history_confirm_delete_single_button").performClick()
        assertEquals("f1", deletedId)

        // Verify cancelled card distinct badge + reason
        composeRule.onNodeWithTag("history_list").performScrollToNode(hasTestTag("history_record_x1"))
        composeRule.onNodeWithTag("history_status_badge_x1", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithTag("history_record_reason_x1", useUnmergedTree = true).assertIsDisplayed()
    }

    @Test
    fun `search and sort dropdown invoke callbacks`() {
        val r = sampleRecord("r1", "s1", "doc.pdf", TransferDirection.SENT, TransferStatus.COMPLETED_VERIFIED, "Pixel")
        var query = ""
        var sort: HistorySortOrder? = null

        composeRule.setContent {
            ShareFlowTheme(appLanguage = AppLanguage.ENGLISH) {
                TransferHistoryContent(
                    uiState = TransferHistoryUiState(
                        isLoading = false,
                        allRecords = listOf(r),
                        records = listOf(r),
                        distinctSessionCount = 1
                    ),
                    onSearchQueryChange = { query = it },
                    onSortOrderSelected = { sort = it },
                    onClearHistory = {},
                    onDeleteRecord = {}
                )
            }
        }

        composeRule.onNodeWithTag("history_search_input").performTextInput("doc")
        assertEquals("doc", query)

        composeRule.onNodeWithTag("history_list").performScrollToNode(hasTestTag("history_sort_button"))
        composeRule.onNodeWithTag("history_sort_button").performClick()
        composeRule.onNodeWithTag("history_sort_status").performClick()
        assertEquals(HistorySortOrder.STATUS, sort)
    }

    @Test
    fun `viewmodel deduplicates live session when persisted completed record arrives`() = runTest(testDispatcher) {
        val repo = FakeHistoryRepo(emptyList())
        val peer = PeerDevice(
            deviceId = "p1",
            displayName = "Galaxy S25",
            connectionType = ConnectionType.LOCAL_LAN_NSD,
            hostAddress = "192.168.1.10",
            port = 9000
        )
        val liveSessions = MutableStateFlow(
            listOf(
                TransferSession(
                    sessionId = "tx_dup",
                    peer = peer,
                    direction = TransferDirection.SENT,
                    state = TransferState.TRANSFERRING,
                    currentSpeedBytesPerSec = 4_000_000L,
                    estimatedRemainingSeconds = 5L,
                    transferItems = listOf(
                        TransferItem(
                            itemId = "item_1",
                            sessionId = "tx_dup",
                            fileName = "movie.mp4",
                            fileSizeBytes = 20_000_000L,
                            bytesTransferred = 10_000_000L,
                            state = TransferState.TRANSFERRING
                        )
                    )
                )
            )
        )
        val vm = HistoryViewModel(
            repository = repo,
            defaultDispatcher = testDispatcher,
            activeSessionsFlow = liveSessions
        )
        val job = backgroundScope.launch { vm.uiState.collect() }
        advanceUntilIdle()

        assertEquals(1, vm.uiState.value.activeTransfers.size)
        assertEquals(0, vm.uiState.value.records.size)

        // Transition: Room persists COMPLETED_VERIFIED and live session reports COMPLETED
        val completedRecord = sampleRecord(
            id = "rec_dup",
            sessionId = "tx_dup",
            fileName = "movie.mp4",
            direction = TransferDirection.SENT,
            status = TransferStatus.COMPLETED_VERIFIED,
            peerName = "Galaxy S25"
        )
        repo.upsertRecord(completedRecord)
        liveSessions.value = listOf(
            liveSessions.value.first().copy(state = TransferState.COMPLETED)
        )
        advanceUntilIdle()

        assertTrue(vm.uiState.value.activeTransfers.isEmpty())
        assertEquals(1, vm.uiState.value.records.size)
        assertEquals("rec_dup", vm.uiState.value.records.single().id)

        // Simulate app reopen: live sessions empty, persisted record still present once
        val reopenedVm = HistoryViewModel(
            repository = repo,
            defaultDispatcher = testDispatcher,
            activeSessionsFlow = MutableStateFlow(emptyList())
        )
        val reopenJob = backgroundScope.launch { reopenedVm.uiState.collect() }
        advanceUntilIdle()

        assertTrue(reopenedVm.uiState.value.activeTransfers.isEmpty())
        assertEquals(1, reopenedVm.uiState.value.records.size)
        assertFalse(reopenedVm.uiState.value.records.isEmpty())

        // Sort by status orders Failed -> Cancelled -> Completed
        repo.upsertRecord(sampleRecord("r_comp", "sc", "a.txt", TransferDirection.SENT, TransferStatus.COMPLETED_VERIFIED, "P").copy(startedAtEpochMillis = 3000L, completedAtEpochMillis = 3000L))
        repo.upsertRecord(sampleRecord("r_canc", "sx", "b.txt", TransferDirection.SENT, TransferStatus.CANCELLED, "P").copy(startedAtEpochMillis = 2000L, completedAtEpochMillis = 2000L))
        repo.upsertRecord(sampleRecord("r_fail", "sf", "c.txt", TransferDirection.SENT, TransferStatus.FAILED, "P").copy(startedAtEpochMillis = 1000L, completedAtEpochMillis = 1000L))
        reopenedVm.selectSortOrder(HistorySortOrder.STATUS)
        advanceUntilIdle()

        assertEquals(TransferStatus.FAILED, reopenedVm.uiState.value.records.first().status)
        assertEquals(TransferStatus.COMPLETED_VERIFIED, reopenedVm.uiState.value.records.last().status)

        job.cancel()
        reopenJob.cancel()
    }

    private fun sampleRecord(
        id: String,
        sessionId: String,
        fileName: String,
        direction: TransferDirection,
        status: TransferStatus,
        peerName: String,
        localUri: String? = null
    ) = TransferRecord(
        id = id,
        sessionId = sessionId,
        fileName = fileName,
        mimeType = "application/octet-stream",
        fileType = TransferFileType.DOCUMENT,
        fileSizeBytes = 4096L,
        bytesTransferred = if (status == TransferStatus.COMPLETED_VERIFIED) 4096L else 1024L,
        direction = direction,
        status = status,
        peerDeviceId = "peer_$id",
        peerDeviceName = peerName,
        localUri = localUri,
        sha256Checksum = null,
        isChecksumVerified = status == TransferStatus.COMPLETED_VERIFIED,
        startedAtEpochMillis = 1_700_000_000_000L,
        completedAtEpochMillis = 1_700_000_001_000L
    )

    private class FakeHistoryRepo(initial: List<TransferRecord>) : TransferHistoryRepository {
        private val flow = MutableStateFlow(initial)
        override fun observeAllRecords(): Flow<List<TransferRecord>> = flow
        override fun observeRecordsByDirection(direction: TransferDirection): Flow<List<TransferRecord>> =
            MutableStateFlow(flow.value.filter { it.direction == direction })
        override fun observeTotalCount(): Flow<Int> = MutableStateFlow(flow.value.size)
        override suspend fun upsertRecord(record: TransferRecord): AppResult<Unit> {
            flow.value = flow.value.filterNot { it.id == record.id } + record
            return AppResult.Success(Unit)
        }
        override suspend fun deleteRecordById(recordId: String): AppResult<Unit> {
            flow.value = flow.value.filterNot { it.id == recordId }
            return AppResult.Success(Unit)
        }
        override suspend fun clearAllRecords(): AppResult<Unit> {
            flow.value = emptyList()
            return AppResult.Success(Unit)
        }
    }
}
