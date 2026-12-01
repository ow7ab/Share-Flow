package com.example.shareflow.core.di

import android.content.Context
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.example.shareflow.core.common.Clock
import com.example.shareflow.core.common.DefaultDispatcherProvider
import com.example.shareflow.core.common.DispatcherProvider
import com.example.shareflow.core.common.SystemClock
import com.example.shareflow.core.performance.DevicePerformanceClassifier
import com.example.shareflow.core.performance.DevicePerformanceProfile
import com.example.shareflow.core.performance.DevicePerformanceTier
import com.example.shareflow.core.permissions.PermissionManager
import com.example.shareflow.core.security.AndroidKeystoreCipher
import com.example.shareflow.core.security.ChecksumVerifier
import com.example.shareflow.core.security.KeystoreCipher
import com.example.shareflow.core.security.Sha256ChecksumVerifier
import com.example.shareflow.data.apps.ApkMetadataExtractor
import com.example.shareflow.data.apps.ApplicationInstallationManager
import com.example.shareflow.data.files.ReceivedMediaStorePublisher
import com.example.shareflow.data.update.AndroidApkPackageSecurityInspector
import com.example.shareflow.data.update.CloudUpdateManager
import com.example.shareflow.data.update.DataStoreUpdatePreferencesStore
import com.example.shareflow.data.update.InstalledAppVersionInfo
import com.example.shareflow.data.update.InstalledAppVersionResolver
import com.example.shareflow.data.update.OkHttpCloudUpdateHttpClient
import com.example.shareflow.data.update.UpdateManager
import com.example.shareflow.data.update.UpdatePreferencesStore
import com.example.shareflow.data.update.fcm.AppForegroundTracker
import com.example.shareflow.data.update.fcm.FcmUpdateTopicCoordinator
import com.example.shareflow.data.update.fcm.FirebaseFcmTopicBackend
import com.example.shareflow.data.update.fcm.ShareFlowUpdateNotificationManager
import com.example.shareflow.data.update.shareFlowUpdatePreferencesDataStore
import com.example.shareflow.data.local.database.ShareFlowDatabase
import com.example.shareflow.data.local.preferences.StartupAppearanceCache
import com.example.shareflow.data.local.preferences.shareFlowSettingsDataStore
import com.example.shareflow.data.repository.AndroidAppSharingRepository
import com.example.shareflow.data.repository.AndroidFileManagerRepository
import com.example.shareflow.data.repository.AndroidStorageAnalyzerRepository
import com.example.shareflow.data.repository.ConnectionRepositoryImpl
import com.example.shareflow.data.repository.DeviceDiscoveryRepositoryImpl
import com.example.shareflow.data.repository.SettingsRepositoryImpl
import com.example.shareflow.data.repository.TransferHistoryRepositoryImpl
import com.example.shareflow.data.repository.TransferRepositoryImpl
import com.example.shareflow.data.repository.TrustedDeviceRepositoryImpl
import com.example.shareflow.data.repository.VaultRepositoryImpl
import com.example.shareflow.domain.model.ConnectionType
import com.example.shareflow.domain.repository.AppSharingRepository
import com.example.shareflow.domain.repository.ConnectionRepository
import com.example.shareflow.domain.repository.DeviceDiscoveryRepository
import com.example.shareflow.domain.repository.FileManagerRepository
import com.example.shareflow.domain.repository.SettingsRepository
import com.example.shareflow.domain.repository.StorageAnalyzerRepository
import com.example.shareflow.domain.repository.TransferHistoryRepository
import com.example.shareflow.domain.repository.TransferRepository
import com.example.shareflow.domain.repository.TrustedDeviceRepository
import com.example.shareflow.domain.repository.VaultRepository
import com.example.shareflow.network.LocalSessionController
import com.example.shareflow.network.coordinator.ConnectionCoordinator
import com.example.shareflow.network.coordinator.DefaultConnectionCoordinator
import com.example.shareflow.network.coordinator.SmartConnectionCoordinator
import com.example.shareflow.network.coordinator.UnifiedConnectionManager
import com.example.shareflow.network.discovery.AndroidSessionServiceDiscovery
import com.example.shareflow.network.discovery.SessionServiceDiscovery
import com.example.shareflow.network.qr.SmartQrPairingProtocol
import com.example.shareflow.network.security.AndroidDeviceIdentityManager
import com.example.shareflow.network.security.DeviceIdentityManager
import com.example.shareflow.network.security.PairingTokenManager
import com.example.shareflow.network.security.ReplayProtectionCache
import com.example.shareflow.network.strategy.ExistingLocalWiFiStrategy
import com.example.shareflow.network.strategy.LocalHotspotStrategy
import com.example.shareflow.network.strategy.LocalNetworkStrategy
import com.example.shareflow.network.strategy.LocalOnlyHotspotStrategy
import com.example.shareflow.network.strategy.NetworkPermissionHelper
import com.example.shareflow.network.strategy.WiFiDirectStrategy
import com.example.shareflow.network.strategy.WiFiNetworkSpecifierStrategy
import com.example.shareflow.network.transfer.AndroidTransferDataSource
import com.example.shareflow.network.transfer.ChunkProcessor
import com.example.shareflow.network.transfer.StatFsStorageSpaceChecker
import com.example.shareflow.network.transfer.TransferDataSource
import com.example.shareflow.network.transfer.TransferManager
import com.example.shareflow.network.transfer.TransferQueue
import com.example.shareflow.network.transfer.TransferReceiver
import com.example.shareflow.network.transfer.TransferRecoveryManager
import com.example.shareflow.network.transfer.TransferScheduler
import com.example.shareflow.media.MediaCenterRepository
import com.example.shareflow.media.music.MusicPlaybackController
import com.example.shareflow.network.transfer.TransferSender
import com.example.shareflow.network.transfer.TransferVerifier
import com.example.shareflow.migration.ContactsMigrationExporter
import com.example.shareflow.utilities.DuplicateFileFinderEngine
import com.example.shareflow.utilities.UtilitiesRepository
import com.example.shareflow.utilities.ZipArchiveEngine
import com.example.shareflow.vault.AndroidVaultKeystoreProvider
import com.example.shareflow.vault.VaultCryptoEngine
import com.example.shareflow.vault.VaultKeystoreProvider
import com.example.shareflow.vault.VaultManager

