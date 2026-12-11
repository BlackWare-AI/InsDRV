package com.alphacorp.instaloader.ui.archive

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.alphacorp.instaloader.R
import com.alphacorp.instaloader.data.local.OperationLogStore
import com.alphacorp.instaloader.data.local.WatchlistStore
import com.alphacorp.instaloader.data.model.WatchedAccount
import com.alphacorp.instaloader.data.python.PythonBridge
import com.alphacorp.instaloader.data.repository.DownloadRepository
import com.alphacorp.instaloader.data.repository.SessionRepository
import com.alphacorp.instaloader.service.StoryScanScheduler
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WatchlistScreen(
    store: WatchlistStore,
    sessionRepository: SessionRepository,
    downloadRepository: DownloadRepository,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var accounts by remember { mutableStateOf(store.getAll()) }
    var username by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var autoEnabled by remember { mutableStateOf(StoryScanScheduler.isEnabled(context)) }
    var scanQueued by remember { mutableStateOf(false) }
    var isFetchingFollowees by remember { mutableStateOf(false) }
    var showFolloweePicker by remember { mutableStateOf(false) }
    var followees by remember { mutableStateOf<List<WatchedAccount>>(emptyList()) }
    var followeeSearch by remember { mutableStateOf("") }
    var selectedFollowees by remember { mutableStateOf(emptySet<String>()) }
    var followeesTruncated by remember { mutableStateOf(false) }
    val dateFormatter = remember { SimpleDateFormat("dd.MM.yyyy HH:mm", Locale.getDefault()) }

    fun loadFollowees() {
        if (isFetchingFollowees) return
        scope.launch {
            isFetchingFollowees = true
            error = null
            try {
                val session = sessionRepository.currentSession(
                    downloadRepository.sessionDirectory().absolutePath,
                ) ?: throw IllegalStateException(context.getString(R.string.activity_login_required))
                val result = withContext(Dispatchers.IO) {
                    PythonBridge().fetchFollowees(session, limit = 300)
                }
                followees = result.accounts
                followeesTruncated = result.truncated
                followeeSearch = ""
                selectedFollowees = result.accounts.map { it.username }.toSet()
                if (result.accounts.isEmpty()) error = context.getString(R.string.story_followees_empty)
                else showFolloweePicker = true
            } catch (failure: Exception) {
                error = failure.message ?: context.getString(R.string.watchlist_add_error)
            } finally {
                isFetchingFollowees = false
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.story_accounts)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.back))
                    }
                },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier.fillMaxSize().padding(padding).padding(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = stringResource(R.string.story_accounts_description),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(stringResource(R.string.story_auto_scan))
                    Text(
                        stringResource(R.string.story_auto_scan_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(
                    checked = autoEnabled,
                    onCheckedChange = { enabled ->
                        autoEnabled = enabled
                        StoryScanScheduler.setEnabled(context, enabled)
                    },
                )
            }
            Button(
                onClick = ::loadFollowees,
                enabled = !isFetchingFollowees,
                modifier = Modifier.fillMaxWidth(),
            ) {
                if (isFetchingFollowees) {
                    CircularProgressIndicator(
                        modifier = Modifier.padding(end = 10.dp),
                        color = MaterialTheme.colorScheme.onPrimary,
                        strokeWidth = 2.dp,
                    )
                    Text(stringResource(R.string.story_loading_followees))
                } else {
                    Text(stringResource(R.string.story_load_followees))
                }
            }
            Button(
                onClick = {
                    StoryScanScheduler.runNow(context)
                    scanQueued = true
                },
                enabled = accounts.any { it.enabled },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(stringResource(R.string.story_scan_now))
            }
            if (scanQueued) {
                Text(
                    stringResource(R.string.story_scan_queued),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    value = username,
                    onValueChange = { username = it },
                    modifier = Modifier.weight(1f),
                    singleLine = true,
                    label = { Text(stringResource(R.string.instagram_username)) },
                    placeholder = { Text("@username") },
                )
                Button(
                    onClick = {
                        runCatching { store.add(username) }
                            .onSuccess { updated ->
                                accounts = updated
                                OperationLogStore.record(
                                    context,
                                    context.getString(R.string.activity_accounts),
                                    context.getString(R.string.activity_account_added),
                                    "@${updated.lastOrNull()?.username.orEmpty()}",
                                )
                                username = ""
                                error = null
                                StoryScanScheduler.refresh(context)
                            }
                            .onFailure { failure ->
                                error = failure.message ?: context.getString(R.string.watchlist_add_error)
                            }
                    },
                    enabled = username.isNotBlank(),
                ) {
                    Text(stringResource(R.string.add_account))
                }
            }
            error?.let {
                Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }
            if (accounts.isEmpty()) {
                Text(
                    text = stringResource(R.string.story_accounts_empty),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    items(accounts, key = WatchedAccount::username) { account ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(
                                checked = account.enabled,
                                onCheckedChange = { enabled ->
                                    accounts = store.setEnabled(account.username, enabled)
                                    OperationLogStore.record(
                                        context,
                                        context.getString(R.string.activity_accounts),
                                        if (enabled) context.getString(R.string.activity_account_enabled)
                                        else context.getString(R.string.activity_account_disabled),
                                        "@${account.username}",
                                    )
                                    StoryScanScheduler.refresh(context)
                                },
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text("@${account.username}", style = MaterialTheme.typography.bodyLarge)
                                account.fullName?.takeIf { it.isNotBlank() }?.let {
                                    Text(
                                        it,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                account.lastScanAt?.let { scannedAt ->
                                    Text(
                                        stringResource(
                                            R.string.story_account_scan_info,
                                            dateFormatter.format(Date(scannedAt)),
                                            account.storyCount,
                                        ),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                account.lastError?.let { message ->
                                    Text(
                                        message,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.error,
                                    )
                                }
                            }
                            IconButton(
                                onClick = {
                                    accounts = store.remove(account.username)
                                    OperationLogStore.record(
                                        context,
                                        context.getString(R.string.activity_accounts),
                                        context.getString(R.string.activity_account_removed),
                                        "@${account.username}",
                                    )
                                    StoryScanScheduler.refresh(context)
                                },
                            ) {
                                Icon(
                                    Icons.Default.Delete,
                                    contentDescription = stringResource(R.string.remove_account),
                                )
                            }
                        }
                    }
                }
            }
            Text(
                text = stringResource(R.string.story_staging_notice),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
            Text(
                text = stringResource(R.string.story_watchlist_stage_notice),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }

    if (showFolloweePicker) {
        val filtered = followees.filter { account ->
            account.username.contains(followeeSearch, ignoreCase = true) ||
                account.fullName.orEmpty().contains(followeeSearch, ignoreCase = true)
        }
        AlertDialog(
            onDismissRequest = { showFolloweePicker = false },
            title = { Text(stringResource(R.string.story_followees_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = followeeSearch,
                        onValueChange = { followeeSearch = it },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        label = { Text(stringResource(R.string.story_followees_search)) },
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        TextButton(onClick = {
                            selectedFollowees = followees.map { it.username }.toSet()
                        }) {
                            Text(stringResource(R.string.story_followees_select_all))
                        }
                        TextButton(onClick = { selectedFollowees = emptySet() }) {
                            Text(stringResource(R.string.story_followees_clear))
                        }
                    }
                    Text(
                        stringResource(R.string.story_followees_selected, selectedFollowees.size),
                        style = MaterialTheme.typography.labelMedium,
                    )
                    LazyColumn(
                        modifier = Modifier.fillMaxWidth().heightIn(max = 360.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        items(filtered, key = WatchedAccount::username) { account ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Checkbox(
                                    checked = account.username in selectedFollowees,
                                    onCheckedChange = { checked ->
                                        selectedFollowees = if (checked) selectedFollowees + account.username
                                        else selectedFollowees - account.username
                                    },
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("@${account.username}", style = MaterialTheme.typography.bodyMedium)
                                    account.fullName?.takeIf { it.isNotBlank() }?.let {
                                        Text(
                                            it,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                            }
                        }
                    }
                    if (followeesTruncated) {
                        Text(
                            stringResource(R.string.story_followees_capped),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    val selected = followees.filter { it.username in selectedFollowees }
                    val beforeCount = store.getAll().size
                    accounts = store.addAccounts(selected)
                    val addedCount = (accounts.size - beforeCount).coerceAtLeast(0)
                    if (selected.isNotEmpty()) {
                        OperationLogStore.record(
                            context,
                            context.getString(R.string.activity_accounts),
                            context.getString(R.string.activity_accounts_imported),
                            "$addedCount added or refreshed from ${selected.size} selected accounts",
                        )
                        StoryScanScheduler.refresh(context)
                    }
                    showFolloweePicker = false
                }) {
                    Text(stringResource(R.string.story_followees_import))
                }
            },
            dismissButton = {
                TextButton(onClick = { showFolloweePicker = false }) {
                    Text(stringResource(R.string.back))
                }
            },
        )
    }
}
