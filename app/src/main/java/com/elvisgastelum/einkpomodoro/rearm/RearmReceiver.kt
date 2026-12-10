package com.elvisgastelum.einkpomodoro.rearm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** Manifest stub: MVP-28 re-arms the session-end alarm after boot, app update and clock changes. */
class RearmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) = Unit
}
