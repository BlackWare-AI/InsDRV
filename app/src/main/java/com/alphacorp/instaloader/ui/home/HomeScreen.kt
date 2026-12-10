package com.alphacorp.instaloader.ui.home

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.webkit.MimeTypeMap
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.alphacorp.instaloader.R
import java.io.File
import java.util.Locale

@Composable
fun HomeScreen(
    viewModel: HomeViewModel,
    onOpenSettings: () -> Unit,
    onOpenWatchlist: () -> Unit,
    onOpenLogin: () -> Unit,
    onOpenActivity: () -> Unit,
    onScanStories: () -> Unit,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    Scaffold(
        containerColor = MaterialTheme.colorScheme.surface,
        bottomBar = {
            HomeBottomBar(onOpenWatchlist, onOpenLogin, onOpenActivity, onOpenSettings)
        },
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding)) {
            HomeHeroHeader()
            HomeOverviewCard(
                title = stringResource(R.string.home_dashboard_title),
                description = stringResource(R.string.home_dashboard_description),
            )
            Button(
                onClick = onScanStories,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            ) {
                Text(stringResource(R.string.story_scan_now))
            }
            SavedFilesSection(
                files = uiState.savedFiles,
                refreshId = uiState.savedFilesRefreshId,
                onFileClick = { file ->
                    if (!openSavedFile(context, file)) {
                        android.widget.Toast.makeText(
                            context,
                            context.getString(R.string.no_compatible_app),
                            android.widget.Toast.LENGTH_LONG,
                        ).show()
                    }
                },
                modifier = Modifier.weight(1f),
            )
        }
    }
}

private fun openSavedFile(context: Context, file: File): Boolean = try {
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    val mimeType = MimeTypeMap.getSingleton().getMimeTypeFromExtension(file.extension.lowercase(Locale.ROOT)) ?: "*/*"
    context.startActivity(
        Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, mimeType)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        },
    )
    true
} catch (_: ActivityNotFoundException) {
    false
} catch (_: IllegalArgumentException) {
    false
} catch (_: SecurityException) {
    false
}
