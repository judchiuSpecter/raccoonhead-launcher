package com.raccoonhead.launcher.ui

import android.app.admin.DevicePolicyManager
import android.app.role.RoleManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.raccoonhead.launcher.data.AppEntry
import com.raccoonhead.launcher.data.Folder
import com.raccoonhead.launcher.data.GestureAction
import com.raccoonhead.launcher.data.IconStyle
import com.raccoonhead.launcher.data.LauncherPrefs
import com.raccoonhead.launcher.data.LauncherSettings
import com.raccoonhead.launcher.data.ListAlignment
import com.raccoonhead.launcher.data.SortMode
import com.raccoonhead.launcher.data.ThemeMode
import com.raccoonhead.launcher.data.WidgetMode
import com.raccoonhead.launcher.deviceadmin.LockReceiver
import com.raccoonhead.launcher.notifications.NotificationStore

@Composable
fun SettingsScreen(
    prefs: LauncherPrefs,
    settings: LauncherSettings,
    apps: List<AppEntry>,
    hidden: Set<String>,
    folders: List<Folder>,
    onBack: () -> Unit,
    onAddWidget: () -> Unit,
    onEditWidgets: () -> Unit,
    onClearAllWidgets: () -> Unit,
    onResetAll: () -> Unit,
) {
    val context = LocalContext.current
    var confirmClear by remember { mutableStateOf(false) }
    var confirmReset by remember { mutableStateOf(false) }
    var renamingFolder by remember { mutableStateOf<Folder?>(null) }
    var isDefault by remember { mutableStateOf(isDefaultLauncher(context)) }
    var listenerOn by remember { mutableStateOf(NotificationStore.isEnabled(context)) }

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
                IconButton(onClick = onBack) {
                    Icon(Icons.Filled.ArrowBack, contentDescription = "Back")
                }
                Text("Raccoonhead settings", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
            }

            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                // -- Setup -----------------------------------------------------
                SectionTitle("Setup")
                Row(
                    Modifier.fillMaxWidth().padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("Default home app", style = MaterialTheme.typography.titleSmall)
                        Text(
                            if (isDefault) "Raccoonhead is your home app." else "Not set yet — press Home and pick Raccoonhead, or set it here.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Button(onClick = {
                        requestDefaultLauncher(context)
                        isDefault = isDefaultLauncher(context)
                    }) { Text("Set default") }
                }

                HorizontalDivider()

                // -- Widgets ---------------------------------------------------
                SectionTitle("Widgets")
                Text(
                    "Unlike most minimal launchers, Raccoonhead allows unlimited widgets. " +
                        "Add system widgets and built-ins, stack or page them, and resize each one individually.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                ChoiceRow(
                    label = "Widget layout",
                    options = listOf("Stack", "Pager (swipe)"),
                    selected = if (settings.widgetMode == WidgetMode.STACK) 0 else 1,
                    onSelect = { idx ->
                        prefs.updateSettings {
                            it.copy(widgetMode = if (idx == 0) WidgetMode.STACK else WidgetMode.PAGER)
                        }
                    },
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(onClick = onAddWidget) { Text("Add widget") }
                    OutlinedButton(onClick = onEditWidgets) { Text("Edit widgets") }
                }
                SliderRow(
                    label = "Widget spacing",
                    value = settings.widgetSpacingDp.toFloat(),
                    range = 0f..28f,
                    display = "${settings.widgetSpacingDp}dp",
                    onChange = { v -> prefs.updateSettings { it.copy(widgetSpacingDp = v.toInt()) } },
                )
                SliderRow(
                    label = "Widget corner radius",
                    value = settings.widgetCornerDp.toFloat(),
                    range = 0f..32f,
                    display = "${settings.widgetCornerDp}dp",
                    onChange = { v -> prefs.updateSettings { it.copy(widgetCornerDp = v.toInt()) } },
                )
                SwitchRow(
                    title = "Widget card background",
                    desc = "Soft card behind built-in widgets (app widgets keep their own look)",
                    checked = settings.widgetCardBackground,
                    onChange = { v -> prefs.updateSettings { it.copy(widgetCardBackground = v) } },
                )
                TextButton(onClick = { confirmClear = true }) {
                    Text("Remove all widgets", color = MaterialTheme.colorScheme.error)
                }

                HorizontalDivider()

                // -- Home list ---------------------------------------------------
                SectionTitle("Home list")
                ChoiceRow(
                    label = "Sort apps by",
                    options = listOf("Alphabetical", "Most used"),
                    selected = if (settings.sortMode == SortMode.ALPHABETICAL) 0 else 1,
                    onSelect = { idx ->
                        prefs.updateSettings {
                            it.copy(sortMode = if (idx == 0) SortMode.ALPHABETICAL else SortMode.FREQUENT)
                        }
                    },
                )
                SwitchRow(
                    title = "Favorites pinned at top",
                    desc = "Starred apps stay above the alphabetical list",
                    checked = settings.pinnedFavorites,
                    onChange = { v -> prefs.updateSettings { it.copy(pinnedFavorites = v) } },
                )
                ChoiceRow(
                    label = "App icons",
                    options = listOf("Color", "Grayscale"),
                    selected = if (settings.iconStyle == IconStyle.COLOR) 0 else 1,
                    onSelect = { idx ->
                        prefs.updateSettings {
                            it.copy(iconStyle = if (idx == 0) IconStyle.COLOR else IconStyle.GRAYSCALE)
                        }
                    },
                )
                ChoiceRow(
                    label = "List alignment",
                    options = listOf("Left", "Centered"),
                    selected = if (settings.listAlignment == ListAlignment.START) 0 else 1,
                    onSelect = { idx ->
                        prefs.updateSettings {
                            it.copy(listAlignment = if (idx == 0) ListAlignment.START else ListAlignment.CENTER)
                        }
                    },
                )
                SliderRow(
                    label = "App name size",
                    value = settings.appTextSizeSp,
                    range = 14f..24f,
                    display = "${settings.appTextSizeSp.toInt()}sp",
                    onChange = { v -> prefs.updateSettings { it.copy(appTextSizeSp = v) } },
                )
                SliderRow(
                    label = "Row spacing",
                    value = settings.rowHeightDp,
                    range = 36f..60f,
                    display = "${settings.rowHeightDp.toInt()}dp",
                    onChange = { v -> prefs.updateSettings { it.copy(rowHeightDp = v) } },
                )
                SwitchRow(
                    title = "Alphabet scrollbar",
                    desc = "Drag the letters on the right edge to jump through the list",
                    checked = settings.showAlphabetBar,
                    onChange = { v -> prefs.updateSettings { it.copy(showAlphabetBar = v) } },
                )
                SwitchRow(
                    title = "Search pill",
                    desc = "Floating search button at the bottom of the home screen",
                    checked = settings.showSearchPill,
                    onChange = { v -> prefs.updateSettings { it.copy(showSearchPill = v) } },
                )

                HorizontalDivider()

                // -- Gestures -----------------------------------------------------
                SectionTitle("Gestures")
                Text(
                    "Swipes work on the widget area (swipe down) and from the bottom edge (swipe up). " +
                        "Double-tap works on the widget area.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                GestureChoice(
                    label = "Swipe down",
                    current = settings.swipeDownAction,
                    onSelect = { a -> prefs.updateSettings { it.copy(swipeDownAction = a) } },
                )
                GestureChoice(
                    label = "Swipe up",
                    current = settings.swipeUpAction,
                    onSelect = { a -> prefs.updateSettings { it.copy(swipeUpAction = a) } },
                )
                GestureChoice(
                    label = "Double tap widgets",
                    current = settings.doubleTapAction,
                    onSelect = { a -> prefs.updateSettings { it.copy(doubleTapAction = a) } },
                )
                if (settings.doubleTapAction == GestureAction.LOCK) {
                    OutlinedButton(onClick = { requestLockAdmin(context) }) {
                        Text("Enable lock permission")
                    }
                    Text(
                        "Locking needs device-admin permission (force-lock only). Without it, double-tap to lock does nothing.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                HorizontalDivider()

                // -- Notifications --------------------------------------------------
                SectionTitle("Notifications")
                Row(
                    Modifier.fillMaxWidth().padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("Notification access", style = MaterialTheme.typography.titleSmall)
                        Text(
                            if (listenerOn)
                                "Enabled — app icons show unread dots, long-press previews notifications, and the Now Playing widget works."
                            else
                                "Off — grant access to get unread dots, notification previews, and the Now Playing widget.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Button(onClick = {
                        try {
                            context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                        } catch (_: Exception) { }
                    }) { Text(if (listenerOn) "Manage" else "Enable") }
                }
                SwitchRow(
                    title = "Unread dots",
                    desc = "Dot next to apps that have active notifications",
                    checked = settings.notificationDots,
                    onChange = { v -> prefs.updateSettings { it.copy(notificationDots = v) } },
                )
                SwitchRow(
                    title = "Notification previews",
                    desc = "Long-press an app to preview its notifications",
                    checked = settings.notificationPreview,
                    onChange = { v -> prefs.updateSettings { it.copy(notificationPreview = v) } },
                )

                HorizontalDivider()

                // -- Folders & hidden --------------------------------------------
                SectionTitle("Folders")
                if (folders.isEmpty()) {
                    Text(
                        "No folders yet. Long-press any app → “New folder”.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    folders.forEach { folder ->
                        Row(
                            Modifier.fillMaxWidth().padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(folder.name, style = MaterialTheme.typography.titleSmall)
                                Text(
                                    "${folder.members.size} apps",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            TextButton(onClick = { renamingFolder = folder }) { Text("Rename") }
                            TextButton(onClick = { prefs.deleteFolder(folder.id) }) {
                                Text("Delete", color = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                }

                SectionTitle("Hidden apps")
                val hiddenApps = apps.filter { it.component in hidden }
                if (hiddenApps.isEmpty()) {
                    Text(
                        "None. Long-press an app → “Hide app” to hide it here (it still exists in your app drawer).",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    hiddenApps.forEach { entry ->
                        Row(
                            Modifier.fillMaxWidth().padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(entry.label, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                            TextButton(onClick = { prefs.setHidden(entry.component, false) }) {
                                Text("Unhide")
                            }
                        }
                    }
                }

                HorizontalDivider()

                // -- Search ---------------------------------------------------------
                SectionTitle("Search")
                SwitchRow(
                    title = "Web search fallback",
                    desc = "Offer a web search when no app matches",
                    checked = settings.webSearchInSearch,
                    onChange = { v -> prefs.updateSettings { it.copy(webSearchInSearch = v) } },
                )

                HorizontalDivider()

                // -- Appearance ------------------------------------------------------
                SectionTitle("Appearance")
                ChoiceRow(
                    label = "Theme",
                    options = listOf("Auto", "Light", "Dark"),
                    selected = when (settings.themeMode) {
                        ThemeMode.AUTO -> 0
                        ThemeMode.LIGHT -> 1
                        ThemeMode.DARK -> 2
                    },
                    onSelect = { idx ->
                        prefs.updateSettings {
                            it.copy(
                                themeMode = when (idx) {
                                    0 -> ThemeMode.AUTO
                                    1 -> ThemeMode.LIGHT
                                    else -> ThemeMode.DARK
                                }
                            )
                        }
                    },
                )
                SwitchRow(
                    title = "Tint from wallpaper",
                    desc = "Match the home screen colors to your wallpaper",
                    checked = settings.useWallpaperColors,
                    onChange = { v -> prefs.updateSettings { it.copy(useWallpaperColors = v) } },
                )
                SwitchRow(
                    title = "Dim wallpaper",
                    desc = "Darken/lighten the wallpaper slightly so text stays readable. Turn off for a fully clear wallpaper.",
                    checked = settings.dimWallpaperForReadability,
                    onChange = { v -> prefs.updateSettings { it.copy(dimWallpaperForReadability = v) } },
                )

                HorizontalDivider()

                SectionTitle("About")
                Text(
                    "Raccoonhead 1.0 — a minimal, one-list launcher in the spirit of Niagara, " +
                        "with an unlimited, resizable widget area (stack or pager), built-in clock/calendar/weather/battery/media/note widgets, " +
                        "inline folders, alphabet scrubbing and pop-up app shortcuts.\n\n" +
                        "Tips: long-press a built-in widget (or tap the pencil) to edit widgets; " +
                        "long-press an app for shortcuts, favorites, folders and hiding; swipe down on the widgets for notifications.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(12.dp))
                TextButton(onClick = { confirmReset = true }) {
                    Text("Reset launcher", color = MaterialTheme.colorScheme.error)
                }
                Spacer(Modifier.height(48.dp))
            }
        }
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text("Remove all widgets?") },
            text = { Text("Every widget on your home screen will be removed. App widgets will be unbound.") },
            confirmButton = {
                Button(onClick = {
                    onClearAllWidgets()
                    confirmClear = false
                }) { Text("Remove all") }
            },
            dismissButton = { TextButton(onClick = { confirmClear = false }) { Text("Cancel") } },
        )
    }
    if (confirmReset) {
        AlertDialog(
            onDismissRequest = { confirmReset = false },
            title = { Text("Reset Raccoonhead?") },
            text = { Text("This clears widgets, favorites, folders, hidden apps and settings, back to first-run defaults.") },
            confirmButton = {
                Button(onClick = {
                    onResetAll()
                    confirmReset = false
                    onBack()
                }) { Text("Reset") }
            },
            dismissButton = { TextButton(onClick = { confirmReset = false }) { Text("Cancel") } },
        )
    }
    renamingFolder?.let { folder ->
        var name by remember(folder.id) { mutableStateOf(folder.name) }
        AlertDialog(
            onDismissRequest = { renamingFolder = null },
            title = { Text("Rename folder") },
            text = {
                OutlinedTextField(value = name, onValueChange = { name = it }, singleLine = true)
            },
            confirmButton = {
                Button(onClick = {
                    if (name.isNotBlank()) prefs.upsertFolder(folder.copy(name = name.trim()))
                    renamingFolder = null
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { renamingFolder = null }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
        modifier = Modifier.padding(top = 18.dp, bottom = 6.dp),
    )
}

@Composable
private fun SwitchRow(title: String, desc: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(desc, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun ChoiceRow(label: String, options: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    Column(Modifier.padding(vertical = 6.dp)) {
        Text(label, style = MaterialTheme.typography.titleSmall)
        Spacer(Modifier.height(8.dp))
        Row(
            Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            options.forEachIndexed { idx, opt ->
                FilterChip(
                    selected = idx == selected,
                    onClick = { onSelect(idx) },
                    label = { Text(opt) },
                )
            }
        }
    }
}

@Composable
private fun GestureChoice(label: String, current: GestureAction, onSelect: (GestureAction) -> Unit) {
    val mapping = listOf(
        GestureAction.NONE to "Nothing",
        GestureAction.NOTIFICATIONS to "Notifications",
        GestureAction.QUICK_SETTINGS to "Quick settings",
        GestureAction.SEARCH to "Search",
        GestureAction.LOCK to "Lock screen",
        GestureAction.SCROLL_TOP to "Top of list",
    )
    ChoiceRow(
        label = label,
        options = mapping.map { it.second },
        selected = mapping.indexOfFirst { it.first == current }.coerceAtLeast(0),
        onSelect = { idx -> onSelect(mapping[idx].first) },
    )
}

@Composable
private fun SliderRow(label: String, value: Float, range: ClosedFloatingPointRange<Float>, display: String, onChange: (Float) -> Unit) {
    Column(Modifier.padding(vertical = 4.dp)) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(label, style = MaterialTheme.typography.titleSmall)
            Text(display, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Slider(value = value, onValueChange = onChange, valueRange = range)
    }
}

fun isDefaultLauncher(context: Context): Boolean {
    val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
    val resolved = try {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.packageManager.resolveActivity(intent, android.content.pm.PackageManager.ResolveInfoFlags.of(0))
        } else {
            @Suppress("DEPRECATION")
            context.packageManager.resolveActivity(intent, 0)
        }
    } catch (_: Exception) { null }
    return resolved?.activityInfo?.packageName == context.packageName
}

fun requestDefaultLauncher(context: Context) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        try {
            val rm = context.getSystemService(RoleManager::class.java)
            if (rm != null && rm.isRoleAvailable(RoleManager.ROLE_HOME)) {
                if (rm.isRoleHeld(RoleManager.ROLE_HOME)) {
                    Toast.makeText(context, "Raccoonhead already holds the Home role.", Toast.LENGTH_SHORT).show()
                    return
                }
                val intent = rm.createRequestRoleIntent(RoleManager.ROLE_HOME)
                context.startActivity(intent)
                return
            } else {
                Toast.makeText(
                    context,
                    "Home role unavailable on this device (rm=$rm, available=${rm?.isRoleAvailable(RoleManager.ROLE_HOME)}); falling back to system settings.",
                    Toast.LENGTH_LONG,
                ).show()
            }
        } catch (e: Exception) {
            Toast.makeText(context, "Role request failed: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }
    try {
        context.startActivity(Intent(Settings.ACTION_HOME_SETTINGS))
    } catch (e: Exception) {
        try {
            context.startActivity(
                Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        } catch (e2: Exception) {
            Toast.makeText(context, "Couldn't open any settings screen: ${e2.message}", Toast.LENGTH_LONG).show()
        }
    }
}

fun requestLockAdmin(context: Context) {
    val intent = Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN).apply {
        putExtra(
            DevicePolicyManager.EXTRA_DEVICE_ADMIN,
            ComponentName(context, LockReceiver::class.java)
        )
        putExtra(
            DevicePolicyManager.EXTRA_ADD_EXPLANATION,
            "Allow Raccoonhead to lock the screen when you double-tap the widget area."
        )
    }
    try { context.startActivity(intent) } catch (_: Exception) { }
}