/**
 * Constructor-injected Dependency Injection graph for ShareFlow.
 * Allows swapping implementations cleanly in unit and Robolectric tests.
 */
interface AppContainer {
    val dispatchers: DispatcherProvider
    val clock: Clock
    val keystoreCipher: KeystoreCipher
    val checksumVerifier: ChecksumVerifier
    val database: ShareFlowDatabase
    val settingsRepository: SettingsRepository
    val transferHistoryRepository: TransferHistoryRepository
    val transferRepository: TransferRepository
    val trustedDeviceRepository: TrustedDeviceRepository
    val vaultRepository: VaultRepository
    val storageAnalyzerRepository: StorageAnalyzerRepository
    val fileManagerRepository: FileManagerRepository
    val appSharingRepository: AppSharingRepository
    val localSessionController: LocalSessionController
    val networkPermissionHelper: NetworkPermissionHelper
    val permissionManager: PermissionManager
    val applicationInstallationManager: ApplicationInstallationManager
    val deviceIdentityManager: DeviceIdentityManager
    val connectionCoordinator: ConnectionCoordinator
    val smartQrPairingProtocol: SmartQrPairingProtocol
    val localOnlyHotspotStrategy: LocalOnlyHotspotStrategy
    val wifiNetworkSpecifierStrategy: WiFiNetworkSpecifierStrategy
    val existingLocalWiFiStrategy: ExistingLocalWiFiStrategy
    val sessionServiceDiscovery: SessionServiceDiscovery
    val smartConnectionCoordinator: SmartConnectionCoordinator
    val unifiedConnectionManager: UnifiedConnectionManager
    val deviceDiscoveryRepository: DeviceDiscoveryRepository
    val connectionRepository: ConnectionRepository
    val transferDataSource: TransferDataSource
    val chunkProcessor: ChunkProcessor
    val transferVerifier: TransferVerifier
    val transferRecoveryManager: TransferRecoveryManager
    val transferManager: TransferManager
    val mediaCenterRepository: MediaCenterRepository
    val musicPlaybackController: MusicPlaybackController
    val vaultCryptoEngine: VaultCryptoEngine
    val vaultKeystoreProvider: VaultKeystoreProvider
    val vaultManager: VaultManager
    val duplicateFileFinderEngine: DuplicateFileFinderEngine
    val zipArchiveEngine: ZipArchiveEngine
    val utilitiesRepository: UtilitiesRepository
    val contactsMigrationExporter: ContactsMigrationExporter
    val updatePreferencesStore: UpdatePreferencesStore
    val appForegroundTracker: AppForegroundTracker
    val cloudUpdateManager: CloudUpdateManager
    val updateManager: UpdateManager
    val fcmUpdateTopicCoordinator: FcmUpdateTopicCoordinator
    val updateNotificationManager: ShareFlowUpdateNotificationManager

