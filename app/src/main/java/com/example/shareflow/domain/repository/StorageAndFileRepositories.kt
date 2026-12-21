package com.example.shareflow.domain.repository

import android.content.Intent
import android.graphics.drawable.Drawable
import androidx.paging.PagingSource
import com.example.shareflow.core.common.AppResult
import com.example.shareflow.domain.model.AllFilesAccessStatus
import com.example.shareflow.domain.model.ExtractedApkArtifact
import com.example.shareflow.domain.model.FileCategory
import com.example.shareflow.domain.model.FileOperationResult
import com.example.shareflow.domain.model.FileSortSpec
import com.example.shareflow.domain.model.GrantedDirectory
import com.example.shareflow.domain.model.InstalledAppInfo
import com.example.shareflow.domain.model.LocalFileEntry
import com.example.shareflow.domain.model.ReceivedApkInfo
import com.example.shareflow.domain.model.ShareableAppInfo
import com.example.shareflow.domain.model.SharedStorageIndexState
import com.example.shareflow.domain.model.StorageCategoryUsage
import com.example.shareflow.domain.model.StorageSummary
import java.io.File
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf

/**
 * Contract for SAF + MediaStore compliant local file management.
 * Operates strictly on Android content URIs without assuming unrestricted filesystem access.
 */
interface FileManagerRepository {
    /** Emits a signal whenever MediaStore collections, received files, or persisted SAF permissions change. */
    fun observeStorageChanges(): Flow<Unit>

    /** Signals observers (Files Hub, Media Center) that new received files were saved to disk/MediaStore. */
    fun notifyStorageChanged() {}

    /** Emits persisted user-granted SAF directories with current accessibility & write status. */
    fun observeGrantedDirectories(): Flow<List<GrantedDirectory>>

    /** Persists read/write URI permission for a user-selected SAF directory tree. */
    suspend fun registerGrantedDirectory(treeUriString: String): AppResult<GrantedDirectory>

    /** Releases a previously persisted SAF directory tree permission. */
    suspend fun releaseGrantedDirectory(treeUriString: String): AppResult<Unit>

    /** Returns the latest warm in-memory media/file index without I/O when still fresh, or null. */
    fun getCachedMediaSnapshot(): List<LocalFileEntry>? = null

    /** Scans accessible MediaStore items (Images, Video, Audio, Downloads) without broad permissions. */
    suspend fun scanAccessibleMedia(): AppResult<List<LocalFileEntry>>

    /** Lists children of a SAF tree or nested subfolder URI. */
    suspend fun listDirectory(treeUriString: String): AppResult<List<LocalFileEntry>>

    /** Inspects metadata and capabilities of a single content URI. */
    suspend fun inspectFile(documentUriString: String): AppResult<LocalFileEntry>

    /** Queries all accessible files (MediaStore + persisted SAF roots) matching [category]. */
    suspend fun queryByCategory(category: FileCategory): AppResult<List<LocalFileEntry>>

    /** Creates a subfolder inside a writable SAF directory. */
    suspend fun createFolder(parentDirectoryUriString: String, folderName: String): AppResult<LocalFileEntry>

    /** Renames a file or folder where permitted by its provider. */
    suspend fun renameFile(documentUriString: String, newName: String): AppResult<LocalFileEntry>

    /** Streams copies of [sourceUris] into [targetDirectoryUriString] in fixed-size chunks. */
    suspend fun copyFiles(
        sourceUris: List<String>,
        targetDirectoryUriString: String
    ): AppResult<FileOperationResult>

    /** Moves [sourceUris] into [targetDirectoryUriString], never deleting source unless copy/move succeeds. */
    suspend fun moveFiles(
        sourceUris: List<String>,
        targetDirectoryUriString: String
    ): AppResult<FileOperationResult>

    /** Deletes [documentUris] where permitted by the provider, returning per-item results. */
    suspend fun deleteFiles(documentUris: List<String>): AppResult<FileOperationResult>

    /** Reads at most [maxBytes] of a text document safely without loading large files into RAM. */
    suspend fun readTextPreview(documentUriString: String, maxBytes: Int = 16 * 1024): AppResult<String>

    /** Streams a content URI through SHA-256 verification without buffering whole file in memory. */
    suspend fun computeSha256(documentUriString: String): AppResult<String>

    /** Emits current Android 11+ shared-storage permission & incremental indexing state. */
    fun observeSharedStorageState(): Flow<SharedStorageIndexState> = flowOf(
        SharedStorageIndexState(permissionStatus = AllFilesAccessStatus.NOT_APPLICABLE_LEGACY)
    )

