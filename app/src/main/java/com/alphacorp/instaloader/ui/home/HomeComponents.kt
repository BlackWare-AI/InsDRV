package com.alphacorp.instaloader.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Login
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.alphacorp.instaloader.R

@Composable
fun HomeHeroHeader(modifier: Modifier = Modifier) {
    Box(modifier = modifier.fillMaxWidth().background(Color.Black)) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 18.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Text(
                text = stringResource(R.string.app_name),
                color = Color.White,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = stringResource(R.string.home_tagline),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}

@Composable
fun HomeOverviewCard(title: String, description: String, modifier: Modifier = Modifier) {
    Card(
        modifier = modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        shape = RoundedCornerShape(18.dp),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Text(description, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
fun HomeBottomBar(
    onOpenWatchlist: () -> Unit,
    onOpenLogin: () -> Unit,
    onOpenActivity: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val colors = NavigationBarItemDefaults.colors(
        unselectedIconColor = Color.White,
        unselectedTextColor = Color.White,
        selectedIconColor = Color.Black,
        selectedTextColor = Color.White,
        indicatorColor = Color(0xFF303030),
    )
    NavigationBar(containerColor = Color.Black, contentColor = Color.White, tonalElevation = 0.dp) {
        NavigationBarItem(
            selected = false,
            onClick = onOpenWatchlist,
            icon = { Icon(Icons.Default.People, contentDescription = null) },
            label = { Text(stringResource(R.string.story_accounts), maxLines = 1) },
            colors = colors,
        )
        NavigationBarItem(
            selected = false,
            onClick = onOpenLogin,
            icon = { Icon(Icons.AutoMirrored.Filled.Login, contentDescription = null) },
            label = { Text(stringResource(R.string.login), maxLines = 1) },
            colors = colors,
        )
        NavigationBarItem(
            selected = false,
            onClick = onOpenActivity,
            icon = { Icon(Icons.Default.History, contentDescription = null) },
            label = { Text(stringResource(R.string.activity_title), maxLines = 1) },
            colors = colors,
        )
        NavigationBarItem(
            selected = false,
            onClick = onOpenSettings,
            icon = { Icon(Icons.Default.Settings, contentDescription = null) },
            label = { Text(stringResource(R.string.settings), maxLines = 1) },
            colors = colors,
        )
    }
}