    /** Hardware-metric runtime device tier used to tune caching, pagination, and GPU effects. */
    val devicePerformanceProfile: DevicePerformanceProfile
        get() = DevicePerformanceProfile.defaultBalanced()

    /** Optional APK metadata & icon extraction service for installed and external APK transfers. */
    val apkMetadataExtractor: ApkMetadataExtractor?
        get() = null

    /** True only after [vaultManager] has been accessed, preventing eager DB/Keystore init on app launch. */
    val isVaultInitialized: Boolean
        get() = true

    /** True only after [smartConnectionCoordinator] has been accessed, avoiding unnecessary startup work. */
    val isSmartCoordinatorInitialized: Boolean
        get() = true

    /** True only after [database] has been accessed lazily. */
    val isDatabaseInitialized: Boolean
        get() = true

    /** True only after [updateManager] has been accessed lazily. */
    val isUpdateManagerInitialized: Boolean
        get() = true

    /** True only after [cloudUpdateManager] has been accessed lazily. */
    val isCloudUpdateInitialized: Boolean
        get() = true

    /**
     * Releases any lazily initialized coordinators, sockets, database handles, executors,
     * and background scopes owned by this container. Safe to call in tests or teardown.
     */
    fun shutdown() = Unit
}

class DefaultAppContainer(context: Context) : AppContainer {
    private val appContext = context.applicationContext

    override val dispatchers: DispatcherProvider = DefaultDispatcherProvider()
    override val clock: Clock = SystemClock()
    override val keystoreCipher: KeystoreCipher = AndroidKeystoreCipher()
    override val checksumVerifier: ChecksumVerifier = Sha256ChecksumVerifier()

    override val devicePerformanceProfile: DevicePerformanceProfile by lazy {
        DevicePerformanceClassifier.fromContext(appContext)
    }

    private val databaseLazy = lazy {
        ShareFlowDatabase.create(appContext)
    }

    override val database: ShareFlowDatabase by databaseLazy

    override val isDatabaseInitialized: Boolean
        get() = databaseLazy.isInitialized()

    private val startupAppearanceCache: StartupAppearanceCache by lazy {
        StartupAppearanceCache(appContext)
    }

    override val settingsRepository: SettingsRepository by lazy {
        SettingsRepositoryImpl(
            dataStore = appContext.shareFlowSettingsDataStore,
            dispatchers = dispatchers,
            appearanceCache = startupAppearanceCache,
            dataStoreFileExists = {
                java.io.File(appContext.filesDir, "datastore/shareflow_settings.preferences_pb").exists()
            }
        )
    }

    override val transferHistoryRepository: TransferHistoryRepository by lazy {
        TransferHistoryRepositoryImpl(
            dao = database.transferHistoryDao(),
            dispatchers = dispatchers
        )
    }

    override val transferRepository: TransferRepository by lazy {
        TransferRepositoryImpl(
            dao = database.transferSessionDao(),
            dispatchers = dispatchers
        )
    }

    override val trustedDeviceRepository: TrustedDeviceRepository by lazy {
        TrustedDeviceRepositoryImpl(
            dao = database.trustedDeviceDao(),
            dispatchers = dispatchers
        )
    }

