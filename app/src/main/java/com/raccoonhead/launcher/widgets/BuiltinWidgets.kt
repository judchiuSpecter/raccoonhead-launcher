package com.raccoonhead.launcher.widgets

import android.Manifest
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.location.Location
import android.location.LocationManager
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.BatteryManager
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.raccoonhead.launcher.data.LauncherPrefs
import com.raccoonhead.launcher.notifications.RaccoonheadNotificationListenerService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun BuiltinWidgetContent(
    slotKind: String,
    config: String,
    prefs: LauncherPrefs,
    onEditNote: () -> Unit,
) {
    when (slotKind) {
        "CLOCK" -> ClockWidget(config)
        "CALENDAR" -> CalendarWidget()
        "WEATHER" -> WeatherWidget(prefs)
        "BATTERY" -> BatteryWidget()
        "NOW_PLAYING" -> NowPlayingWidget()
        "NOTE" -> NoteWidget(config) { onEditNote() }
    }
}

@Composable
private fun ClockWidget(style: String) {
    var now by remember { mutableStateOf(Date()) }
    LaunchedEffect(style) {
        while (true) {
            now = Date()
            delay(if (style == "analog") 1000L else 15_000L)
        }
    }
    when (style) {
        "analog" -> AnalogClock(now)
        "date" -> {
            val day = SimpleDateFormat("EEEE", Locale.getDefault()).format(now)
            val dateNum = SimpleDateFormat("d MMMM", Locale.getDefault()).format(now)
            val year = SimpleDateFormat("yyyy", Locale.getDefault()).format(now)
            Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center) {
                Text(day, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                Text("$dateNum $year", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Light)
            }
        }
        else -> {
            val time = SimpleDateFormat("HH:mm", Locale.getDefault()).format(now)
            val dateLine = SimpleDateFormat("EEEE, d MMM", Locale.getDefault()).format(now)
            Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center) {
                Text(time, fontSize = 52.sp, fontWeight = FontWeight.Light, lineHeight = 56.sp)
                Text(dateLine, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun AnalogClock(date: Date) {
    val cal = remember(date) { Calendar.getInstance().apply { time = date } }
    val hourColor = MaterialTheme.colorScheme.onSurface
    val accent = MaterialTheme.colorScheme.primary
    val hour = cal.get(Calendar.HOUR) + cal.get(Calendar.MINUTE) / 60f
    val minute = cal.get(Calendar.MINUTE) + cal.get(Calendar.SECOND) / 60f
    val second = cal.get(Calendar.SECOND).toFloat()
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.CenterStart) {
        Canvas(Modifier.size(110.dp)) {
            val r = size.minDimension / 2f
            val c = center
            drawCircle(color = hourColor, radius = r, center = c, style = Stroke(width = 3f))
            for (i in 0 until 12) {
                val a = (i * 30 - 90) * PI / 180
                val inner = r * 0.82f
                drawLine(
                    color = hourColor.copy(alpha = 0.55f),
                    start = Offset(c.x + (inner * cos(a)).toFloat(), c.y + (inner * sin(a)).toFloat()),
                    end = Offset(c.x + (r * 0.95f * cos(a)).toFloat(), c.y + (r * 0.95f * sin(a)).toFloat()),
                    strokeWidth = if (i % 3 == 0) 4f else 2f,
                )
            }
            fun hand(angleDeg: Float, len: Float, width: Float, color: Color) {
                val a = (angleDeg - 90) * PI / 180
                drawLine(
                    color = color,
                    start = c,
                    end = Offset(c.x + (len * cos(a)).toFloat(), c.y + (len * sin(a)).toFloat()),
                    strokeWidth = width,
                    cap = androidx.compose.ui.graphics.StrokeCap.Round,
                )
            }
            hand(hour * 30f, r * 0.5f, 7f, hourColor)
            hand(minute * 6f, r * 0.72f, 5f, hourColor)
            hand(second * 6f, r * 0.8f, 2.5f, accent)
            drawCircle(color = accent, radius = 6f, center = c)
        }
        Column(Modifier.padding(start = 130.dp)) {
            Text(
                SimpleDateFormat("HH:mm", Locale.getDefault()).format(date),
                style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Light
            )
            Text(
                SimpleDateFormat("EEEE, d MMM", Locale.getDefault()).format(date),
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun CalendarWidget() {
    val context = LocalContext.current
    val now = remember { Date() }
    val weekday = SimpleDateFormat("EEEE", Locale.getDefault()).format(now)
    val month = SimpleDateFormat("MMMM yyyy", Locale.getDefault()).format(now)
    Row(
        Modifier.fillMaxSize().clickable {
            val intent = Intent(Intent.ACTION_MAIN)
                .addCategory(Intent.CATEGORY_APP_CALENDAR)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            try {
                context.startActivity(intent)
            } catch (_: Exception) {
                try {
                    context.startActivity(
                        Intent(Intent.ACTION_VIEW, android.net.Uri.parse("content://com.android.calendar/time"))
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    )
                } catch (_: Exception) { }
            }
        },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(64.dp), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    SimpleDateFormat("MMM", Locale.getDefault()).format(now).uppercase(Locale.getDefault()),
                    style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    SimpleDateFormat("d", Locale.getDefault()).format(now),
                    fontSize = 34.sp, fontWeight = FontWeight.SemiBold, lineHeight = 36.sp
                )
            }
        }
        Spacer(Modifier.width(16.dp))
        Column {
            Text(weekday, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Text(month, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

private fun weatherLabel(code: Int): String = when (code) {
    0 -> "Clear"
    1, 2, 3 -> "Partly cloudy"
    45, 48 -> "Foggy"
    51, 53, 55, 56, 57 -> "Drizzle"
    61, 63, 65, 66, 67, 80, 81, 82 -> "Rainy"
    71, 73, 75, 77, 85, 86 -> "Snowy"
    95, 96, 99 -> "Thunderstorms"
    else -> "Unknown"
}

@Composable
private fun WeatherWidget(prefs: LauncherPrefs) {
    val context = LocalContext.current
    var temp by remember { mutableStateOf(prefs.weatherCache?.first) }
    var code by remember { mutableStateOf(prefs.weatherCache?.second ?: -1) }
    var error by remember { mutableStateOf<String?>(null) }
    var permissionTick by remember { mutableStateOf(0) }

    val permLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { permissionTick++ }

    LaunchedEffect(permissionTick) {
        val hasLoc = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
                PackageManager.PERMISSION_GRANTED
        if (!hasLoc) {
            error = "Location permission needed for weather"
            return@LaunchedEffect
        }
        val loc: Location? = try {
            val lm = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
            listOf(LocationManager.NETWORK_PROVIDER, LocationManager.PASSIVE_PROVIDER, LocationManager.GPS_PROVIDER)
                .firstNotNullOfOrNull { provider ->
                    try { lm.getLastKnownLocation(provider) } catch (_: Exception) { null }
                }
        } catch (_: Exception) { null }
        if (loc == null) {
            error = "No recent location - open Maps once, then retry"
            return@LaunchedEffect
        }
        val cached = prefs.weatherCache
        if (cached != null && System.currentTimeMillis() - cached.third < 30 * 60 * 1000) {
            temp = cached.first; code = cached.second; error = null
            return@LaunchedEffect
        }
        try {
            val result = withContext(Dispatchers.IO) {
                val url = URL(
                    "https://api.open-meteo.org/v1/forecast?latitude=${loc.latitude}&longitude=${loc.longitude}" +
                        "&current=temperature_2m,weather_code&timezone=auto"
                )
                val conn = (url.openConnection() as HttpURLConnection).apply {
                    connectTimeout = 8000; readTimeout = 8000; requestMethod = "GET"
                }
                val body = conn.inputStream.bufferedReader().use { it.readText() }
                val current = org.json.JSONObject(body).getJSONObject("current")
                current.getDouble("temperature_2m") to current.getInt("weather_code")
            }
            temp = result.first; code = result.second; error = null
            prefs.weatherCache = Triple(result.first, result.second, System.currentTimeMillis())
        } catch (e: Exception) {
            error = "Weather unavailable offline"
        }
    }

    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center) {
        if (error != null && temp == null) {
            Text(error!!, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            TextButton(onClick = {
                if (error!!.contains("permission", ignoreCase = true)) {
                    permLauncher.launch(Manifest.permission.ACCESS_COARSE_LOCATION)
                } else {
                    permissionTick++
                }
            }) { Text(if (error!!.contains("permission", ignoreCase = true)) "Grant location" else "Retry") }
        } else if (temp == null) {
            Text("Loading weather…", style = MaterialTheme.typography.bodyMedium)
        } else {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("${temp!!.toInt()}°", fontSize = 44.sp, fontWeight = FontWeight.Light)
                Spacer(Modifier.width(14.dp))
                Column {
                    Text(weatherLabel(code), style = MaterialTheme.typography.titleMedium)
                    Text("Open-Meteo", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
private fun BatteryWidget() {
    val context = LocalContext.current
    var level by remember { mutableStateOf(-1) }
    var charging by remember { mutableStateOf(false) }
    DisposableEffect(context) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(c: Context?, intent: Intent?) {
                val lvl = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
                val scale = intent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
                if (lvl >= 0 && scale > 0) level = (lvl * 100 / scale)
                val status = intent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
                charging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
                    status == BatteryManager.BATTERY_STATUS_FULL
            }
        }
        val filter = IntentFilter(Intent.ACTION_BATTERY_CHANGED)
        context.registerReceiver(receiver, filter)
        // Sticky broadcast also delivered on registration on most versions; read system property as backup.
        val sticky = context.registerReceiver(null, filter)
        if (sticky != null && level < 0) {
            val lvl = sticky.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
            val scale = sticky.getIntExtra(BatteryManager.EXTRA_SCALE, 100)
            if (lvl >= 0 && scale > 0) level = lvl * 100 / scale
        }
        onDispose {
            try { context.unregisterReceiver(receiver) } catch (_: Exception) { }
        }
    }
    Row(
        Modifier.fillMaxSize().clickable {
            try {
                context.startActivity(Intent(Settings.ACTION_BATTERY_SAVER_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            } catch (_: Exception) { }
        },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                if (level >= 0) "$level%" else "—",
                fontSize = 36.sp, fontWeight = FontWeight.Light
            )
            Text(
                if (charging) "Charging" else "Battery",
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Box(Modifier.width(110.dp)) {
            LinearProgressIndicator(
                progress = { (level.coerceAtLeast(0) / 100f) },
                modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)),
            )
        }
    }
}

private data class MediaItem(val title: String, val artist: String, val playing: Boolean, val art: Bitmap?, val packageName: String)

@Composable
private fun NowPlayingWidget() {
    val context = LocalContext.current
    var item by remember { mutableStateOf<MediaItem?>(null) }
    var hasListener by remember { mutableStateOf(false) }
    var controllerRef by remember { mutableStateOf<MediaController?>(null) }

    fun refresh() {
        val listenerEnabled = androidx.core.app.NotificationManagerCompat.getEnabledListenerPackages(context)
            .contains(ComponentName(context, RaccoonheadNotificationListenerService::class.java).flattenToString())
        hasListener = listenerEnabled
        if (!listenerEnabled) { item = null; return }
        try {
            val msm = context.getSystemService(Context.MEDIA_SESSION_SERVICE) as MediaSessionManager
            val controllers = msm.getActiveSessions(
                ComponentName(context, RaccoonheadNotificationListenerService::class.java)
            )
            val controller = controllers.firstOrNull { c ->
                c.playbackState?.state == PlaybackState.STATE_PLAYING ||
                    c.metadata?.getString(MediaMetadata.METADATA_KEY_TITLE) != null
            } ?: controllers.firstOrNull()
            controllerRef = controller
            if (controller == null) { item = null; return }
            val meta = controller.metadata
            val artBitmap: Bitmap? = meta?.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
                ?: meta?.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON)
            item = MediaItem(
                title = meta?.getString(MediaMetadata.METADATA_KEY_TITLE) ?: "Unknown track",
                artist = meta?.getString(MediaMetadata.METADATA_KEY_ARTIST)
                    ?: meta?.getString(MediaMetadata.METADATA_KEY_ALBUM) ?: "",
                playing = controller.playbackState?.state == PlaybackState.STATE_PLAYING,
                art = artBitmap,
                packageName = controller.packageName ?: "",
            )
        } catch (_: Exception) {
            item = null
        }
    }

    DisposableEffect(context) {
        refresh()
        val msm = context.getSystemService(Context.MEDIA_SESSION_SERVICE) as? MediaSessionManager
        val listener = MediaSessionManager.OnActiveSessionsChangedListener { refresh() }
        val comp = ComponentName(context, RaccoonheadNotificationListenerService::class.java)
        try { msm?.addOnActiveSessionsChangedListener(listener, comp) } catch (_: Exception) { }
        onDispose {
            try { msm?.removeOnActiveSessionsChangedListener(listener) } catch (_: Exception) { }
        }
    }
    LaunchedEffect(Unit) {
        while (true) {
            delay(3000)
            refresh()
        }
    }

    if (!hasListener) {
        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center) {
            Text("Now playing", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Text(
                "Enable notification access in Settings to show media here.",
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        return
    }
    val current = item
    if (current == null) {
        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center) {
            Text("Nothing playing", style = MaterialTheme.typography.titleMedium)
            Text("Play music and it will appear here.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        return
    }
    Row(
        Modifier.fillMaxSize().clickable {
            try {
                if (current.playing) controllerRef?.transportControls?.pause()
                else controllerRef?.transportControls?.play()
                delayRefresh(item, ::refresh)
            } catch (_: Exception) { }
        },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (current.art != null) {
            Image(
                bitmap = current.art.asImageBitmap(),
                contentDescription = null,
                modifier = Modifier.size(56.dp).clip(RoundedCornerShape(10.dp)),
                contentScale = ContentScale.Crop,
            )
        } else {
            Box(
                Modifier.size(56.dp).clip(RoundedCornerShape(10.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Filled.PlayArrow, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(32.dp))
            }
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(current.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, fontWeight = FontWeight.SemiBold)
            if (current.artist.isNotEmpty()) {
                Text(current.artist, style = MaterialTheme.typography.bodyMedium, maxLines = 1, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Text(if (current.playing) "❚❚" else "▶", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(end = 4.dp))
    }
}

private fun delayRefresh(@Suppress("UNUSED_PARAMETER") item: Any?, refresh: () -> Unit) {
    // Poll loop in the widget refreshes every 3s; immediate refresh helps feel.
    refresh()
}

@Composable
private fun NoteWidget(text: String, onEditNote: () -> Unit) {
    Box(Modifier.fillMaxSize().clickable { onEditNote() }) {
        Column {
            Text(
                text.ifBlank { "Tap to write a note…" },
                style = MaterialTheme.typography.bodyLarge,
                color = if (text.isBlank()) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}
