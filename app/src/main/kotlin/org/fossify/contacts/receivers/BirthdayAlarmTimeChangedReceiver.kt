package org.fossify.contacts.receivers

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import org.fossify.contacts.helpers.BirthdayNotifications

class BirthdayAlarmTimeChangedReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        BirthdayNotifications.scheduleNextCheck(context)
    }
}
