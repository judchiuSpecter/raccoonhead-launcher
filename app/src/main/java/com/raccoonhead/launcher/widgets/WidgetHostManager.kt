package com.raccoonhead.launcher.widgets

import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetHostView
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity

/**
 * Thin wrapper around AppWidgetHost/AppWidgetManager.
 * Unlike single-widget launchers, we allocate as many ids as the user adds slots for.
 */
class WidgetHostManager(private val activity: ComponentActivity) {
    private val host = AppWidgetHost(activity, HOST_ID)
    private val manager: AppWidgetManager = AppWidgetManager.getInstance(activity)

    val context: Context get() = activity

    fun start() {
        try { host.startListening() } catch (_: Exception) { }
    }

    fun stop() {
        try { host.stopListening() } catch (_: Exception) { }
    }

    fun allocate(): Int = host.allocateAppWidgetId()

    fun delete(appWidgetId: Int) {
        if (appWidgetId <= 0) return
        try { host.deleteAppWidgetId(appWidgetId) } catch (_: Exception) { }
    }

    fun bindIfAllowed(appWidgetId: Int, provider: AppWidgetProviderInfo): Boolean =
        try { manager.bindAppWidgetIdIfAllowed(appWidgetId, provider.provider) }
        catch (_: Exception) { false }

    fun providerFor(appWidgetId: Int): AppWidgetProviderInfo? =
        try { manager.getAppWidgetInfo(appWidgetId) } catch (_: Exception) { null }

    fun installedProviders(): List<AppWidgetProviderInfo> =
        try { manager.installedProviders } catch (_: Exception) { emptyList() }

    fun createView(appWidgetId: Int, provider: AppWidgetProviderInfo): AppWidgetHostView {
        val view = host.createView(activity, appWidgetId, provider)
        view.setPadding(0, 0, 0, 0)
        return view
    }

    /** Tell the provider how big its host cell is (drives RemoteViews resizing where supported). */
    fun updateSize(view: AppWidgetHostView, widthDp: Int, heightDp: Int) {
        try {
            val options = Bundle().apply {
                putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, widthDp)
                putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, heightDp)
                putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, widthDp)
                putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, heightDp)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                view.updateAppWidgetSize(
                    options,
                    listOf(android.util.SizeF(widthDp.toFloat(), heightDp.toFloat()))
                )
            } else {
                view.updateAppWidgetSize(options, widthDp, heightDp, widthDp, heightDp)
            }
        } catch (_: Exception) { }
    }

    fun bindIntent(appWidgetId: Int, provider: AppWidgetProviderInfo): Intent =
        Intent(AppWidgetManager.ACTION_APPWIDGET_BIND).apply {
            putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
            putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER, provider.provider)
        }

    fun configureIntent(appWidgetId: Int, provider: AppWidgetProviderInfo): Intent =
        Intent(AppWidgetManager.ACTION_APPWIDGET_CONFIGURE).apply {
            component = provider.configure
            putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
        }

    companion object {
        private const val HOST_ID = 1024
    }
}

/** Default height for a freshly-added system widget, based on the provider's suggestion. */
fun defaultHeightFor(provider: AppWidgetProviderInfo): Int {
    val suggested = provider.minHeight
    return when {
        suggested <= 0 -> 140
        suggested < 80 -> 100
        suggested > 280 -> 280
        else -> suggested
    }
}

fun providerLabel(provider: AppWidgetProviderInfo, context: Context): String =
    try {
        provider.loadLabel(context.packageManager)
    } catch (_: Exception) {
        provider.provider.className.substringAfterLast('.')
    }
