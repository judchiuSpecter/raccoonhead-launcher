package com.raccoonhead.launcher.deviceadmin

import android.app.admin.DeviceAdminReceiver
import android.content.Context
import android.content.Intent
import android.widget.Toast

/** Needed only for the optional double-tap-to-lock gesture. */
class LockReceiver : DeviceAdminReceiver() {
    override fun onEnabled(context: Context, intent: Intent) {
        Toast.makeText(context, "Double-tap to lock enabled", Toast.LENGTH_SHORT).show()
    }

    override fun onDisabled(context: Context, intent: Intent) {
        Toast.makeText(context, "Double-tap to lock disabled", Toast.LENGTH_SHORT).show()
    }
}
