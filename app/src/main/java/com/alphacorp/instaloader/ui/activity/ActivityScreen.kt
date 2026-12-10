package com.alphacorp.instaloader.ui.activity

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
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.alphacorp.instaloader.R
import com.alphacorp.instaloader.data.local.OperationEvent
import com.alphacorp.instaloader.data.local.OperationLogStore
import com.alphacorp.instaloader.data.local.StoryLedger
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ActivityScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    var retentionDays by remember { mutableStateOf(7) }
    var entries by remember { mutableStateOf(OperationLogStore.getAll(context, retentionDays)) }
    var storyCount by remember { mutableStateOf(StoryLedger(context).count()) }
    val formatter = remember { SimpleDateFormat("dd.MM.yyyy HH:mm:ss", Locale.getDefault()) }

    fun refresh() {
        entries = OperationLogStore.getAll(context, retentionDays)
        storyCount = StoryLedger(context).count()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.activity_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.back))
                    }
                },
                actions = {
                    IconButton(onClick = ::refresh) {
                        Icon(Icons.Default.Refresh, contentDescription = stringResource(R.string.activity_refresh))
                    }
                },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(stringResource(R.string.activity_range), style = MaterialTheme.typography.labelLarge)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                listOf(7, 14, 21, 30).forEach { days ->
                    FilterChip(
                        selected = retentionDays == days,
                        onClick = {
                            retentionDays = days
                            entries = OperationLogStore.getAll(context, days)
                        },
                        label = { Text(stringResource(R.string.activity_days, days)) },
                    )
                }
            }
            Card(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(stringResource(R.string.activity_story_count))
                    Text(storyCount.toString(), style = MaterialTheme.typography.titleMedium)
                }
            }
            if (entries.isEmpty()) {
                Text(
                    text = stringResource(R.string.activity_empty),
                    modifier = Modifier.padding(8.dp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(entries, key = { "${it.timestamp}-${it.operation}-${it.status}" }) { event ->
                        ActivityEventCard(event, formatter.format(Date(event.timestamp)))
                    }
                }
            }
        }
    }
}

@Composable
private fun ActivityEventCard(event: OperationEvent, time: String) {
    val failed = event.status.contains("fail", true) ||
        event.status.contains("error", true) ||
        event.status.contains("hata", true) ||
        event.status.contains("başarıs", true)
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(event.operation, style = MaterialTheme.typography.titleSmall)
                Text(
                    event.status,
                    color = if (failed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                    style = MaterialTheme.typography.labelMedium,
                )
            }
            Text(time, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (event.details.isNotBlank()) Text(event.details, style = MaterialTheme.typography.bodySmall)
        }
    }
}
