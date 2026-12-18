package org.fossify.contacts.receivers

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import org.fossify.commons.helpers.ensureBackgroundThread
import org.fossify.contacts.helpers.BirthdayNotifications

class BirthdayNotificationReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pendingResult = goAsync()
        ensureBackgroundThread {
            try {
                BirthdayNotifications.notifyTodaysBirthdays(context)
            } finally {
                try {
                    BirthdayNotifications.scheduleNextCheck(context)
                } finally {
                    pendingResult.finish()
                }
            }
        }
    }
}