    override val vaultRepository: VaultRepository by lazy {
        VaultRepositoryImpl(
            dao = database.vaultItemDao(),
            dispatchers = dispatchers
        )
    }

    override val storageAnalyzerRepository: StorageAnalyzerRepository by lazy {
        AndroidStorageAnalyzerRepository(dispatchers = dispatchers)
    }

    override val fileManagerRepository: FileManagerRepository by lazy {
        AndroidFileManagerRepository(
            context = appContext,
            checksumVerifier = checksumVerifier,
            dispatchers = dispatchers
        )
    }

    override val apkMetadataExtractor: ApkMetadataExtractor by lazy {
        ApkMetadataExtractor(context = appContext)
    }

    override val appSharingRepository: AppSharingRepository by lazy {
        AndroidAppSharingRepository(
            context = appContext,
            transferHistoryRepository = transferHistoryRepository,
            checksumVerifier = checksumVerifier,
            apkMetadataExtractor = apkMetadataExtractor,
            ioDispatcher = dispatchers.io
        )
    }

    private val localSessionControllerLazy = lazy {
        LocalSessionController(
            context = appContext,
            dispatchers = dispatchers
        )
    }

    override val localSessionController: LocalSessionController by localSessionControllerLazy

    override val networkPermissionHelper: NetworkPermissionHelper by lazy {
        NetworkPermissionHelper(context = appContext)
    }

    override val deviceIdentityManager: DeviceIdentityManager by lazy {
        AndroidDeviceIdentityManager()
    }

    private val wifiDirectStrategyInstance: WiFiDirectStrategy by lazy {
        WiFiDirectStrategy(
            context = appContext,
            permissionHelper = networkPermissionHelper,
            clock = clock
        )
    }

    private val defaultConnectionCoordinatorLazy = lazy {
        val strategies = mapOf(
            ConnectionType.WIFI_DIRECT to wifiDirectStrategyInstance,
            ConnectionType.LOCAL_LAN_NSD to LocalNetworkStrategy(
                context = appContext,
                permissionHelper = networkPermissionHelper,
                clock = clock
            ),
            ConnectionType.HOTSPOT to LocalHotspotStrategy(
                context = appContext,
                permissionHelper = networkPermissionHelper
            )
        )
        DefaultConnectionCoordinator(
            strategies = strategies,
            identityManager = deviceIdentityManager,
            pairingTokenManager = PairingTokenManager(clock = clock),
            replayProtectionCache = ReplayProtectionCache(clock = clock),
            trustedDeviceRepository = trustedDeviceRepository,
            settingsRepository = settingsRepository,
            dispatchers = dispatchers,
            clock = clock
        )
    }

    private val defaultConnectionCoordinator: DefaultConnectionCoordinator by defaultConnectionCoordinatorLazy

    override val connectionCoordinator: ConnectionCoordinator
        get() = defaultConnectionCoordinator

    override val smartQrPairingProtocol: SmartQrPairingProtocol by lazy {
        SmartQrPairingProtocol(
            identityManager = deviceIdentityManager,
            clock = clock
        )
    }

    override val localOnlyHotspotStrategy: LocalOnlyHotspotStrategy by lazy {
        LocalOnlyHotspotStrategy(
            context = appContext,
            permissionHelper = networkPermissionHelper,
            clock = clock
        )
    }

    private val wifiNetworkSpecifierStrategyLazy = lazy {
        WiFiNetworkSpecifierStrategy(
            context = appContext,
            permissionHelper = networkPermissionHelper
        )
    }

    override val wifiNetworkSpecifierStrategy: WiFiNetworkSpecifierStrategy by wifiNetworkSpecifierStrategyLazy

    override val existingLocalWiFiStrategy: ExistingLocalWiFiStrategy by lazy {
        ExistingLocalWiFiStrategy(
            context = appContext,
            permissionHelper = networkPermissionHelper
        )
    }

    override val sessionServiceDiscovery: SessionServiceDiscovery by lazy {
        AndroidSessionServiceDiscovery(
            context = appContext,
            senderWifiConnector = wifiNetworkSpecifierStrategy,
            dispatchers = dispatchers
        )
    }

