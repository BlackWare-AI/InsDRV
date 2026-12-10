package com.alphacorp.instaloader.ui.archive

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Switch
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.alphacorp.instaloader.R
import com.alphacorp.instaloader.data.local.OperationLogStore
import com.alphacorp.instaloader.data.local.WatchlistStore
import com.alphacorp.instaloader.data.model.WatchedAccount
import com.alphacorp.instaloader.service.StoryScanScheduler

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WatchlistScreen(
    store: WatchlistStore,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    var accounts by remember { mutableStateOf(store.getAll()) }
    var username by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var autoEnabled by remember { mutableStateOf(StoryScanScheduler.isEnabled(context)) }
    var scanQueued by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.story_accounts)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.back),
                        )
                    }
                },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = stringResource(R.string.story_accounts_description),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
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
                            .onSuccess {
                                accounts = it
                                OperationLogStore.record(
                                    context,
                                    context.getString(R.string.activity_accounts),
                                    context.getString(R.string.activity_account_added),
                                    "@${it.lastOrNull()?.username.orEmpty()}",
                                )
                                username = ""
                                error = null
                                StoryScanScheduler.refresh(context)
                            }
                            .onFailure { error = it.message ?: context.getString(R.string.watchlist_add_error) }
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
                                        if (enabled) context.getString(R.string.activity_account_enabled) else context.getString(R.string.activity_account_disabled),
                                        "@${account.username}",
                                    )
                                    StoryScanScheduler.refresh(context)
                                },
                            )
                            Text(
                                text = "@${account.username}",
                                modifier = Modifier.weight(1f),
                                style = MaterialTheme.typography.bodyLarge,
                            )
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
}
