package com.raccoonhead.launcher.ui

import android.graphics.Rect
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.raccoonhead.launcher.data.LauncherPrefs
import com.raccoonhead.launcher.data.LauncherSettings
import com.raccoonhead.launcher.data.WidgetKind
import com.raccoonhead.launcher.data.WidgetMode
import com.raccoonhead.launcher.data.WidgetSlot
import com.raccoonhead.launcher.widgets.BuiltinWidgetContent
import com.raccoonhead.launcher.widgets.WidgetHostManager
import com.raccoonhead.launcher.widgets.defaultHeightFor
import kotlin.math.roundToInt

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun WidgetSection(
    slots: List<WidgetSlot>,
    settings: LauncherSettings,
    hostManager: WidgetHostManager,
    prefs: LauncherPrefs,
    homeVisible: Boolean,
    editMode: Boolean,
    onEditModeChange: (Boolean) -> Unit,
    onDeleteSlot: (WidgetSlot) -> Unit,
    onAddWidgetClick: () -> Unit,
    onBoundsChanged: (Rect) -> Unit,
) {
    var editingNote by remember { mutableStateOf<WidgetSlot?>(null) }
    var selectedForTune by remember { mutableStateOf<String?>(null) }

    Box(
        Modifier
            .fillMaxWidth()
            .onGloballyPositioned { coords ->
                val r = coords.boundsInRoot()
                onBoundsChanged(
                    Rect(r.left.toInt(), r.top.toInt(), r.right.toInt(), r.bottom.toInt())
                )
            }
    ) {
        Column(Modifier.fillMaxWidth()) {
            if (slots.isNotEmpty()) {
                Row(
                    Modifier.fillMaxWidth().height(38.dp).padding(horizontal = 4.dp),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (editMode) {
                        TextButton(onClick = {
                            onEditModeChange(false)
                            selectedForTune = null
                        }) { Text("Done") }
                    } else {
                        IconButton(
                            onClick = onAddWidgetClick,
                            modifier = Modifier.size(36.dp).alpha(0.65f)
                        ) {
                            Icon(Icons.Filled.Add, contentDescription = "Add widget")
                        }
                        IconButton(
                            onClick = { onEditModeChange(true) },
                            modifier = Modifier.size(36.dp).alpha(0.65f)
                        ) {
                            Icon(Icons.Filled.Edit, contentDescription = "Edit widgets")
                        }
                    }
                }
                Spacer(Modifier.height(2.dp))
            }

            if (slots.isEmpty()) {
                EmptyWidgetsCard(onAddWidgetClick)
            } else if (settings.widgetMode == WidgetMode.PAGER) {
                val pagerState = rememberPagerState(pageCount = { slots.size })
                Column {
                    val pagerHeight = slots.maxOf { it.heightDp }.coerceAtLeast(120)
                    HorizontalPager(
                        state = pagerState,
                        modifier = Modifier.fillMaxWidth().height(pagerHeight.dp),
                        pageSpacing = settings.widgetSpacingDp.dp,
                    ) { page ->
                        val slot = slots[page]
                        WidgetCard(
                            slot = slot,
                            settings = settings,
                            hostManager = hostManager,
                            prefs = prefs,
                            homeVisible = homeVisible,
                            editMode = editMode,
                            isFirst = page == 0,
                            isLast = page == slots.lastIndex,
                            tuneOpen = selectedForTune == slot.id,
                            onToggleTune = {
                                selectedForTune = if (selectedForTune == slot.id) null else slot.id
                            },
                            onEnterEdit = { onEditModeChange(true) },
                            onMove = { delta -> prefs.moveWidget(slot.id, delta) },
                            onDelete = { onDeleteSlot(slot) },
                            onUpdate = { prefs.updateWidget(it) },
                            onEditNote = { editingNote = slot },
                        )
                    }
                    if (slots.size > 1) {
                        Row(
                            Modifier.fillMaxWidth().padding(top = 8.dp),
                            horizontalArrangement = Arrangement.Center,
                        ) {
                            slots.indices.forEach { i ->
                                val active = pagerState.currentPage == i
                                Box(
                                    Modifier
                                        .padding(horizontal = 3.dp)
                                        .size(if (active) 8.dp else 6.dp)
                                        .clip(CircleShape)
                                        .background(
                                            if (active) MaterialTheme.colorScheme.primary
                                            else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.3f)
                                        )
                                )
                            }
                        }
                    }
                }
            } else {
                Column(
                    verticalArrangement = Arrangement.spacedBy(settings.widgetSpacingDp.dp)
                ) {
                    slots.forEachIndexed { index, slot ->
                        key(slot.id) {
                            WidgetCard(
                                slot = slot,
                                settings = settings,
                                hostManager = hostManager,
                                prefs = prefs,
                                homeVisible = homeVisible,
                                editMode = editMode,
                                isFirst = index == 0,
                                isLast = index == slots.lastIndex,
                                tuneOpen = selectedForTune == slot.id,
                                onToggleTune = {
                                    selectedForTune = if (selectedForTune == slot.id) null else slot.id
                                },
                                onEnterEdit = { onEditModeChange(true) },
                                onMove = { delta -> prefs.moveWidget(slot.id, delta) },
                                onDelete = { onDeleteSlot(slot) },
                                onUpdate = { prefs.updateWidget(it) },
                                onEditNote = { editingNote = slot },
                            )
                        }
                    }
                }
            }

            if (editMode) {
                Spacer(Modifier.height(settings.widgetSpacingDp.dp))
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(64.dp)
                        .clip(RoundedCornerShape(settings.widgetCornerDp.dp))
                        .border(
                            1.5.dp,
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.7f),
                            RoundedCornerShape(settings.widgetCornerDp.dp)
                        )
                        .clickable { onAddWidgetClick() },
                    contentAlignment = Alignment.Center,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.Add, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Add widget", style = MaterialTheme.typography.titleSmall)
                    }
                }
            }
        }
    }

    editingNote?.let { slot ->
        var text by remember(slot.id) { mutableStateOf(slot.config) }
        AlertDialog(
            onDismissRequest = { editingNote = null },
            title = { Text("Edit note") },
            text = {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    placeholder = { Text("Write something…") },
                    minLines = 3,
                )
            },
            confirmButton = {
                Button(onClick = {
                    prefs.updateWidget(slot.copy(config = text))
                    editingNote = null
                }) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { editingNote = null }) { Text("Cancel") }
            },
        )
    }
}