    private val smartConnectionCoordinatorLazy = lazy {
        SmartConnectionCoordinator(
            baseCoordinator = defaultConnectionCoordinator,
            receiverHotspotController = localOnlyHotspotStrategy,
            senderWifiConnector = wifiNetworkSpecifierStrategy,
            existingWifiProvider = existingLocalWiFiStrategy,
            wifiDirectStrategy = wifiDirectStrategyInstance,
            sessionDiscovery = sessionServiceDiscovery,
            qrProtocol = smartQrPairingProtocol,
            permissionHelper = networkPermissionHelper,
            dispatchers = dispatchers,
            clock = clock
        )
    }

    override val smartConnectionCoordinator: SmartConnectionCoordinator by smartConnectionCoordinatorLazy

    override val isSmartCoordinatorInitialized: Boolean
        get() = smartConnectionCoordinatorLazy.isInitialized()

    override val deviceDiscoveryRepository: DeviceDiscoveryRepository by lazy {
        DeviceDiscoveryRepositoryImpl(coordinator = connectionCoordinator)
    }

    override val connectionRepository: ConnectionRepository by lazy {
        ConnectionRepositoryImpl(coordinator = connectionCoordinator)
    }

    override val transferDataSource: TransferDataSource by lazy {
        AndroidTransferDataSource(context = appContext)
    }

    override val chunkProcessor: ChunkProcessor by lazy {
        ChunkProcessor(
            dataSource = transferDataSource,
            storageSpaceChecker = StatFsStorageSpaceChecker()
        )
    }

    override val transferVerifier: TransferVerifier by lazy {
        TransferVerifier(
            checksumVerifier = checksumVerifier,
            dataSource = transferDataSource
        )
    }

    override val transferRecoveryManager: TransferRecoveryManager by lazy {
        TransferRecoveryManager(
            transferRepository = transferRepository,
            dataSource = transferDataSource,
            verifier = transferVerifier,
            chunkProcessor = chunkProcessor,
            clock = clock
        )
    }

    override val permissionManager: PermissionManager by lazy {
        PermissionManager(
            context = appContext,
            networkPermissionHelper = networkPermissionHelper
        )
    }

    override val applicationInstallationManager: ApplicationInstallationManager by lazy {
        ApplicationInstallationManager(
            context = appContext,
            checksumVerifier = checksumVerifier,
            permissionManager = permissionManager
        )
    }

    private val transferManagerLazy = lazy {
        TransferManager(
            connectionCoordinator = connectionCoordinator,
            transferRepository = transferRepository,
            transferQueue = TransferQueue(),
            transferScheduler = TransferScheduler(
                dispatchers = dispatchers,
                maxConcurrentTransfers = com.example.shareflow.domain.model.AppSettings.DEFAULT_CONCURRENT_TRANSFERS
            ),
            transferSender = TransferSender(
                chunkProcessor = chunkProcessor,
                verifier = transferVerifier,
                transferRepository = transferRepository,
                clock = clock,
                apkMetadataExtractor = apkMetadataExtractor
            ),
            transferReceiver = TransferReceiver(
                chunkProcessor = chunkProcessor,
                verifier = transferVerifier,
                recoveryManager = transferRecoveryManager,
                transferRepository = transferRepository,
                clock = clock,
                receivedFilePublisher = ReceivedMediaStorePublisher(appContext),
                onFilePublished = { fileManagerRepository.notifyStorageChanged() },
                apkMetadataExtractor = apkMetadataExtractor
            ),
            recoveryManager = transferRecoveryManager,
            destinationRootProvider = { ChunkProcessor.defaultReceiveRoot(appContext) },
            dispatchers = dispatchers,
            clock = clock,
            requireExplicitOfferApproval = true,
            chunkProcessor = chunkProcessor,
            apkMetadataExtractor = apkMetadataExtractor,
            isLowRamDevice = devicePerformanceProfile.tier == DevicePerformanceTier.LOW,
            onActiveTransferPresenceChanged = { hasActiveTransfer ->
                if (hasActiveTransfer) {
                    com.example.shareflow.network.transfer.TransferForegroundService.startOrSync(appContext)
                } else {
                    com.example.shareflow.network.transfer.TransferForegroundService.stop(appContext)
                }
            }
        )
    }

