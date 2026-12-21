package com.raccoonhead.launcher.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.raccoonhead.launcher.data.AppEntry
import com.raccoonhead.launcher.data.Folder
import com.raccoonhead.launcher.data.IconStyle
import com.raccoonhead.launcher.data.ListAlignment

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun AppListRow(
    entry: AppEntry,
    settingsTextSizeSp: Float,
    rowHeightDp: Float = 44f,
    iconStyle: IconStyle,
    alignment: ListAlignment,
    indent: Boolean,
    isFavorite: Boolean,
    notificationCount: Int,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    val grayFilter = if (iconStyle == IconStyle.GRAYSCALE) {
        ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0f) })
    } else null

    Box(
        Modifier
            .fillMaxWidth()
            .height(rowHeightDp.dp)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(horizontal = if (indent) 44.dp else 8.dp),
        contentAlignment = if (alignment == ListAlignment.CENTER) Alignment.Center else Alignment.CenterStart,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (entry.icon != null) {
                Image(
                    bitmap = entry.icon,
                    contentDescription = null,
                    modifier = Modifier.size(30.dp).clip(RoundedCornerShape(8.dp)),
                    colorFilter = grayFilter,
                )
            } else {
                Box(
                    Modifier.size(30.dp).clip(RoundedCornerShape(8.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(entry.label.take(1).uppercase(), style = MaterialTheme.typography.labelLarge)
                }
            }
            Spacer(Modifier.width(14.dp))
            Text(
                entry.label,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                color = MaterialTheme.colorScheme.onBackground,
                style = TextStyle(
                    fontSize = settingsTextSizeSp.sp,
                    fontWeight = FontWeight.Medium,
                    shadow = androidx.compose.ui.graphics.Shadow(
                        color = Color.Black.copy(alpha = 0.35f),
                        offset = androidx.compose.ui.geometry.Offset(0f, 2f),
                        blurRadius = 6f,
                    ),
                ),
            )
            if (isFavorite) {
                Spacer(Modifier.width(8.dp))
                Text(
                    "★",
                    color = MaterialTheme.colorScheme.primary,
                    fontSize = 14.sp,
                )
            }
            if (notificationCount > 0) {
                Spacer(Modifier.width(10.dp))
                Box(
                    Modifier
                        .size(if (notificationCount > 1) 20.dp else 10.dp)
                        .clip(CircleShape)
                        .background(Color(0xFFFF6D3B)),
                    contentAlignment = Alignment.Center,
                ) {
                    if (notificationCount > 1) {
                        Text(
                            if (notificationCount > 9) "9+" else notificationCount.toString(),
                            color = Color.White,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun FolderListRow(
    folder: Folder,
    members: List<AppEntry>,
    expanded: Boolean,
    settingsTextSizeSp: Float,
    rowHeightDp: Float = 44f,
    alignment: ListAlignment,
    notificationCount: Int,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    Box(
        Modifier
            .fillMaxWidth()
            .height(rowHeightDp.dp)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(horizontal = 8.dp),
        contentAlignment = if (alignment == ListAlignment.CENTER) Alignment.Center else Alignment.CenterStart,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            // Mini 2x2 composite of member icons.
            Box(
                Modifier
                    .size(30.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.85f))
                    .padding(3.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    for (r in 0..1) {
                        Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                            for (c in 0..1) {
                                val idx = r * 2 + c
                                val member = members.getOrNull(idx)
                                Box(
                                    Modifier.size(11.dp).clip(RoundedCornerShape(3.dp))
                                        .background(MaterialTheme.colorScheme.surfaceVariant)
                                ) {
                                    if (member?.icon != null) {
                                        Image(
                                            bitmap = member.icon,
                                            contentDescription = null,
                                            modifier = Modifier.fillMaxWidth().height(11.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.width(14.dp))
            Text(
                folder.name,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                color = MaterialTheme.colorScheme.onBackground,
                style = TextStyle(
                    fontSize = settingsTextSizeSp.sp,
                    fontWeight = FontWeight.Medium,
                    shadow = androidx.compose.ui.graphics.Shadow(
                        color = Color.Black.copy(alpha = 0.35f),
                        offset = androidx.compose.ui.geometry.Offset(0f, 2f),
                        blurRadius = 6f,
                    ),
                ),
            )
            Spacer(Modifier.width(8.dp))
            Text(
                if (expanded) "▾" else "▸",
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.8f),
                fontSize = 14.sp,
            )
            if (notificationCount > 0) {
                Spacer(Modifier.width(10.dp))
                Box(
                    Modifier.size(10.dp).clip(CircleShape)
                        .background(Color(0xFFFF6D3B))
                )
            }
        }
    }
}

fun folderNotificationCount(folder: Folder, byPackage: Map<String, List<*>>): Int =
    folder.members.sumOf { comp ->
        val pkg = comp.substringBefore("/")
        byPackage[pkg]?.size ?: 0
    }