@Composable
private fun EmptyWidgetsCard(onAddWidgetClick: () -> Unit) {
    Box(
        Modifier
            .fillMaxWidth()
            .height(120.dp)
            .clip(RoundedCornerShape(24.dp))
            .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.55f))
            .clickable { onAddWidgetClick() },
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(Icons.Filled.Add, contentDescription = null)
            Spacer(Modifier.height(6.dp))
            Text("Add a widget", style = MaterialTheme.typography.titleMedium)
            Text(
                "Clock, weather, calendar — or any app widget. Add as many as you like.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun WidgetCard(
    slot: WidgetSlot,
    settings: LauncherSettings,
    hostManager: WidgetHostManager,
    prefs: LauncherPrefs,
    homeVisible: Boolean,
    editMode: Boolean,
    isFirst: Boolean,
    isLast: Boolean,
    tuneOpen: Boolean,
    onToggleTune: () -> Unit,
    onEnterEdit: () -> Unit,
    onMove: (Int) -> Unit,
    onDelete: () -> Unit,
    onUpdate: (WidgetSlot) -> Unit,
    onEditNote: () -> Unit,
) {
    val corner = settings.widgetCornerDp.dp
    val widthDpTotal = LocalConfiguration.current.screenWidthDp

    Box(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 0.dp),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .fillMaxWidth(slot.widthFraction)
                .height(slot.heightDp.dp)
                .clip(RoundedCornerShape(corner))
                .then(
                    if (slot.kind == WidgetKind.SYSTEM) Modifier
                    else Modifier.combinedClickable(
                        onClick = {},
                        onLongClick = { onEnterEdit() },
                    )
                )
                .background(
                    when {
                        !settings.widgetCardBackground -> Color.Transparent
                        slot.kind == WidgetKind.SYSTEM -> MaterialTheme.colorScheme.surface.copy(alpha = 0.14f)
                        else -> MaterialTheme.colorScheme.surface.copy(alpha = 0.82f)
                    }
                )
                .then(
                    if (editMode) Modifier.border(
                        2.dp,
                        MaterialTheme.colorScheme.primary,
                        RoundedCornerShape(corner)
                    ) else Modifier
                )
        ) {
            // Content
            Box(
                Modifier
                    .fillMaxSize()
                    .then(if (slot.kind == WidgetKind.SYSTEM) Modifier else Modifier.padding(16.dp))
            ) {
                if (slot.kind == WidgetKind.SYSTEM) {
                    SystemWidgetContent(slot, hostManager, widthDpTotal)
                } else {
                    BuiltinWidgetContent(
                        slotKind = slot.kind.name,
                        config = slot.config,
                        prefs = prefs,
                        homeVisible = homeVisible,
                        onEditNote = onEditNote,
                    )
                }
            }

            if (slot.showLabel && slot.title.isNotBlank()) {
                Text(
                    slot.title,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.75f),
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(8.dp)
                        .background(
                            MaterialTheme.colorScheme.surface.copy(alpha = 0.55f),
                            RoundedCornerShape(6.dp)
                        )
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                )
            }

            if (editMode) {
                EditControlsOverlay(
                    slot = slot,
                    isFirst = isFirst,
                    isLast = isLast,
                    tuneOpen = tuneOpen,
                    onToggleTune = onToggleTune,
                    onMove = onMove,
                    onDelete = onDelete,
                    onUpdate = onUpdate,
                    onEditNote = onEditNote,
                    hostManager = hostManager,
                    modifier = Modifier.align(Alignment.TopEnd),
                )
            }
        }
    }
}