    override val transferManager: TransferManager by transferManagerLazy

    override val unifiedConnectionManager: UnifiedConnectionManager by lazy {
        UnifiedConnectionManager(
            smartCoordinator = smartConnectionCoordinator,
            connectionRepository = connectionRepository,
            discoveryRepository = deviceDiscoveryRepository,
            transferManager = transferManager,
            permissionManager = permissionManager
        )
    }

    override val mediaCenterRepository: MediaCenterRepository by lazy {
        MediaCenterRepository(
            context = appContext,
            fileManagerRepository = fileManagerRepository,
            mediaPlaybackDao = database.mediaPlaybackDao(),
            musicPlaylistDao = database.musicPlaylistDao(),
            dispatchers = dispatchers,
            clock = clock
        )
    }

    private val musicPlaybackControllerLazy = lazy {
        MusicPlaybackController(
            context = appContext,
            mediaCenterRepository = mediaCenterRepository,
            dispatchers = dispatchers
        )
    }

    override val musicPlaybackController: MusicPlaybackController by musicPlaybackControllerLazy

    override val vaultCryptoEngine: VaultCryptoEngine by lazy {
        VaultCryptoEngine()
    }

    override val vaultKeystoreProvider: VaultKeystoreProvider by lazy {
        AndroidVaultKeystoreProvider()
    }

    private val vaultManagerLazy = lazy {
        VaultManager(
            context = appContext,
            vaultConfigDao = database.vaultConfigDao(),
            vaultItemDao = database.vaultItemDao(),
            cryptoEngine = vaultCryptoEngine,
            keystoreProvider = vaultKeystoreProvider,
            dispatchers = dispatchers,
            clock = clock
        )
    }

    override val vaultManager: VaultManager by vaultManagerLazy

    override val isVaultInitialized: Boolean
        get() = vaultManagerLazy.isInitialized()

    override val duplicateFileFinderEngine: DuplicateFileFinderEngine by lazy {
        DuplicateFileFinderEngine(
            context = appContext,
            fileManagerRepository = fileManagerRepository,
            checksumVerifier = checksumVerifier,
            dispatchers = dispatchers
        )
    }

    override val zipArchiveEngine: ZipArchiveEngine by lazy {
        ZipArchiveEngine(
            context = appContext,
            checksumVerifier = checksumVerifier,
            dispatchers = dispatchers
        )
    }

    override val utilitiesRepository: UtilitiesRepository by lazy {
        UtilitiesRepository(
            context = appContext,
            storageAnalyzerRepository = storageAnalyzerRepository,
            fileManagerRepository = fileManagerRepository,
            favoriteFileDao = database.favoriteFileDao(),
            storageSnapshotDao = database.storageSnapshotDao(),
            dispatchers = dispatchers,
            clock = clock
        )
    }

    override val contactsMigrationExporter: ContactsMigrationExporter by lazy {
        ContactsMigrationExporter(
            context = appContext,
            checksumVerifier = checksumVerifier,
            dispatchers = dispatchers
        )
    }

    override val updatePreferencesStore: UpdatePreferencesStore by lazy {
        DataStoreUpdatePreferencesStore(appContext.shareFlowUpdatePreferencesDataStore)
    }

    override val appForegroundTracker: AppForegroundTracker = AppForegroundTracker()

    private val sharedBaseOkHttpClientLazy = lazy {
        okhttp3.OkHttpClient.Builder()
            .connectTimeout(15, java.util.concurrent.TimeUnit.SECONDS)
            .readTimeout(20, java.util.concurrent.TimeUnit.SECONDS)
            .writeTimeout(20, java.util.concurrent.TimeUnit.SECONDS)
            .followRedirects(false)
            .followSslRedirects(false)
            .retryOnConnectionFailure(true)
            .build()
    }

    private val sharedBaseOkHttpClient: okhttp3.OkHttpClient by sharedBaseOkHttpClientLazy

    private val installedAppVersion: InstalledAppVersionInfo by lazy {
        InstalledAppVersionResolver.resolve(appContext)
    }

