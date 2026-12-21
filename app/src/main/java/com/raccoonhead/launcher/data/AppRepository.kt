package com.raccoonhead.launcher.data

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.LauncherApps
import android.content.pm.PackageManager
import android.content.pm.ShortcutInfo
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import java.text.Collator
import java.util.Locale

data class ShortcutEntry(
    val id: String,
    val label: String,
    val icon: ImageBitmap?,
    val info: ShortcutInfo,
)

class AppRepository(private val context: Context) {
    private val pm: PackageManager = context.packageManager

    private val _apps = MutableStateFlow<List<AppEntry>>(emptyList())
    val apps: StateFlow<List<AppEntry>> = _apps

    private val _loaded = MutableStateFlow(false)
    val loaded: StateFlow<Boolean> = _loaded

    suspend fun load() {
        val result = withContext(Dispatchers.IO) { queryApps() }
        _apps.value = result
        _loaded.value = true
    }

    private fun queryApps(): List<AppEntry> {
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val infos = try {
            pm.queryIntentActivities(intent, PackageManager.MATCH_ALL)
        } catch (_: Exception) {
            try {
                @Suppress("DEPRECATION")
                pm.queryIntentActivities(intent, 0)
            } catch (_: Exception) {
                emptyList()
            }
        }
        val collator = Collator.getInstance(Locale.getDefault())
        val seen = HashSet<String>()
        val entries = infos.mapNotNull { ri ->
            val comp = ComponentName(ri.activityInfo.packageName, ri.activityInfo.name)
            val key = comp.flattenToString()
            if (!seen.add(key)) return@mapNotNull null
            val label = ri.loadLabel(pm)?.toString()?.trim().orEmpty()
                .ifEmpty { ri.activityInfo.packageName }
            val icon = loadIconBitmap(comp)
            AppEntry(
                component = key,
                packageName = comp.packageName,
                className = comp.className,
                label = label,
                icon = icon,
            )
        }
        return entries.sortedWith { a, b -> collator.compare(a.label, b.label) }
    }

    private fun loadIconBitmap(comp: ComponentName): ImageBitmap? {
        val drawable: Drawable = try {
            pm.getActivityIcon(comp)
        } catch (_: Exception) {
            try {
                pm.getApplicationIcon(comp.packageName)
            } catch (_: Exception) {
                return null
            }
        }
        return drawable.toBitmap(maxPx = 144)?.asImageBitmap()
    }

    fun launch(entry: AppEntry): Boolean {
        val intent = Intent(Intent.ACTION_MAIN)
            .addCategory(Intent.CATEGORY_LAUNCHER)
            .setComponent(ComponentName(entry.packageName, entry.className))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
        return try {
            context.startActivity(intent)
            true
        } catch (_: Exception) {
            false
        }
    }

    fun launchPackage(packageName: String): Boolean {
        val intent = pm.getLaunchIntentForPackage(packageName)
            ?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) ?: return false
        return try {
            context.startActivity(intent); true
        } catch (_: Exception) {
            false
        }
    }

    fun openAppInfo(packageName: String) {
        val intent = Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.parse("package:$packageName")
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try { context.startActivity(intent) } catch (_: Exception) { }
    }

    fun uninstall(packageName: String) {
        val pkgUri = Uri.parse("package:$packageName")
        val intent = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {
            Intent(Intent.ACTION_DELETE, pkgUri).apply {
                putExtra(Intent.EXTRA_RETURN_RESULT, true)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        } else {
            Intent(Intent.ACTION_UNINSTALL_PACKAGE, pkgUri).apply {
                putExtra(Intent.EXTRA_RETURN_RESULT, true)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }
        try {
            context.startActivity(intent)
        } catch (_: Exception) {
            // Fallback: open the app's system info page where the user can uninstall manually.
            openAppInfo(packageName)
        }
    }

    fun openAppNotificationSettings(packageName: String) {
        val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
            putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        try { context.startActivity(intent) } catch (_: Exception) { openAppInfo(packageName) }
    }

    fun shortcutsFor(packageName: String): List<ShortcutEntry> {
        val launcherApps = context.getSystemService(Context.LAUNCHER_APPS_SERVICE) as? LauncherApps
            ?: return emptyList()
        val user = android.os.Process.myUserHandle()
        val query = LauncherApps.ShortcutQuery().apply {
            setPackage(packageName)
            setQueryFlags(
                LauncherApps.ShortcutQuery.FLAG_MATCH_DYNAMIC or
                    LauncherApps.ShortcutQuery.FLAG_MATCH_MANIFEST or
                    LauncherApps.ShortcutQuery.FLAG_MATCH_PINNED
            )
        }
        val infos = try {
            launcherApps.getShortcuts(query, user) ?: emptyList()
        } catch (_: Exception) {
            emptyList()
        }
        return infos.filter { it.isEnabled }.take(8).map { info ->
            val icon = try {
                launcherApps.getShortcutIconDrawable(info, context.resources.displayMetrics.densityDpi)
                    ?.toBitmap(144)?.asImageBitmap()
            } catch (_: Exception) { null }
            ShortcutEntry(
                id = info.id,
                label = info.shortLabel?.toString() ?: info.longLabel?.toString() ?: info.id,
                icon = icon,
                info = info,
            )
        }
    }

    fun startShortcut(entry: ShortcutEntry) {
        val launcherApps = context.getSystemService(Context.LAUNCHER_APPS_SERVICE) as? LauncherApps ?: return
        try {
            launcherApps.startShortcut(
                entry.info,
                null,
                null
            )
        } catch (_: Exception) {
            // Fall back to launching the app itself.
            launchPackage(entry.info.`package`)
        }
    }
}

fun Drawable.toBitmap(maxPx: Int): Bitmap? {
    val w0 = intrinsicWidth.takeIf { it > 0 } ?: 144
    val h0 = intrinsicHeight.takeIf { it > 0 } ?: 144
    val scale = minOf(1f, maxPx.toFloat() / maxOf(w0, h0).toFloat())
    val w = (w0 * scale).toInt().coerceAtLeast(1)
    val h = (h0 * scale).toInt().coerceAtLeast(1)
    val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bmp)
    setBounds(0, 0, w, h)
    draw(canvas)
    return bmp
}
