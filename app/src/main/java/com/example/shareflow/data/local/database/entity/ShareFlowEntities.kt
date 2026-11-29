package com.example.shareflow.data.local.database.entity

import androidx.room.ColumnInfo
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Relation
import com.example.shareflow.domain.model.ConnectionType
import com.example.shareflow.domain.model.DeviceType
import com.example.shareflow.domain.model.LogicalTransferType
import com.example.shareflow.domain.model.PeerDevice
import com.example.shareflow.domain.model.TransferComponentRecord
import com.example.shareflow.domain.model.TransferDirection
import com.example.shareflow.domain.model.TransferFileType
import com.example.shareflow.domain.model.TransferRecord
import com.example.shareflow.domain.model.TransferStatus
import com.example.shareflow.domain.model.VaultItem

@Entity(
    tableName = "transfer_history",
    indices = [
        Index(value = ["started_at_epoch_millis"]),
        Index(value = ["started_at_epoch_millis", "id"]),
        Index(value = ["session_id"]),
        Index(value = ["direction"]),
        Index(value = ["direction", "started_at_epoch_millis"]),
        Index(value = ["direction", "started_at_epoch_millis", "id"]),
        Index(value = ["status", "started_at_epoch_millis"]),
        Index(value = ["status", "started_at_epoch_millis", "id"]),
        Index(value = ["file_type", "started_at_epoch_millis"]),
        Index(value = ["peer_device_id", "started_at_epoch_millis"]),
        Index(value = ["completed_at_epoch_millis"]),
        Index(value = ["file_name"]),
        Index(value = ["package_name"]),
        Index(value = ["logical_group_id"])
    ]
)
data class TransferHistoryEntity(
    @PrimaryKey
    @ColumnInfo(name = "id")
    val id: String,
    @ColumnInfo(name = "session_id")
    val sessionId: String,
    @ColumnInfo(name = "file_name")
    val fileName: String,
    @ColumnInfo(name = "mime_type")
    val mimeType: String,
    @ColumnInfo(name = "file_type")
    val fileType: String,
    @ColumnInfo(name = "file_size_bytes")
    val fileSizeBytes: Long,
    @ColumnInfo(name = "bytes_transferred")
    val bytesTransferred: Long,
    @ColumnInfo(name = "direction")
    val direction: String,
    @ColumnInfo(name = "status")
    val status: String,
    @ColumnInfo(name = "peer_device_id")
    val peerDeviceId: String,
    @ColumnInfo(name = "peer_device_name")
    val peerDeviceName: String,
    @ColumnInfo(name = "local_uri")
    val localUri: String?,
    @ColumnInfo(name = "sha256_checksum")
    val sha256Checksum: String?,
    @ColumnInfo(name = "is_checksum_verified")
    val isChecksumVerified: Boolean,
    @ColumnInfo(name = "started_at_epoch_millis")
    val startedAtEpochMillis: Long,
    @ColumnInfo(name = "completed_at_epoch_millis")
    val completedAtEpochMillis: Long?,
    @ColumnInfo(name = "logical_transfer_type", defaultValue = "'SINGLE_FILE'")
    val logicalTransferType: String = LogicalTransferType.SINGLE_FILE.name,
    @ColumnInfo(name = "logical_group_id")
    val logicalGroupId: String? = null,
    @ColumnInfo(name = "package_name")
    val packageName: String? = null,
    @ColumnInfo(name = "app_name")
    val appName: String? = null,
    @ColumnInfo(name = "version_name")
    val versionName: String? = null,
    @ColumnInfo(name = "version_code")
    val versionCode: Long? = null,
    @ColumnInfo(name = "component_count", defaultValue = "1")
    val componentCount: Int = 1,
    @ColumnInfo(name = "completed_component_count", defaultValue = "1")
    val completedComponentCount: Int = 1,
    @ColumnInfo(name = "icon_cache_path")
    val iconCachePath: String? = null,
    @ColumnInfo(name = "average_speed_bytes_per_sec")
    val averageSpeedBytesPerSec: Long? = null
)

