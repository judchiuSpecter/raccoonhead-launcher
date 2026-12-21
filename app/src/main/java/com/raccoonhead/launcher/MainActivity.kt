package com.raccoonhead.launcher

import android.app.admin.DevicePolicyManager
import android.app.StatusBarManager
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Rect
import android.os.Bundle
import android.view.MotionEvent
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.lifecycle.lifecycleScope
import com.raccoonhead.launcher.data.AppRepository
import com.raccoonhead.launcher.data.GestureAction
import com.raccoonhead.launcher.data.LauncherEnv
import com.raccoonhead.launcher.data.LauncherPrefs
import com.raccoonhead.launcher.deviceadmin.LockReceiver
import com.raccoonhead.launcher.ui.RaccoonheadTheme
import com.raccoonhead.launcher.ui.HomeScreen
import com.raccoonhead.launcher.widgets.WidgetHostManager
import kotlinx.coroutines.launch
import kotlin.math.abs

class MainActivity : ComponentActivity() {

    private lateinit var env: LauncherEnv
    private var packageReceiverRegistered = false

    private val packageReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            lifecycleScope.launch { env.repo.load() }
        }
    }

    // --- gesture tracking state (activity-level, see dispatchTouchEvent) ---
    private var downX = 0f
    private var downY = 0f
    private var downTime = 0L
    private var gestureConsumed = false
    private var lastTapUpTime = 0L
    private var lastTapX = 0f
    private var lastTapY = 0f

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WALLPAPER)
        enableEdgeToEdge()

        val prefs = LauncherPrefs(applicationContext)
        val repo = AppRepository(applicationContext)
        val host = WidgetHostManager(this)
        env = LauncherEnv(
            activity = this,
            prefs = prefs,
            repo = repo,
            widgetHost = host,
        )

        setContent {
            val settings by prefs.settings.collectAsState()
            RaccoonheadTheme(settings = settings) {
                HomeScreen(env)
            }
        }

        lifecycleScope.launch { repo.load() }
    }

    override fun onStart() {
        super.onStart()
        env.widgetHost.start()
        registerPackageReceiver()
        env.appForeground.value = true
    }

    override fun onStop() {
        env.appForeground.value = false
        env.widgetHost.stop()
        unregisterPackageReceiver()
        super.onStop()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (::env.isInitialized) env.requestHomeReset()
    }

    private fun registerPackageReceiver() {
        if (packageReceiverRegistered) return
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_PACKAGE_ADDED)
            addAction(Intent.ACTION_PACKAGE_REMOVED)
            addAction(Intent.ACTION_PACKAGE_CHANGED)
            addAction(Intent.ACTION_PACKAGE_REPLACED)
            addDataScheme("package")
        }
        try {
            registerReceiver(packageReceiver, filter)
            packageReceiverRegistered = true
        } catch (_: Exception) { }
    }

    private fun unregisterPackageReceiver() {
        if (!packageReceiverRegistered) return
        try { unregisterReceiver(packageReceiver) } catch (_: Exception) { }
        packageReceiverRegistered = false
    }

    // -------------------------------------------------------------------------
    // Gestures.
    //
    // Compose's LazyColumn owns vertical scrolling, so swipe / double-tap
    // gestures on the home screen are intercepted here at dispatch level,
    // scoped to the widget area (swipe down / double tap) and the bottom
    // edge (swipe up), exactly as configured in Settings.
    // -------------------------------------------------------------------------
    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        if (!::env.isInitialized || !env.homeVisible.value) {
            return super.dispatchTouchEvent(ev)
        }
        val density = resources.displayMetrics.density
        val threshold = 110f * density
        val widgetBounds: Rect = env.widgetBounds
        val inWidgetArea = !widgetBounds.isEmpty &&
            ev.x >= widgetBounds.left && ev.x <= widgetBounds.right &&
            ev.y >= widgetBounds.top && ev.y <= widgetBounds.bottom
        val inBottomArea = ev.y > resources.displayMetrics.heightPixels * 0.72f
        val settings = env.prefs.settings.value

        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = ev.x; downY = ev.y; downTime = ev.eventTime
                gestureConsumed = false
            }
            MotionEvent.ACTION_MOVE -> {
                if (!gestureConsumed && ev.eventTime - downTime < 1200) {
                    val dx = ev.x - downX
                    val dy = ev.y - downY
                    val ady = abs(dy); val adx = abs(dx)
                    if (ady > threshold && ady > adx * 1.4f) {
                        if (dy > 0 && inWidgetAreaAtDown(inWidgetArea) && settings.swipeDownAction != GestureAction.NONE) {
                            performGesture(settings.swipeDownAction)
                            gestureConsumed = true
                        } else if (dy < 0 && (inBottomArea || inWidgetArea) && settings.swipeUpAction != GestureAction.NONE) {
                            performGesture(settings.swipeUpAction)
                            gestureConsumed = true
                        }
                    }
                }
                if (gestureConsumed) return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                if (!gestureConsumed && ev.actionMasked == MotionEvent.ACTION_UP &&
                    settings.doubleTapAction != GestureAction.NONE && inWidgetArea && !widgetBounds.isEmpty
                ) {
                    val now = ev.eventTime
                    val dx = ev.x - lastTapX; val dy = ev.y - lastTapY
                    if (now - lastTapUpTime in 1..350 &&
                        dx * dx + dy * dy < (48f * density) * (48f * density)
                    ) {
                        performGesture(settings.doubleTapAction)
                        lastTapUpTime = 0L
                    } else {
                        lastTapUpTime = now; lastTapX = ev.x; lastTapY = ev.y
                    }
                }
                if (gestureConsumed) {
                    gestureConsumed = false
                    return true
                }
            }
        }
        return super.dispatchTouchEvent(ev)
    }

    private fun inWidgetAreaAtDown(currentlyInWidgets: Boolean): Boolean = currentlyInWidgets

    private fun performGesture(action: GestureAction) {
        when (action) {
            GestureAction.NONE -> Unit
            GestureAction.NOTIFICATIONS -> expandPanel(expanded = true, quickSettings = false)
            GestureAction.QUICK_SETTINGS -> expandPanel(expanded = true, quickSettings = true)
            GestureAction.SEARCH -> env.showSearch.value = true
            GestureAction.LOCK -> lockNow()
            GestureAction.SCROLL_TOP -> env.requestHomeReset()
        }
    }

    private fun expandPanel(expanded: Boolean, quickSettings: Boolean) {
        if (!expanded) return
        try {
            val sb = getSystemService(StatusBarManager::class.java) ?: return
            val methodName = if (quickSettings) "expandSettingsPanel" else "expandNotificationsPanel"
            val method = sb.javaClass.getMethod(methodName)
            method.invoke(sb)
        } catch (_: Exception) {
            // Hidden API may be blocked on this Android version. The shade can
            // still be opened with the system gesture from the very top edge.
            try {
                Toast.makeText(
                    this,
                    if (quickSettings) "Swipe from the very top edge for quick settings"
                    else "Swipe from the very top edge for notifications",
                    Toast.LENGTH_SHORT
                ).show()
            } catch (_: Exception) { }
        }
    }

    private fun lockNow() {
        try {
            val dpm = getSystemService(DevicePolicyManager::class.java)
            val admin = ComponentName(this, LockReceiver::class.java)
            if (dpm != null && dpm.isAdminActive(admin)) {
                dpm.lockNow()
            } else {
                Toast.makeText(
                    this,
                    "Enable “lock permission” in Raccoonhead Settings → Gestures",
                    Toast.LENGTH_LONG
                ).show()
            }
        } catch (_: Exception) { }
    }
}