    private val cloudUpdateManagerLazy = lazy {
        val downloadClient = sharedBaseOkHttpClient.newBuilder()
            .readTimeout(45, java.util.concurrent.TimeUnit.SECONDS)
            .build()
        val installed = installedAppVersion
        CloudUpdateManager(
            context = appContext,
            httpClient = OkHttpCloudUpdateHttpClient(
                dispatchers = dispatchers,
                context = appContext,
                okHttpClient = downloadClient
            ),
            checksumVerifier = checksumVerifier,
            packageInspector = AndroidApkPackageSecurityInspector(context = appContext),
            permissionManager = permissionManager,
            dispatchers = dispatchers,
            currentVersionCode = installed.versionCode,
            currentVersionName = installed.versionName,
            enableGitHubReleasesPrimary = true,
            preferencesStore = updatePreferencesStore,
            clock = clock
        )
    }

    override val cloudUpdateManager: CloudUpdateManager by cloudUpdateManagerLazy

    override val isCloudUpdateInitialized: Boolean
        get() = cloudUpdateManagerLazy.isInitialized()

    private val updateManagerLazy = lazy {
        val installed = installedAppVersion
        UpdateManager(
            okHttpClient = sharedBaseOkHttpClient,
            dispatcher = dispatchers.io,
            currentVersionCode = installed.versionCode,
            currentVersionName = installed.versionName,
            enableGitHubReleasesApi = true,
            preferencesStore = updatePreferencesStore,
            clock = clock
        )
    }

    override val updateManager: UpdateManager by updateManagerLazy

    override val isUpdateManagerInitialized: Boolean
        get() = updateManagerLazy.isInitialized()

    override val fcmUpdateTopicCoordinator: FcmUpdateTopicCoordinator by lazy {
        FcmUpdateTopicCoordinator(
            backend = FirebaseFcmTopicBackend(appContext),
            preferencesStore = updatePreferencesStore
        )
    }

    override val updateNotificationManager: ShareFlowUpdateNotificationManager by lazy {
        val installed = installedAppVersion
        ShareFlowUpdateNotificationManager(
            context = appContext,
            preferencesStore = updatePreferencesStore,
            updateManager = updateManager,
            cloudUpdateManager = cloudUpdateManager,
            isAppInForegroundProvider = { appForegroundTracker.isInForeground },
            currentVersionCode = installed.versionCode,
            currentVersionName = installed.versionName
        )
    }

    override fun shutdown() {
        if (musicPlaybackControllerLazy.isInitialized()) {
            runCatching { musicPlaybackController.shutdown() }
        }
        if (transferManagerLazy.isInitialized()) {
            runCatching { transferManager.shutdown() }
        }
        if (smartConnectionCoordinatorLazy.isInitialized()) {
            runCatching { smartConnectionCoordinator.shutdown() }
        }
        if (defaultConnectionCoordinatorLazy.isInitialized()) {
            runCatching { defaultConnectionCoordinator.shutdown() }
        }
        if (localSessionControllerLazy.isInitialized()) {
            runCatching { localSessionController.stopNetworkMonitoring() }
        }
        if (wifiNetworkSpecifierStrategyLazy.isInitialized()) {
            runCatching { wifiNetworkSpecifierStrategy.releaseNetwork() }
        }
        if (sharedBaseOkHttpClientLazy.isInitialized()) {
            runCatching { sharedBaseOkHttpClient.dispatcher.executorService.shutdown() }
            runCatching { sharedBaseOkHttpClient.connectionPool.evictAll() }
        }
        if (databaseLazy.isInitialized()) {
            runCatching { database.close() }
        }
    }
}

val LocalAppContainer = staticCompositionLocalOf<AppContainer> {
    error("AppContainer not provided. Ensure ShareFlowApplication initializes DefaultAppContainer.")
}

/**
 * Lightweight, type-safe ViewModel factory builder for constructor injection.
 */
inline fun <reified VM : ViewModel> shareFlowViewModelFactory(
    crossinline creator: () -> VM
): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(VM::class.java)) {
            return creator() as T
        }
        throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
    }
}