    /** Snapshot of the current shared-storage index state. */
    fun getSharedStorageState(): SharedStorageIndexState =
        SharedStorageIndexState(permissionStatus = AllFilesAccessStatus.NOT_APPLICABLE_LEGACY)

    /** Triggers an incremental (or full) shared-storage index pass when All Files Access is granted. */
    suspend fun syncSharedStorage(forceFullRescan: Boolean = false): AppResult<SharedStorageIndexState> =
        AppResult.Success(getSharedStorageState())

    /**
     * Rechecks `Environment.isExternalStorageManager()` (for instance on `ON_RESUME`):
     * triggers automatic scan if newly granted or purges index gracefully if revoked.
     */
    suspend fun recheckAllFilesAccessAndSync(forceRescan: Boolean = false): Boolean = false

    /** Returns shared-storage root paths (`file://` URIs) currently accessible without SAF folder selection. */
    fun getSharedStorageRootUris(): List<String> = emptyList()

    /**
     * Returns an SQL-backed Paging 3 [PagingSource] over the persisted shared-storage index when
     * broad access is active, or null to fall back cleanly to in-memory/SAF paging.
     */
    fun createIndexedPagingSource(
        category: FileCategory?,
        searchQuery: String,
        sortSpec: FileSortSpec
    ): PagingSource<Int, LocalFileEntry>? = null

    /**
     * Immediately reads previously indexed entries from Room without triggering any filesystem scan.
     */
    suspend fun loadPersistedIndexSnapshot(): List<LocalFileEntry> = emptyList()

    /**
     * Hydrates persistent per-volume indexing checkpoints from Room so restarts never repeat full scans.
     */
    suspend fun hydratePersistentIndex(): SharedStorageIndexState = getSharedStorageState()

    /**
     * Runs a single-flight background incremental sync across mounted volumes (Shared Storage or
     * MediaStore generation-based delta tracking). Returns true only when indexed rows or permissions changed.
     */
    suspend fun syncIncrementalInBackground(forceFullRescan: Boolean = false): Boolean = false

    /**
     * Computes aggregated category counts and sizes directly from the persistent database index
     * using SQL GROUP BY when broad access is active.
     */
    suspend fun queryIndexedCategorySummary(): Map<FileCategory, StorageCategoryUsage>? = null
}

/**
 * Contract for inspecting device storage usage without broad invasive permissions.
 */
interface StorageAnalyzerRepository {
    fun observeStorageSummary(): Flow<AppResult<StorageSummary>>
    suspend fun refreshStorageSummary(): AppResult<StorageSummary>
}

/**
 * Contract for discovering accessible installed apps, extracting public APK installation files,
 * verifying received APKs, and preparing Android system installation handoff intents.
 */
interface AppSharingRepository {
    suspend fun listShareableApps(includeSystemApps: Boolean = false): AppResult<List<InstalledAppInfo>>

    /** Discovers real installed applications visible under Android package visibility rules. */
    suspend fun discoverInstalledApps(includeSystemApps: Boolean = false): AppResult<List<ShareableAppInfo>>

    /** Loads the application's launcher/icon drawable via Android PackageManager, or null if unavailable. */
    fun loadAppIcon(packageName: String): Drawable?

    /**
     * Streams public APK file(s) for the selected apps into ShareFlow's scoped export cache with
     * verified SHA-256 digests. Never accesses private application data, databases, or credentials.
     */
    suspend fun extractApksForSharing(apps: List<ShareableAppInfo>): AppResult<List<ExtractedApkArtifact>>

    /** Observes received APK files with real on-disk existence, SHA-256, and APK archive verification. */
    fun observeReceivedApks(): Flow<List<ReceivedApkInfo>>

    /** Performs immediate real on-disk SHA-256 and Android APK archive verification on [apkFile]. */
    suspend fun verifyReceivedApk(
        apkFile: File,
        expectedSha256: String?,
        recordId: String? = null,
        peerDeviceName: String? = null,
        receivedAtEpochMillis: Long = apkFile.lastModified()
    ): ReceivedApkInfo

    /**
     * Builds a scoped [androidx.core.content.FileProvider] `Intent.ACTION_VIEW` for Android's
     * system package installer after re-verifying file boundaries, SHA-256, and APK archive validity.
     * Never silently installs or bypasses Android installation security.
     */
    suspend fun createSystemInstallIntent(
        apkFile: File,
        expectedSha256: String? = null
    ): AppResult<Intent>
}