@Composable
private fun SystemWidgetContent(
    slot: WidgetSlot,
    hostManager: WidgetHostManager,
    screenWidthDp: Int,
) {
    val provider = remember(slot.appWidgetId) { hostManager.providerFor(slot.appWidgetId) }
    if (provider == null) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(
                "Widget unavailable\n(long-press widgets and tap ✕ to remove)",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        return
    }
    val widthDp = (screenWidthDp * slot.widthFraction).roundToInt().coerceAtLeast(40)
    key(slot.appWidgetId) {
        AndroidView(
            factory = {
                hostManager.createView(slot.appWidgetId, provider).also { view ->
                    hostManager.updateSize(view, widthDp, slot.heightDp)
                }
            },
            update = { view -> hostManager.updateSize(view, widthDp, slot.heightDp) },
            modifier = Modifier.fillMaxSize(),
        )
    }
}

@Composable
private fun EditControlsOverlay(
    slot: WidgetSlot,
    isFirst: Boolean,
    isLast: Boolean,
    tuneOpen: Boolean,
    onToggleTune: () -> Unit,
    onMove: (Int) -> Unit,
    onDelete: () -> Unit,
    onUpdate: (WidgetSlot) -> Unit,
    onEditNote: () -> Unit,
    hostManager: WidgetHostManager,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.padding(6.dp), horizontalAlignment = Alignment.End) {
        Row(
            Modifier
                .clip(RoundedCornerShape(20.dp))
                .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.92f))
                .padding(horizontal = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(
                onClick = { onMove(-1) }, enabled = !isFirst,
                modifier = Modifier.size(36.dp)
            ) {
                Icon(Icons.Filled.KeyboardArrowUp, contentDescription = "Move up")
            }
            IconButton(
                onClick = { onMove(1) }, enabled = !isLast,
                modifier = Modifier.size(36.dp)
            ) {
                Icon(Icons.Filled.KeyboardArrowDown, contentDescription = "Move down")
            }
            IconButton(onClick = onToggleTune, modifier = Modifier.size(36.dp)) {
                Icon(Icons.Filled.Edit, contentDescription = "Resize and options")
            }
            IconButton(onClick = onDelete, modifier = Modifier.size(36.dp)) {
                Icon(
                    Icons.Filled.Delete, contentDescription = "Remove widget",
                    tint = MaterialTheme.colorScheme.error
                )
            }
        }
        if (tuneOpen) {
            Spacer(Modifier.height(6.dp))
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
                contentColor = MaterialTheme.colorScheme.onSurface,
                shadowElevation = 6.dp,
                modifier = Modifier.width(260.dp),
            ) {
                Column(Modifier.padding(12.dp)) {
                    Text(
                        "Height: ${slot.heightDp}dp",
                        style = MaterialTheme.typography.labelLarge
                    )
                    Slider(
                        value = slot.heightDp.toFloat(),
                        onValueChange = { onUpdate(slot.copy(heightDp = it.roundToInt())) },
                        valueRange = 60f..320f,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(onClick = {
                            val next = when (slot.widthFraction) {
                                1f -> 0.75f
                                0.75f -> 0.5f
                                else -> 1f
                            }
                            onUpdate(slot.copy(widthFraction = next))
                        }) {
                            Text(widthLabel(slot.widthFraction))
                        }
                        TextButton(onClick = {
                            onUpdate(slot.copy(showLabel = !slot.showLabel))
                        }) {
                            Text(if (slot.showLabel) "Hide label" else "Show label")
                        }
                    }
                    if (slot.kind == WidgetKind.CLOCK) {
                        TextButton(onClick = {
                            val next = when (slot.config) {
                                "analog" -> "date"
                                "date" -> "digital"
                                else -> "analog"
                            }
                            onUpdate(slot.copy(config = next))
                        }) {
                            Text("Clock style: ${slot.config.ifBlank { "digital" }}")
                        }
                    }
                    if (slot.kind == WidgetKind.NOTE) {
                        TextButton(onClick = onEditNote) { Text("Edit note text") }
                    }
                    if (slot.kind == WidgetKind.SYSTEM) {
                        val provider = hostManager.providerFor(slot.appWidgetId)
                        if (provider != null) {
                            TextButton(onClick = {
                                onUpdate(slot.copy(heightDp = defaultHeightFor(provider)))
                            }) { Text("Reset to suggested size") }
                        }
                    }
                    TextButton(onClick = onToggleTune) {
                        Icon(Icons.Filled.Close, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Close")
                    }
                }
            }
        }
    }
}

private fun widthLabel(f: Float): String = when (f) {
    1f -> "Width: Full"
    0.75f -> "Width: ¾"
    else -> "Width: ½"
}
