package org.fossify.contacts.receivers

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import org.fossify.commons.helpers.ensureBackgroundThread
import org.fossify.contacts.extensions.checkAndBackupContactsOnBoot
import org.fossify.contacts.helpers.BirthdayNotifications

class BootCompletedReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        BirthdayNotifications.scheduleNextCheck(context)
        ensureBackgroundThread {
            context.apply {
                checkAndBackupContactsOnBoot()
            }
        }
    }
}
