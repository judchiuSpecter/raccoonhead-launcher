package com.raccoonhead.launcher.data

import android.graphics.Rect
import androidx.activity.ComponentActivity
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import com.raccoonhead.launcher.widgets.WidgetHostManager

/** Shared state/dependencies handed from MainActivity (gesture dispatch, lifecycle)
 *  into Compose (HomeScreen). */
class LauncherEnv(
    val activity: ComponentActivity,
    val prefs: LauncherPrefs,
    val repo: AppRepository,
    val widgetHost: WidgetHostManager,
) {
    val showSearch: MutableState<Boolean> = mutableStateOf(false)
    val homeVisible: MutableState<Boolean> = mutableStateOf(true)
    /** True only while this Activity is started/resumed (not backgrounded by Home/Recents
     *  or another app). Combined with screen/search state to compute [homeVisible]. */
    val appForeground: MutableState<Boolean> = mutableStateOf(true)
    val resetTick = mutableIntStateOf(0)

    /** Updated by the widget section; used to scope double-tap / swipe gestures. */
    @Volatile
    var widgetBounds: Rect = Rect()

    fun requestHomeReset() {
        showSearch.value = false
        resetTick.intValue += 1
    }
}
