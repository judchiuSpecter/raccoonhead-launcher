package com.raccoonhead.launcher.ui

import android.appwidget.AppWidgetProviderInfo
import android.graphics.drawable.Drawable
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.raccoonhead.launcher.data.WidgetKind
import com.raccoonhead.launcher.data.toBitmap
import com.raccoonhead.launcher.widgets.WidgetHostManager
import com.raccoonhead.launcher.widgets.providerLabel

private data class BuiltinDef(val kind: WidgetKind, val tile: String, val desc: String, val heightDp: Int)

private val BUILTINS = listOf(
    BuiltinDef(WidgetKind.CLOCK, "◷", "Digital time and date. Long-press a clock to switch to analog.", 140),
    BuiltinDef(WidgetKind.CALENDAR, "31", "Today's date. Tap to open your calendar app.", 96),
    BuiltinDef(WidgetKind.WEATHER, "72°", "Current temperature from Open-Meteo (needs location).", 110),
    BuiltinDef(WidgetKind.BATTERY, "84%", "Battery level and charging state. Tap for battery settings.", 96),
    BuiltinDef(WidgetKind.NOW_PLAYING, "♪", "Current media with play/pause. Needs notification access.", 96),
    BuiltinDef(WidgetKind.NOTE, "✎", "A sticky note on your home screen. Tap it to edit.", 110),
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WidgetPickerDialog(
    hostManager: WidgetHostManager,
    onDismiss: () -> Unit,
    onBuiltinPicked: (WidgetKind) -> Unit,
    onSystemPicked: (AppWidgetProviderInfo) -> Unit,
) {
    val context = LocalContext.current
    var query by remember { mutableStateOf("") }
    var providers by remember { mutableStateOf<List<AppWidgetProviderInfo>>(emptyList()) }
    var providerLabels by remember { mutableStateOf<Map<AppWidgetProviderInfo, Pair<String, String>>>(emptyMap()) }

    LaunchedEffect(Unit) {
        val (sorted, labels) = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            val list = hostManager.installedProviders()
            val lbls = list.associateWith { p ->
                val app = try {
                    context.packageManager.getApplicationLabel(
                        context.packageManager.getApplicationInfo(p.provider.packageName, 0)
                    ).toString()
                } catch (_: Exception) { p.provider.packageName }
                providerLabel(p, context) to app
            }
            val srt = list.sortedWith(
                compareBy<AppWidgetProviderInfo> { lbls[it]?.second?.lowercase() ?: "" }
                    .thenBy { lbls[it]?.first?.lowercase() ?: "" }
            )
            srt to lbls
        }
        providers = sorted
        providerLabels = labels
    }

    val q = query.trim().lowercase()
    val filteredBuiltins = BUILTINS.filter {
        q.isEmpty() || it.kind.title.lowercase().contains(q) || it.desc.lowercase().contains(q)
    }
    val filteredProviders = providers.filter { p ->
        if (q.isEmpty()) true else {
            val (widget, app) = providerLabels[p] ?: ("" to "")
            widget.lowercase().contains(q) || app.lowercase().contains(q)
        }
    }

    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
            Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.statusBars)
                .windowInsetsPadding(WindowInsets.navigationBars)
        ) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Filled.Close, contentDescription = "Close")
                }
                Text("Add widget", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
            }
            Text(
                "Add as many as you like — stack them, page them, resize any of them.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
            )
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("Search widgets") },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            )

            LazyColumn(
                Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (filteredBuiltins.isNotEmpty()) {
                    item {
                        Text(
                            "Built-in widgets",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(top = 8.dp, bottom = 2.dp),
                        )
                    }
                    items(filteredBuiltins, key = { "builtin-${it.kind.name}" }) { def ->
                        BuiltinPickerRow(def) { onBuiltinPicked(def.kind) }
                    }
                }

                if (filteredProviders.isNotEmpty()) {
                    item {
                        Text(
                            "App widgets (${filteredProviders.size})",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(top = 14.dp, bottom = 2.dp),
                        )
                    }
                    items(filteredProviders, key = { "sys-${it.provider.flattenToString()}" }) { provider ->
                        val (widgetLabel, appLabel) = providerLabels[provider] ?: (provider.provider.className to provider.provider.packageName)
                        SystemPickerRow(provider, widgetLabel, appLabel) { onSystemPicked(provider) }
                    }
                }

                if (filteredBuiltins.isEmpty() && filteredProviders.isEmpty()) {
                    item {
                        Text(
                            "No widgets match “$query”.",
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(24.dp),
                        )
                    }
                }
                item { Spacer(Modifier.height(40.dp)) }
            }
        }
    }
}

@Composable
private fun BuiltinPickerRow(def: BuiltinDef, onClick: () -> Unit) {
    PickerRowShell(onClick) {
        Box(
            Modifier
                .size(56.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                def.tile,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
            )
        }
        Spacer(Modifier.size(14.dp))
        Column(Modifier.weight(1f)) {
            Text(def.kind.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Text(def.desc, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Icon(Icons.Filled.Add, contentDescription = "Add ${def.kind.title}")
    }
}

@Composable
private fun SystemPickerRow(
    provider: AppWidgetProviderInfo,
    widgetLabel: String,
    appLabel: String,
    onClick: () -> Unit,
) {
    val context = LocalContext.current
    val preview = remember(provider) {
        val drawable: Drawable? = try {
            @Suppress("DEPRECATION")
            provider.loadPreviewImage(context, context.resources.displayMetrics.densityDpi.toInt())
        } catch (_: Exception) { null }
            ?: try {
                context.packageManager.getApplicationIcon(provider.provider.packageName)
            } catch (_: Exception) { null }
        drawable?.toBitmap(160)?.asImageBitmap()
    }
    PickerRowShell(onClick) {
        Box(
            Modifier
                .size(56.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center,
        ) {
            if (preview != null) {
                Image(
                    bitmap = preview,
                    contentDescription = null,
                    modifier = Modifier.fillMaxSize().padding(6.dp),
                    contentScale = ContentScale.Fit,
                )
            } else {
                Text(widgetLabel.take(1).uppercase(), style = MaterialTheme.typography.titleLarge)
            }
        }
        Spacer(Modifier.size(14.dp))
        Column(Modifier.weight(1f)) {
            Text(widgetLabel, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, maxLines = 1)
            Text(
                "$appLabel · ${provider.minWidth}×${provider.minHeight}dp suggested",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
        }
        Icon(Icons.Filled.Add, contentDescription = "Add $widgetLabel")
    }
}

@Composable
private fun PickerRowShell(onClick: () -> Unit, content: @Composable RowScope.() -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(MaterialTheme.colorScheme.surface)
            .clickable { onClick() }
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        content()
    }
}

/** Height used when a built-in is first added from the picker. */
fun builtinHeightFor(kind: WidgetKind): Int =
    BUILTINS.firstOrNull { it.kind == kind }?.heightDp ?: 120
