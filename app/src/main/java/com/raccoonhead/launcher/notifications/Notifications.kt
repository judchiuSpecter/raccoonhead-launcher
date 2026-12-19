package com.raccoonhead.launcher.notifications

import android.app.Notification
import android.content.ComponentName
import android.content.Context
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import androidx.core.app.NotificationManagerCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

data class ActiveNotification(
    val key: String,
    val packageName: String,
    val title: String?,
    val text: String?,
    val postTime: Long,
)

/** Singleton store fed by the notification listener service. Empty when the
 *  user hasn't granted notification access - the UI degrades gracefully. */
object NotificationStore {
    private val _byPackage = MutableStateFlow<Map<String, List<ActiveNotification>>>(emptyMap())
    val byPackage: StateFlow<Map<String, List<ActiveNotification>>> = _byPackage

    @Volatile
    var listener: RaccoonheadNotificationListenerService? = null

    fun publish(list: List<ActiveNotification>) {
        _byPackage.value = list.groupBy { it.packageName }
    }

    fun dismiss(key: String) {
        try { listener?.cancelNotification(key) } catch (_: Exception) { }
    }

    fun isEnabled(context: Context): Boolean =
        NotificationManagerCompat.getEnabledListenerPackages(context)
            .contains(ComponentName(context, RaccoonheadNotificationListenerService::class.java).flattenToString())
}

class RaccoonheadNotificationListenerService : NotificationListenerService() {
    override fun onListenerConnected() {
        NotificationStore.listener = this
        refresh()
    }

    override fun onListenerDisconnected() {
        if (NotificationStore.listener === this) NotificationStore.listener = null
        NotificationStore.publish(emptyList())
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) = refresh()

    override fun onNotificationRemoved(sbn: StatusBarNotification?) = refresh()

    private fun refresh() {
        val actives = try {
            activeNotifications?.toList().orEmpty()
        } catch (_: Exception) {
            emptyList()
        }
        val mapped = actives
            .filter { sbn ->
                // Skip group summaries - they're duplicates of their children.
                (sbn.notification.flags and Notification.FLAG_GROUP_SUMMARY) == 0 &&
                    sbn.packageName != packageName
            }
            .map { sbn ->
                val extras = sbn.notification.extras
                ActiveNotification(
                    key = sbn.key,
                    packageName = sbn.packageName,
                    title = extras?.getCharSequence(Notification.EXTRA_TITLE)?.toString(),
                    text = extras?.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString()
                        ?: extras?.getCharSequence(Notification.EXTRA_TEXT)?.toString(),
                    postTime = sbn.postTime,
                )
            }
            .sortedByDescending { it.postTime }
        NotificationStore.publish(mapped)
    }
}