@Entity(
    tableName = "transfer_components",
    foreignKeys = [
        ForeignKey(
            entity = TransferHistoryEntity::class,
            parentColumns = ["id"],
            childColumns = ["parent_transfer_id"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["parent_transfer_id"]),
        Index(value = ["session_id"])
    ]
)
data class TransferComponentEntity(
    @PrimaryKey
    @ColumnInfo(name = "component_id")
    val componentId: String,
    @ColumnInfo(name = "parent_transfer_id")
    val parentTransferId: String,
    @ColumnInfo(name = "session_id")
    val sessionId: String,
    @ColumnInfo(name = "file_name")
    val fileName: String,
    @ColumnInfo(name = "relative_path")
    val relativePath: String,
    @ColumnInfo(name = "file_size_bytes")
    val fileSizeBytes: Long,
    @ColumnInfo(name = "bytes_transferred")
    val bytesTransferred: Long,
    @ColumnInfo(name = "sha256_checksum")
    val sha256Checksum: String?,
    @ColumnInfo(name = "is_checksum_verified")
    val isChecksumVerified: Boolean,
    @ColumnInfo(name = "is_base_apk")
    val isBaseApk: Boolean,
    @ColumnInfo(name = "split_name")
    val splitName: String?,
    @ColumnInfo(name = "local_uri")
    val localUri: String?,
    @ColumnInfo(name = "status")
    val status: String
)

data class TransferHistoryWithComponents(
    @Embedded val history: TransferHistoryEntity,
    @Relation(
        parentColumn = "id",
        entityColumn = "parent_transfer_id"
    )
    val components: List<TransferComponentEntity>
)

@Entity(
    tableName = "trusted_devices",
    indices = [Index(value = ["last_seen_epoch_millis"])]
)
data class TrustedDeviceEntity(
    @PrimaryKey
    @ColumnInfo(name = "device_id")
    val deviceId: String,
    @ColumnInfo(name = "display_name")
    val displayName: String,
    @ColumnInfo(name = "device_type")
    val deviceType: String,
    @ColumnInfo(name = "connection_type")
    val connectionType: String,
    @ColumnInfo(name = "public_key_fingerprint")
    val publicKeyFingerprint: String?,
    @ColumnInfo(name = "last_seen_epoch_millis")
    val lastSeenEpochMillis: Long
)

@Entity(
    tableName = "vault_items",
    indices = [Index(value = ["created_at_epoch_millis"])]
)
data class VaultItemEntity(
    @PrimaryKey
    @ColumnInfo(name = "id")
    val id: String,
    @ColumnInfo(name = "display_name")
    val displayName: String,
    @ColumnInfo(name = "encrypted_file_name")
    val encryptedFileName: String,
    @ColumnInfo(name = "original_mime_type")
    val originalMimeType: String,
    @ColumnInfo(name = "original_size_bytes")
    val originalSizeBytes: Long,
    @ColumnInfo(name = "sha256_checksum")
    val sha256Checksum: String,
    @ColumnInfo(name = "key_alias")
    val keyAlias: String,
    @ColumnInfo(name = "created_at_epoch_millis")
    val createdAtEpochMillis: Long,
    @ColumnInfo(name = "category", defaultValue = "'DOCUMENTS'")
    val category: String = "DOCUMENTS",
    @ColumnInfo(name = "encrypted_metadata_b64", defaultValue = "''")
    val encryptedMetadataB64: String = "",
    @ColumnInfo(name = "metadata_iv_b64", defaultValue = "''")
    val metadataIvB64: String = "",
    @ColumnInfo(name = "wrapped_dek_b64", defaultValue = "''")
    val wrappedDekB64: String = "",
    @ColumnInfo(name = "dek_iv_b64", defaultValue = "''")
    val dekIvB64: String = "",
    @ColumnInfo(name = "file_nonce_prefix_b64", defaultValue = "''")
    val fileNoncePrefixB64: String = "",
    @ColumnInfo(name = "encrypted_size_bytes", defaultValue = "0")
    val encryptedSizeBytes: Long = 0L,
    @ColumnInfo(name = "chunk_count", defaultValue = "0")
    val chunkCount: Int = 0
)

fun TransferComponentEntity.toDomain(): TransferComponentRecord = TransferComponentRecord(
    componentId = componentId,
    parentTransferId = parentTransferId,
    sessionId = sessionId,
    fileName = fileName,
    relativePath = relativePath,
    fileSizeBytes = fileSizeBytes,
    bytesTransferred = bytesTransferred,
    sha256Checksum = sha256Checksum,
    isChecksumVerified = isChecksumVerified,
    isBaseApk = isBaseApk,
    splitName = splitName,
    localUri = localUri,
    status = runCatching { TransferStatus.valueOf(status) }.getOrDefault(TransferStatus.FAILED)
)

fun TransferComponentRecord.toEntity(): TransferComponentEntity = TransferComponentEntity(
    componentId = componentId,
    parentTransferId = parentTransferId,
    sessionId = sessionId,
    fileName = fileName,
    relativePath = relativePath,
    fileSizeBytes = fileSizeBytes,
    bytesTransferred = bytesTransferred,
    sha256Checksum = sha256Checksum,
    isChecksumVerified = isChecksumVerified,
    isBaseApk = isBaseApk,
    splitName = splitName,
    localUri = localUri,
    status = status.name
)

fun TransferHistoryEntity.toDomain(
    components: List<TransferComponentRecord> = emptyList()
): TransferRecord = TransferRecord(
    id = id,
    sessionId = sessionId,
    fileName = fileName,
    mimeType = mimeType,
    fileType = runCatching { TransferFileType.valueOf(fileType) }.getOrDefault(TransferFileType.OTHER),
    fileSizeBytes = fileSizeBytes,
    bytesTransferred = bytesTransferred,
    direction = runCatching { TransferDirection.valueOf(direction) }.getOrDefault(TransferDirection.RECEIVED),
    status = runCatching { TransferStatus.valueOf(status) }.getOrDefault(TransferStatus.FAILED),
    peerDeviceId = peerDeviceId,
    peerDeviceName = peerDeviceName,
    localUri = localUri,
    sha256Checksum = sha256Checksum,
    isChecksumVerified = isChecksumVerified,
    startedAtEpochMillis = startedAtEpochMillis,
    completedAtEpochMillis = completedAtEpochMillis,
    logicalTransferType = runCatching { LogicalTransferType.valueOf(logicalTransferType) }
        .getOrDefault(LogicalTransferType.SINGLE_FILE),
    logicalGroupId = logicalGroupId,
    packageName = packageName,
    appName = appName,
    versionName = versionName,
    versionCode = versionCode,
    componentCount = componentCount.coerceAtLeast(1),
    completedComponentCount = completedComponentCount.coerceAtLeast(0),
    iconCachePath = iconCachePath,
    averageSpeedBytesPerSec = averageSpeedBytesPerSec,
    components = components
)

fun TransferHistoryWithComponents.toDomain(): TransferRecord =
    history.toDomain(components = components.map { it.toDomain() }.sortedWith(compareByDescending<TransferComponentRecord> { it.isBaseApk }.thenBy { it.fileName }))

fun TransferRecord.toEntity(): TransferHistoryEntity = TransferHistoryEntity(
    id = id,
    sessionId = sessionId,
    fileName = fileName,
    mimeType = mimeType,
    fileType = fileType.name,
    fileSizeBytes = fileSizeBytes,
    bytesTransferred = bytesTransferred,
    direction = direction.name,
    status = status.name,
    peerDeviceId = peerDeviceId,
    peerDeviceName = peerDeviceName,
    localUri = localUri,
    sha256Checksum = sha256Checksum,
    isChecksumVerified = isChecksumVerified,
    startedAtEpochMillis = startedAtEpochMillis,
    completedAtEpochMillis = completedAtEpochMillis,
    logicalTransferType = logicalTransferType.name,
    logicalGroupId = logicalGroupId,
    packageName = packageName,
    appName = appName,
    versionName = versionName,
    versionCode = versionCode,
    componentCount = componentCount.coerceAtLeast(1),
    completedComponentCount = completedComponentCount.coerceAtLeast(0),
    iconCachePath = iconCachePath,
    averageSpeedBytesPerSec = averageSpeedBytesPerSec
)

fun TrustedDeviceEntity.toDomain(): PeerDevice = PeerDevice(
    deviceId = deviceId,
    displayName = displayName,
    deviceType = runCatching { DeviceType.valueOf(deviceType) }.getOrDefault(DeviceType.UNKNOWN),
    connectionType = runCatching { ConnectionType.valueOf(connectionType) }.getOrDefault(ConnectionType.WIFI_DIRECT),
    publicKeyFingerprint = publicKeyFingerprint,
    isTrusted = true,
    lastSeenEpochMillis = lastSeenEpochMillis
)

fun PeerDevice.toTrustedEntity(): TrustedDeviceEntity = TrustedDeviceEntity(
    deviceId = deviceId,
    displayName = displayName,
    deviceType = deviceType.name,
    connectionType = connectionType.name,
    publicKeyFingerprint = publicKeyFingerprint,
    lastSeenEpochMillis = lastSeenEpochMillis
)

fun VaultItemEntity.toDomain(): VaultItem = VaultItem(
    id = id,
    displayName = displayName,
    encryptedFileName = encryptedFileName,
    originalMimeType = originalMimeType,
    originalSizeBytes = originalSizeBytes,
    sha256Checksum = sha256Checksum,
    keyAlias = keyAlias,
    createdAtEpochMillis = createdAtEpochMillis
)

fun VaultItem.toEntity(): VaultItemEntity = VaultItemEntity(
    id = id,
    displayName = displayName,
    encryptedFileName = encryptedFileName,
    originalMimeType = originalMimeType,
    originalSizeBytes = originalSizeBytes,
    sha256Checksum = sha256Checksum,
    keyAlias = keyAlias,
    createdAtEpochMillis = createdAtEpochMillis
)
