package com.raccoonhead.launcher.ui

import android.app.Activity
import android.appwidget.AppWidgetProviderInfo
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.raccoonhead.launcher.data.AppEntry
import com.raccoonhead.launcher.data.FlatItem
import com.raccoonhead.launcher.data.Folder
import com.raccoonhead.launcher.data.HomeListBuilder
import com.raccoonhead.launcher.data.LauncherEnv
import com.raccoonhead.launcher.data.ListAlignment
import com.raccoonhead.launcher.data.WidgetKind
import com.raccoonhead.launcher.data.WidgetSlot
import com.raccoonhead.launcher.notifications.NotificationStore
import com.raccoonhead.launcher.widgets.defaultHeightFor
import com.raccoonhead.launcher.widgets.providerLabel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class Screen { HOME, SETTINGS }

private sealed class PopupTarget {
    data class App(val entry: AppEntry, val folderId: String?) : PopupTarget()
    data class FolderPopup(val folder: Folder, val members: List<AppEntry>) : PopupTarget()
}

@OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(env: LauncherEnv) {
    val context = env.activity
    val prefs = env.prefs
    val repo = env.repo
    val host = env.widgetHost

    val settings by prefs.settings.collectAsState()
    val widgets by prefs.widgets.collectAsState()
    val favorites by prefs.favorites.collectAsState()
    val hidden by prefs.hidden.collectAsState()
    val folders by prefs.folders.collectAsState()
    val launchCounts by prefs.launchCounts.collectAsState()
    val lastLaunched by prefs.lastLaunched.collectAsState()
    val apps by repo.apps.collectAsState()
    val loaded by repo.loaded.collectAsState()
    val notifsByPackage by NotificationStore.byPackage.collectAsState()

    var screen by remember { mutableStateOf(Screen.HOME) }
    var editWidgets by remember { mutableStateOf(false) }
    var showPicker by remember { mutableStateOf(false) }
    var expandedFolders by remember { mutableStateOf<Set<String>>(emptySet()) }
    var popup by remember { mutableStateOf<PopupTarget?>(null) }
    var folderPickerFor by remember { mutableStateOf<AppEntry?>(null) }
    var newFolderFor by remember { mutableStateOf<AppEntry?>(null) }
    var renamingFolder by remember { mutableStateOf<Folder?>(null) }
    var scrubLetter by remember { mutableStateOf<Char?>(null) }

    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()

    LaunchedEffect(Unit) {
        if (!loaded) repo.load()
    }
    LaunchedEffect(loaded, apps) {
        if (loaded && apps.isNotEmpty()) {
            prefs.prune(apps.map { it.component }.toSet())
        }
    }

    val tick by env.resetTick
    LaunchedEffect(tick) {
        if (tick > 0) {
            screen = Screen.HOME
            editWidgets = false
            showPicker = false
            popup = null
            listState.scrollToItem(0)
        }
    }

    val appForeground = env.appForeground.value
    DisposableEffect(screen, env.showSearch.value, appForeground) {
        env.homeVisible.value = appForeground && screen == Screen.HOME && !env.showSearch.value
        onDispose { }
    }

    BackHandler(enabled = screen == Screen.SETTINGS) { screen = Screen.HOME }
    BackHandler(enabled = showPicker) { showPicker = false }
    BackHandler(enabled = env.showSearch.value) { env.showSearch.value = false }
    BackHandler(enabled = popup != null) { popup = null }

    // ---- widget add / bind / configure flow ----------------------------------
    var pendingProvider by remember { mutableStateOf<AppWidgetProviderInfo?>(null) }
    var pendingWidgetId by remember { mutableStateOf(-1) }

    fun clearPending(deleteId: Boolean) {
        if (deleteId && pendingWidgetId > 0) host.delete(pendingWidgetId)
        pendingProvider = null
        pendingWidgetId = -1
    }

    fun finishAddSystemWidget() {
        val provider = pendingProvider ?: return
        val id = pendingWidgetId
        if (id <= 0) { clearPending(false); return }
        prefs.addWidget(
            WidgetSlot(
                kind = WidgetKind.SYSTEM,
                appWidgetId = id,
                providerComponent = provider.provider.flattenToString(),
                title = providerLabel(provider, context),
                heightDp = defaultHeightFor(provider),
            )
        )
        pendingProvider = null
        pendingWidgetId = -1
        showPicker = false
        editWidgets = true
    }

    val configureLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) finishAddSystemWidget()
        else {
            clearPending(deleteId = true)
            showPicker = false
        }
    }
    val bindLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val provider = pendingProvider
        if (result.resultCode == Activity.RESULT_OK && provider != null) {
            if (provider.configure != null) {
                configureLauncher.launch(host.configureIntent(pendingWidgetId, provider))
            } else {
                finishAddSystemWidget()
            }
        } else {
            clearPending(deleteId = true)
            showPicker = false
        }
    }

    fun addSystemWidget(provider: AppWidgetProviderInfo) {
        // Cancel a half-finished previous attempt, if any.
        clearPending(deleteId = true)
        val id = host.allocate()
        pendingProvider = provider
        pendingWidgetId = id
        if (host.bindIfAllowed(id, provider)) {
            if (provider.configure != null) {
                configureLauncher.launch(host.configureIntent(id, provider))
            } else {
                finishAddSystemWidget()
            }
        } else {
            bindLauncher.launch(host.bindIntent(id, provider))
        }
    }

    fun addBuiltin(kind: WidgetKind) {
        prefs.addWidget(
            WidgetSlot(
                kind = kind,
                title = kind.title,
                heightDp = builtinHeightFor(kind),
                config = if (kind == WidgetKind.CLOCK) "digital" else "",
            )
        )
        showPicker = false
        editWidgets = true
    }

    fun deleteWidget(slot: WidgetSlot) {
        if (slot.kind == WidgetKind.SYSTEM) host.delete(slot.appWidgetId)
        prefs.removeWidget(slot.id)
    }

    fun clearAllWidgets() {
        widgets.filter { it.kind == WidgetKind.SYSTEM }.forEach { host.delete(it.appWidgetId) }
        prefs.setWidgets(emptyList())
        editWidgets = false
    }

    fun launchApp(entry: AppEntry) {
        if (repo.launch(entry)) {
            prefs.recordLaunch(entry.component)
        }
    }

    // ---- derived home list -----------------------------------------------------
    val flat = remember(apps, favorites, hidden, folders, launchCounts, settings.sortMode, settings.pinnedFavorites, expandedFolders) {
        HomeListBuilder.build(
            apps = apps,
            favorites = favorites,
            hidden = hidden,
            folders = folders,
            launchCounts = launchCounts,
            sortMode = settings.sortMode,
            pinnedFavorites = settings.pinnedFavorites,
            expandedFolders = expandedFolders,
        )
    }
    val letterIndex = remember(flat) { HomeListBuilder.letterIndex(flat) }
    val letters = remember(letterIndex) {
        val present = letterIndex.keys
        val az = ('A'..'Z').filter { it in present }
        az + if ('#' in present) listOf('#') else emptyList()
    }

    val isDarkScheme = MaterialTheme.colorScheme.background.luminance() < 0.5f

    Box(Modifier.fillMaxSize()) {
        // Wallpaper scrim for readability (window itself is transparent,
        // so the system wallpaper shows through behind this).
        if (settings.dimWallpaperForReadability) {
            val scrimColor = if (isDarkScheme) Color.Black else Color.White
            Box(
                Modifier.fillMaxSize().background(
                    Brush.verticalGradient(
                        colors = listOf(
                            scrimColor.copy(alpha = 0.16f),
                            scrimColor.copy(alpha = 0.05f),
                            scrimColor.copy(alpha = 0.42f),
                        )
                    )
                )
            )
        }

        if (screen == Screen.SETTINGS) {
            SettingsScreen(
                prefs = prefs,
                settings = settings,
                apps = apps,
                hidden = hidden,
                folders = folders,
                onBack = { screen = Screen.HOME },
                onAddWidget = {
                    screen = Screen.HOME
                    showPicker = true
                },
                onEditWidgets = {
                    screen = Screen.HOME
                    editWidgets = true
                    scope.launch { listState.scrollToItem(0) }
                },
                onClearAllWidgets = { clearAllWidgets() },
                onResetAll = {
                    widgets.filter { it.kind == WidgetKind.SYSTEM }.forEach { host.delete(it.appWidgetId) }
                    prefs.resetAll()
                    editWidgets = false
                },
            )
        } else {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(
                    top = 8.dp,
                    bottom = if (settings.showSearchPill) 130.dp else 60.dp,
                    start = 16.dp,
                    end = 16.dp,
                ),
            ) {
                // Respect status bar
                item(key = "__topSpacer") {
                    Spacer(Modifier.windowInsetsPadding(WindowInsets.statusBars).height(4.dp))
                }
                itemsIndexed(
                    items = flat,
                    key = { _, item -> flatKey(item) },
                ) { _, item ->
                    when (item) {
                        FlatItem.Widgets -> {
                            WidgetSection(
                                slots = widgets,
                                settings = settings,
                                hostManager = host,
                                prefs = prefs,
                                homeVisible = env.homeVisible.value,
                                editMode = editWidgets,
                                onEditModeChange = { editWidgets = it },
                                onDeleteSlot = { deleteWidget(it) },
                                onAddWidgetClick = { showPicker = true },
                                onBoundsChanged = { env.widgetBounds = it },
                            )
                            Spacer(Modifier.height(16.dp))
                        }
                        is FlatItem.SectionHeader -> {
                            Text(
                                item.text.uppercase(),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.75f),
                                textAlign = if (settings.listAlignment == ListAlignment.CENTER) TextAlign.Center else TextAlign.Start,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 8.dp, vertical = 8.dp),
                            )
                        }
                        is FlatItem.AppRow -> {
                            val count = if (settings.notificationDots) {
                                notifsByPackage[item.entry.packageName]?.size ?: 0
                            } else 0
                            AppListRow(
                                entry = item.entry,
                                settingsTextSizeSp = settings.appTextSizeSp,
                                rowHeightDp = settings.rowHeightDp,
                                iconStyle = settings.iconStyle,
                                alignment = settings.listAlignment,
                                indent = item.inFolder != null,
                                isFavorite = item.isFavorite,
                                notificationCount = count,
                                onClick = { launchApp(item.entry) },
                                onLongClick = {
                                    popup = PopupTarget.App(item.entry, item.inFolder)
                                },
                            )
                        }
                        is FlatItem.FolderRow -> {
                            val pkgs = item.members.map { it.packageName }.toSet()
                            val count = if (settings.notificationDots) {
                                pkgs.sumOf { notifsByPackage[it]?.size ?: 0 }
                            } else 0
                            FolderListRow(
                                folder = item.folder,
                                members = item.members,
                                expanded = item.expanded,
                                settingsTextSizeSp = settings.appTextSizeSp,
                                rowHeightDp = settings.rowHeightDp,
                                alignment = settings.listAlignment,
                                notificationCount = count,
                                onClick = {
                                    expandedFolders = if (item.folder.id in expandedFolders) {
                                        expandedFolders - item.folder.id
                                    } else expandedFolders + item.folder.id
                                },
                                onLongClick = {
                                    popup = PopupTarget.FolderPopup(item.folder, item.members)
                                },
                            )
                        }
                        FlatItem.Footer -> {
                            Column(
                                Modifier.fillMaxWidth().padding(vertical = 28.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Text(
                                    "Raccoonhead",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f),
                                )
                                if (hidden.isNotEmpty()) {
                                    Spacer(Modifier.height(4.dp))
                                    Text(
                                        "${hidden.size} hidden app${if (hidden.size == 1) "" else "s"} — unhide in Settings",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f),
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (!loaded && apps.isEmpty()) {
                Column(
                    Modifier.fillMaxSize(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    CircularProgressIndicator()
                    Spacer(Modifier.height(16.dp))
                    Text("Loading apps…")
                }
            }

            // Alphabet scrubber
            if (settings.showAlphabetBar && letters.isNotEmpty()) {
                AlphabetBar(
                    letters = letters,
                    activeLetter = scrubLetter,
                    modifier = Modifier.align(Alignment.CenterEnd),
                    onScrub = { letter, instant ->
                        scrubLetter = letter
                        val idx = letterIndex[letter] ?: return@AlphabetBar
                        scope.launch {
                            if (instant) listState.scrollToItem(idx) else listState.animateScrollToItem(idx)
                        }
                    },
                    onScrubEnd = { scrubLetter = null },
                )
                AnimatedVisibility(
                    visible = scrubLetter != null,
                    enter = fadeIn() + slideInVertically(initialOffsetY = { it / 2 }),
                    exit = fadeOut(),
                    modifier = Modifier.align(Alignment.CenterEnd).padding(end = 52.dp),
                ) {
                    Box(
                        Modifier.size(58.dp).clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            scrubLetter?.toString() ?: "",
                            color = MaterialTheme.colorScheme.onPrimary,
                            fontSize = 26.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }

            // Search pill (+ settings shortcut)
            if (settings.showSearchPill) {
                Box(
                    Modifier
                        .align(Alignment.BottomCenter)
                        .windowInsetsPadding(WindowInsets.navigationBars)
                        .padding(bottom = 14.dp),
                ) {
                    Surface(
                        shape = RoundedCornerShape(28.dp),
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.88f),
                        contentColor = MaterialTheme.colorScheme.onSurface,
                        shadowElevation = 6.dp,
                        modifier = Modifier
                            .width(250.dp)
                            .clickable { env.showSearch.value = true },
                    ) {
                        Row(
                            Modifier.padding(start = 18.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.Filled.Search, contentDescription = null, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(10.dp))
                            Text("Search apps", modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                            IconButton(onClick = { screen = Screen.SETTINGS }, modifier = Modifier.size(36.dp)) {
                                Icon(Icons.Filled.Settings, contentDescription = "Raccoonhead settings", modifier = Modifier.size(20.dp))
                            }
                        }
                    }
                }
            }
        }

        // Search overlay
        AnimatedVisibility(
            visible = env.showSearch.value,
            enter = fadeIn() + slideInVertically(initialOffsetY = { it / 8 }),
            exit = fadeOut() + slideOutVertically(targetOffsetY = { it / 8 }),
        ) {
            SearchOverlay(
                apps = apps,
                hidden = hidden,
                favorites = favorites,
                lastLaunched = lastLaunched,
                prefs = prefs,
                showWebSearch = settings.webSearchInSearch,
                iconStyle = settings.iconStyle,
                onLaunch = { entry ->
                    launchApp(entry)
                    env.showSearch.value = false
                },
                onClose = { env.showSearch.value = false },
            )
        }

        // Widget picker
        if (showPicker) {
            WidgetPickerDialog(
                hostManager = host,
                onDismiss = { showPicker = false },
                onBuiltinPicked = { kind -> addBuiltin(kind) },
                onSystemPicked = { provider -> addSystemWidget(provider) },
            )
        }
    }

    // ---- popups & dialogs -------------------------------------------------------
    popup?.let { target ->
        when (target) {
            is PopupTarget.App -> {
                AppPopupSheet(
                    repo = repo,
                    entry = target.entry,
                    folderId = target.folderId,
                    isFavorite = target.entry.component in favorites,
                    previewsEnabled = settings.notificationPreview,
                    notifications = notifsByPackage[target.entry.packageName].orEmpty(),
                    onDismiss = { popup = null },
                    onToggleFavorite = {
                        prefs.toggleFavorite(target.entry.component)
                        popup = null
                    },
                    onHide = {
                        prefs.setHidden(target.entry.component, true)
                        popup = null
                    },
                    onPickFolder = {
                        popup = null
                        folderPickerFor = target.entry
                    },
                    onRemoveFromFolder = {
                        target.folderId?.let { prefs.moveToFolder(target.entry.component, null) }
                        popup = null
                    },
                    onLaunchShortcut = { shortcut ->
                        repo.startShortcut(shortcut)
                        prefs.recordLaunch(target.entry.component)
                        popup = null
                    },
                    onLaunchApp = {
                        launchApp(target.entry)
                        popup = null
                    },
                    onOpenAppInfo = {
                        repo.openAppInfo(target.entry.packageName)
                        popup = null
                    },
                    onUninstall = {
                        repo.uninstall(target.entry.packageName)
                        popup = null
                    },
                    onNotificationSettings = {
                        repo.openAppNotificationSettings(target.entry.packageName)
                        popup = null
                    },
                    onOpenSettings = {
                        popup = null
                        screen = Screen.SETTINGS
                    },
                )
            }
            is PopupTarget.FolderPopup -> {
                FolderPopupSheet(
                    folder = target.folder,
                    members = target.members,
                    onDismiss = { popup = null },
                    onRename = {
                        popup = null
                        renamingFolder = target.folder
                    },
                    onDeleteFolder = {
                        prefs.deleteFolder(target.folder.id)
                        expandedFolders = expandedFolders - target.folder.id
                        popup = null
                    },
                    onRemoveMember = { comp ->
                        prefs.moveToFolder(comp, null)
                        popup = null
                    },
                )
            }
        }
    }

    folderPickerFor?.let { entry ->
        val entryFolders = folders
        AlertDialog(
            onDismissRequest = { folderPickerFor = null },
            title = { Text("Add ${entry.label} to…") },
            text = {
                Column(Modifier.fillMaxWidth()) {
                    entryFolders.forEach { folder ->
                        val already = entry.component in folder.members
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable {
                                    prefs.moveToFolder(entry.component, folder.id)
                                    folderPickerFor = null
                                }
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(folder.name, modifier = Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
                            if (already) Text("✓", style = MaterialTheme.typography.titleMedium)
                        }
                    }
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable {
                                folderPickerFor = null
                                newFolderFor = entry
                            }
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("＋  New folder…", style = MaterialTheme.typography.titleSmall)
                    }
                }
            },
            confirmButton = { TextButton(onClick = { folderPickerFor = null }) { Text("Cancel") } },
        )
    }

    newFolderFor?.let { entry ->
        var name by remember(entry.component) { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { newFolderFor = null },
            title = { Text("New folder") },
            text = {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    placeholder = { Text("Folder name") },
                    singleLine = true,
                )
            },
            confirmButton = {
                Button(onClick = {
                    val trimmed = name.trim().ifBlank { "Folder" }
                    val folder = Folder(name = trimmed, members = listOf(entry.component))
                    prefs.upsertFolder(folder)
                    newFolderFor = null
                }) { Text("Create") }
            },
            dismissButton = { TextButton(onClick = { newFolderFor = null }) { Text("Cancel") } },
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

private fun flatKey(item: FlatItem): String = when (item) {
    FlatItem.Widgets -> "widgets"
    is FlatItem.SectionHeader -> "header-${item.text}"
    is FlatItem.AppRow -> "app-${item.entry.component}-${item.inFolder ?: "root"}"
    is FlatItem.FolderRow -> "folder-${item.folder.id}"
    FlatItem.Footer -> "footer"
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun AlphabetBar(
    letters: List<Char>,
    activeLetter: Char?,
    modifier: Modifier = Modifier,
    onScrub: (Char, Boolean) -> Unit,
    onScrubEnd: () -> Unit,
) {
    fun letterAt(y: Float, height: Int): Char {
        if (height <= 0 || letters.isEmpty()) return letters.firstOrNull() ?: '#'
        val idx = ((y / height) * letters.size).toInt().coerceIn(0, letters.lastIndex)
        return letters[idx]
    }

    Box(
        modifier
            .fillMaxHeight(0.6f)
            .width(32.dp)
            .padding(end = 2.dp)
    ) {
        Column(
            Modifier
                .fillMaxSize()
                .pointerInput(letters) {
                    detectDragGestures(
                        onDragStart = { offset -> onScrub(letterAt(offset.y, size.height), true) },
                        onDragEnd = { onScrubEnd() },
                        onDragCancel = { onScrubEnd() },
                    ) { change, _ ->
                        onScrub(letterAt(change.position.y, size.height), true)
                        change.consume()
                    }
                }
                .pointerInput(letters) {
                    detectTapGestures { offset ->
                        onScrub(letterAt(offset.y, size.height), false)
                        onScrubEnd()
                    }
                },
            verticalArrangement = Arrangement.SpaceBetween,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            letters.forEach { letter ->
                Text(
                    letter.toString(),
                    fontSize = if (letter == activeLetter) 13.sp else 10.sp,
                    fontWeight = if (letter == activeLetter) FontWeight.Bold else FontWeight.Normal,
                    color = if (letter == activeLetter) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AppPopupSheet(
    repo: com.raccoonhead.launcher.data.AppRepository,
    entry: AppEntry,
    folderId: String?,
    isFavorite: Boolean,
    previewsEnabled: Boolean,
    notifications: List<com.raccoonhead.launcher.notifications.ActiveNotification>,
    onDismiss: () -> Unit,
    onToggleFavorite: () -> Unit,
    onHide: () -> Unit,
    onPickFolder: () -> Unit,
    onRemoveFromFolder: () -> Unit,
    onLaunchShortcut: (com.raccoonhead.launcher.data.ShortcutEntry) -> Unit,
    onLaunchApp: () -> Unit,
    onOpenAppInfo: () -> Unit,
    onUninstall: () -> Unit,
    onNotificationSettings: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val shortcuts by produceState(initialValue = emptyList<com.raccoonhead.launcher.data.ShortcutEntry>(), entry.component) {
        value = withContext(Dispatchers.IO) { repo.shortcutsFor(entry.packageName) }
    }

    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp)
        ) {
            // Header
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (entry.icon != null) {
                    Image(
                        bitmap = entry.icon,
                        contentDescription = null,
                        modifier = Modifier.size(44.dp).clip(RoundedCornerShape(12.dp)),
                    )
                }
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(entry.label, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold, maxLines = 1)
                    Text(
                        entry.packageName,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                    )
                }
                if (isFavorite) {
                    Icon(
                        Icons.Filled.Star, contentDescription = "Favorite",
                        tint = MaterialTheme.colorScheme.primary,
                    )
                }
            }

            // Shortcuts
            if (shortcuts.isNotEmpty()) {
                Spacer(Modifier.height(18.dp))
                Text("Shortcuts", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(8.dp))
                Row(
                    Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    shortcuts.forEach { sc ->
                        Column(
                            Modifier.width(72.dp).clickable { onLaunchShortcut(sc) },
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Box(
                                Modifier.size(52.dp).clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.surfaceVariant),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (sc.icon != null) {
                                    Image(bitmap = sc.icon, contentDescription = null, modifier = Modifier.fillMaxSize().padding(10.dp))
                                } else {
                                    Text(sc.label.take(1).uppercase(), style = MaterialTheme.typography.titleMedium)
                                }
                            }
                            Spacer(Modifier.height(6.dp))
                            Text(
                                sc.label,
                                style = MaterialTheme.typography.labelSmall,
                                maxLines = 2,
                                textAlign = TextAlign.Center,
                            )
                        }
                    }
                }
            }

            // Notification previews
            if (previewsEnabled && notifications.isNotEmpty()) {
                Spacer(Modifier.height(18.dp))
                Text("Notifications", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(8.dp))
                notifications.take(4).forEach { n ->
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f))
                            .clickable {
                                NotificationStore.dismiss(n.key)
                                onLaunchApp()
                            }
                            .padding(12.dp)
                    ) {
                        if (!n.title.isNullOrBlank()) {
                            Text(n.title!!, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, maxLines = 1)
                        }
                        if (!n.text.isNullOrBlank()) {
                            Text(
                                n.text!!,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 3,
                            )
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                }
            } else if (previewsEnabled && notifications.isEmpty()) {
                // No active notifications - nothing to show, keep the sheet compact.
            }

            Spacer(Modifier.height(16.dp))

            PopupAction(if (isFavorite) "Remove from favorites" else "Add to favorites") { onToggleFavorite() }
            PopupAction(if (folderId != null) "Change folder…" else "Add to folder…") { onPickFolder() }
            if (folderId != null) {
                PopupAction("Remove from folder") { onRemoveFromFolder() }
            }
            PopupAction("Hide app") { onHide() }
            PopupAction("App info") { onOpenAppInfo() }
            PopupAction("Notifications settings") { onNotificationSettings() }
            PopupAction("Uninstall") { onUninstall() }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FolderPopupSheet(
    folder: Folder,
    members: List<AppEntry>,
    onDismiss: () -> Unit,
    onRename: () -> Unit,
    onDeleteFolder: () -> Unit,
    onRemoveMember: (String) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp)
        ) {
            Text(folder.name, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(4.dp))
            Text(
                "${members.size} apps — tap ✕ to take an app out of this folder",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(14.dp))
            members.forEach { member ->
                Row(
                    Modifier.fillMaxWidth().padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (member.icon != null) {
                        Image(
                            bitmap = member.icon, contentDescription = null,
                            modifier = Modifier.size(30.dp).clip(RoundedCornerShape(8.dp)),
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Text(member.label, modifier = Modifier.weight(1f), style = MaterialTheme.typography.titleSmall, maxLines = 1)
                    TextButton(onClick = { onRemoveMember(member.component) }) { Text("Remove") }
                }
            }
            Spacer(Modifier.height(10.dp))
            PopupAction("Rename folder") { onRename() }
            PopupAction("Delete folder (apps stay in list)") { onDeleteFolder() }
        }
    }
}

@Composable
private fun PopupAction(label: String, onClick: () -> Unit) {
    Text(
        label,
        style = MaterialTheme.typography.titleSmall,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable { onClick() }
            .padding(vertical = 12.dp, horizontal = 8.dp),
    )
}
