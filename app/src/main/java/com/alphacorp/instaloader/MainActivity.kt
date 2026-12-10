package com.alphacorp.instaloader

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import com.alphacorp.instaloader.data.local.WatchlistStore
import com.alphacorp.instaloader.di.AppModule
import com.alphacorp.instaloader.service.DownloadForegroundService
import com.alphacorp.instaloader.service.StoryScanScheduler
import com.alphacorp.instaloader.ui.navigation.AppNavHost
import com.alphacorp.instaloader.ui.theme.InstaLoaderTheme
import com.alphacorp.instaloader.util.AppLanguage
import com.alphacorp.instaloader.util.StorageAccess

class MainActivity : ComponentActivity() {
    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(AppLanguage.wrap(newBase))
    }

    private val downloadRepository by lazy { AppModule.downloadRepository(this) }
    private val sessionRepository by lazy { AppModule.sessionRepository(this) }
    private val watchlistStore by lazy { WatchlistStore(this) }
    private val parseInput by lazy { AppModule.parseInstagramInputUseCase() }
    private var pendingDownloadInput: String? = null
    private var startupPermissionsRequested = false
    private var waitingForStorageSettingsReturn = false

    private val legacyStorageLauncher = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (!granted) {
            Toast.makeText(this, getString(R.string.storage_permission_required), Toast.LENGTH_LONG).show()
            pendingDownloadInput = null
        }
        if (pendingDownloadInput != null && granted) continueDownloadPermissionFlow()
        else requestNotificationPermissionIfNeeded()
    }
    private val notificationPermissionLauncher = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (!granted) Toast.makeText(this, getString(R.string.notification_permission_denied), Toast.LENGTH_LONG).show()
        startPendingDownload()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        downloadRepository.sessionDirectory()
        downloadRepository.downloadBaseDir()
        StoryScanScheduler.refresh(this)
        setContent {
            InstaLoaderTheme {
                AppNavHost(
                    downloadRepository = downloadRepository,
                    sessionRepository = sessionRepository,
                    watchlistStore = watchlistStore,
                    parseInput = parseInput,
                    onStartDownload = ::startDownloadWithPermissions,
                    onCancelDownload = { DownloadForegroundService.cancel(this) },
                )
            }
        }
        window.decorView.post { requestStartupPermissions() }
    }

    override fun onResume() {
        super.onResume()
        if (waitingForStorageSettingsReturn) {
            waitingForStorageSettingsReturn = false
            if (pendingDownloadInput != null) {
                if (StorageAccess.hasWriteAccess(this)) continueDownloadPermissionFlow()
                else {
                    pendingDownloadInput = null
                    Toast.makeText(this, getString(R.string.storage_permission_required), Toast.LENGTH_LONG).show()
                    requestNotificationPermissionIfNeeded()
                }
            } else requestNotificationPermissionIfNeeded()
        }
    }

    private fun requestStartupPermissions() {
        if (startupPermissionsRequested) return
        startupPermissionsRequested = true
        when {
            StorageAccess.needsLegacyWritePermission() && !StorageAccess.hasWriteAccess(this) ->
                legacyStorageLauncher.launch(StorageAccess.legacyWritePermission())
            StorageAccess.needsManageStoragePermission() && !StorageAccess.hasWriteAccess(this) ->
                openManageStorageSettings()
            else -> requestNotificationPermissionIfNeeded()
        }
    }

    private fun openManageStorageSettings() {
        waitingForStorageSettingsReturn = true
        runCatching { startActivity(StorageAccess.manageStorageSettingsIntent(this)) }
            .onFailure {
                waitingForStorageSettingsReturn = false
                Toast.makeText(this, getString(R.string.storage_permission_required), Toast.LENGTH_LONG).show()
                requestNotificationPermissionIfNeeded()
            }
    }

    private fun startDownloadWithPermissions(input: String) {
        pendingDownloadInput = input
        when {
            StorageAccess.needsLegacyWritePermission() && !StorageAccess.hasWriteAccess(this) ->
                legacyStorageLauncher.launch(StorageAccess.legacyWritePermission())
            StorageAccess.needsManageStoragePermission() && !StorageAccess.hasWriteAccess(this) -> {
                Toast.makeText(this, getString(R.string.storage_permission_required), Toast.LENGTH_LONG).show()
                openManageStorageSettings()
            }
            else -> continueDownloadPermissionFlow()
        }
    }

    private fun continueDownloadPermissionFlow() {
        requestNotificationPermissionIfNeeded()
    }

    private fun requestNotificationPermissionIfNeeded() {
        if (
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        else startPendingDownload()
    }

    private fun startPendingDownload() {
        pendingDownloadInput?.let { DownloadForegroundService.start(this, it) }
        pendingDownloadInput = null
    }
}
