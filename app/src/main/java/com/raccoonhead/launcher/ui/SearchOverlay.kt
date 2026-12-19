package com.raccoonhead.launcher.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.raccoonhead.launcher.data.AppEntry
import com.raccoonhead.launcher.data.Fuzzy
import com.raccoonhead.launcher.data.IconStyle
import com.raccoonhead.launcher.data.LauncherPrefs
import com.raccoonhead.launcher.data.ListAlignment
import java.net.URLEncoder

@Composable
fun SearchOverlay(
    apps: List<AppEntry>,
    hidden: Set<String>,
    favorites: List<String>,
    lastLaunched: Map<String, Long>,
    prefs: LauncherPrefs,
    showWebSearch: Boolean,
    iconStyle: IconStyle,
    onLaunch: (AppEntry) -> Unit,
    onClose: () -> Unit,
) {
    val context = LocalContext.current
    var query by remember { mutableStateOf("") }
    val focusRequester = remember { FocusRequester() }

    LaunchedEffect(Unit) { focusRequester.requestFocus() }

    val visibleApps = remember(apps, hidden) { apps.filter { it.component !in hidden } }
    val byComponent = remember(visibleApps) { visibleApps.associateBy { it.component } }

    val results: List<AppEntry> = remember(query, visibleApps) {
        val q = query.trim()
        if (q.isEmpty()) emptyList()
        else visibleApps.mapNotNull { e ->
            Fuzzy.score(q, e.label)?.let { e to it }
        }.sortedWith(
            compareByDescending<Pair<AppEntry, Int>> { it.second }.thenBy { it.first.label.lowercase() }
        ).take(60).map { it.first }
    }

    val recent: List<AppEntry> = remember(visibleApps, lastLaunched) {
        lastLaunched.entries.sortedByDescending { it.value }
            .mapNotNull { byComponent[it.key] }.take(8)
    }
    val favoriteApps: List<AppEntry> = remember(visibleApps, favorites) {
        favorites.mapNotNull { byComponent[it] }
    }

    Surface(
        Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background.copy(alpha = 0.97f),
        contentColor = MaterialTheme.colorScheme.onBackground,
    ) {
        Column(
            Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.statusBars)
                .windowInsetsPadding(WindowInsets.navigationBars)
        ) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("Search apps") },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                    trailingIcon = {
                        if (query.isNotEmpty()) {
                            IconButton(onClick = { query = "" }) {
                                Icon(Icons.Filled.Close, contentDescription = "Clear")
                            }
                        }
                    },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(
                        onSearch = {
                            val q = query.trim()
                            if (q.isNotEmpty() && showWebSearch) {
                                prefs.recordSearch(q)
                                openWebSearch(context, q)
                                onClose()
                            }
                        }
                    ),
                    shape = RoundedCornerShape(28.dp),
                    modifier = Modifier.weight(1f).focusRequester(focusRequester),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.surface,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                    )
                )
                IconButton(onClick = onClose) {
                    Icon(Icons.Filled.Close, contentDescription = "Close search")
                }
            }

            LazyColumn(
                Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
            ) {
                if (query.isBlank()) {
                    if (recent.isNotEmpty()) {
                        item { SectionLabel("Recent") }
                        items(recent, key = { "recent-${it.component}" }) { entry ->
                            AppListRow(
                                entry = entry,
                                settingsTextSizeSp = 18f,
                                iconStyle = iconStyle,
                                alignment = ListAlignment.START,
                                indent = false,
                                isFavorite = entry.component in favorites,
                                notificationCount = 0,
                                onClick = { onLaunch(entry) },
                                onLongClick = { onLaunch(entry) },
                            )
                        }
                    }
                    if (favoriteApps.isNotEmpty()) {
                        item { SectionLabel("Favorites") }
                        items(favoriteApps, key = { "favsearch-${it.component}" }) { entry ->
                            AppListRow(
                                entry = entry,
                                settingsTextSizeSp = 18f,
                                iconStyle = iconStyle,
                                alignment = ListAlignment.START,
                                indent = false,
                                isFavorite = true,
                                notificationCount = 0,
                                onClick = { onLaunch(entry) },
                                onLongClick = { onLaunch(entry) },
                            )
                        }
                    }
                    if (recent.isEmpty() && favoriteApps.isEmpty()) {
                        item {
                            Text(
                                "Start typing to search ${visibleApps.size} apps.",
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(20.dp),
                            )
                        }
                    }
                } else {
                    if (results.isNotEmpty()) {
                        items(results, key = { it.component }) { entry ->
                            AppListRow(
                                entry = entry,
                                settingsTextSizeSp = 18f,
                                iconStyle = iconStyle,
                                alignment = ListAlignment.START,
                                indent = false,
                                isFavorite = entry.component in favorites,
                                notificationCount = 0,
                                onClick = { onLaunch(entry) },
                                onLongClick = { onLaunch(entry) },
                            )
                        }
                    } else {
                        item {
                            Text(
                                "No apps match “${query.trim()}”.",
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp),
                            )
                        }
                    }
                    if (showWebSearch && query.isNotBlank()) {
                        item {
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(MaterialTheme.colorScheme.surface)
                                    .clickable {
                                        val q = query.trim()
                                        prefs.recordSearch(q)
                                        openWebSearch(context, q)
                                        onClose()
                                    }
                                    .padding(16.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(Icons.Filled.Search, contentDescription = null)
                                Spacer(Modifier.padding(horizontal = 6.dp))
                                Column {
                                    Text("Search the web", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                    Text("“${query.trim()}”", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                            Spacer(Modifier.height(12.dp))
                        }
                    }
                }
                item { Spacer(Modifier.height(60.dp)) }
            }
        }
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text.uppercase(),
        style = MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
    )
}

private fun openWebSearch(context: android.content.Context, query: String) {
    val intent = Intent(Intent.ACTION_VIEW)
        .setData(Uri.parse("https://www.google.com/search?q=" + URLEncoder.encode(query, "UTF-8")))
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    try {
        context.startActivity(intent)
    } catch (_: Exception) {
        try {
            context.startActivity(
                Intent(Intent.ACTION_WEB_SEARCH).putExtra("query", query)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        } catch (_: Exception) { }
    }
}
