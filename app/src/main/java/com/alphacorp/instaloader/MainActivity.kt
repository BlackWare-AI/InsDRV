package com.alphacorp.instaloader

import android.Manifest
import android.content.ClipboardManager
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
import com.alphacorp.instaloader.ui.home.ClipboardReadEvent
import com.alphacorp.instaloader.ui.navigation.AppNavHost
import com.alphacorp.instaloader.ui.theme.InstaLoaderTheme
import com.alphacorp.instaloader.util.AppLanguage
import com.alphacorp.instaloader.util.StorageAccess
import kotlinx.coroutines.flow.MutableStateFlow

class MainActivity : ComponentActivity() {
