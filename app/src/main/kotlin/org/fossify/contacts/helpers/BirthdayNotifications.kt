package org.fossify.contacts.helpers

import android.Manifest
import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.database.Cursor
import android.os.Build
import android.provider.ContactsContract
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import io.github.d4viddf.hyperisland_kit.HyperIslandNotification
import io.github.d4viddf.hyperisland_kit.HyperPicture
import io.github.d4viddf.hyperisland_kit.models.ImageTextInfoLeft
import io.github.d4viddf.hyperisland_kit.models.PicInfo
import io.github.d4viddf.hyperisland_kit.models.TextInfo
import org.fossify.contacts.R
import org.fossify.contacts.activities.ViewContactActivity
import org.fossify.contacts.receivers.BirthdayNotificationReceiver
import java.time.LocalDate
import java.time.ZoneId

object BirthdayNotifications {
    private const val CHANNEL_ID = "birthday_reminders"
    private const val ALARM_REQUEST_CODE = 41020
    private const val NOTIFICATION_ID_OFFSET = 42000
    private const val REMINDER_HOUR = 9
    private const val REMINDER_MINUTE = 0
    private const val HYPER_ISLAND_TIMEOUT_SECONDS = 300
    private const val HYPER_ISLAND_TIMEOUT_MILLIS = 300_000L
    private const val HYPER_ISLAND_ICON_KEY = "birthday_cake"
    private const val FOCUS_NOTIFICATION_EXTRA = "miui.focus.param"
    private const val ACTION_BIRTHDAY_CHECK = "org.fossify.contacts.action.BIRTHDAY_CHECK"

    fun setEnabled(context: Context, enabled: Boolean) {
        Config.newInstance(context).birthdayNotificationsEnabled = enabled
        if (enabled) {
            scheduleNextCheck(context)
        } else {
            cancel(context)
            NotificationManagerCompat.from(context).activeNotifications
                .filter { it.tag?.startsWith("birthday_reminder_") == true }
                .forEach { NotificationManagerCompat.from(context).cancel(it.tag, it.id) }
        }
    }

    fun scheduleNextCheck(context: Context) {
        if (!Config.newInstance(context).birthdayNotificationsEnabled) return
        val intent = Intent(context, BirthdayNotificationReceiver::class.java).setAction(ACTION_BIRTHDAY_CHECK)
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            ALARM_REQUEST_CODE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val now = LocalDate.now()
        var nextRun = now.atTime(REMINDER_HOUR, REMINDER_MINUTE).atZone(ZoneId.systemDefault())
        if (!nextRun.isAfter(java.time.ZonedDateTime.now())) {
            nextRun = now.plusDays(1).atTime(REMINDER_HOUR, REMINDER_MINUTE).atZone(ZoneId.systemDefault())
        }

        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, nextRun.toInstant().toEpochMilli(), pendingIntent)
    }

    fun cancel(context: Context) {
        val intent = Intent(context, BirthdayNotificationReceiver::class.java).setAction(ACTION_BIRTHDAY_CHECK)
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            ALARM_REQUEST_CODE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        (context.getSystemService(Context.ALARM_SERVICE) as AlarmManager).cancel(pendingIntent)
    }

    fun notifyTodaysBirthdays(context: Context) {
        if (!Config.newInstance(context).birthdayNotificationsEnabled || !hasNotificationPermission(context)) return
        createNotificationChannel(context)

        val birthdays = getTodaysBirthdays(context)
        birthdays.forEach { birthday ->
            val contactUri = ContentUris.withAppendedId(ContactsContract.Contacts.CONTENT_URI, birthday.contactId)
            val openContactIntent = Intent(context, ViewContactActivity::class.java).apply {
                action = Intent.ACTION_VIEW
                data = contactUri
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val contentIntent = PendingIntent.getActivity(
                context,
                birthday.contactId.toInt(),
                openContactIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val birthdayText = context.getString(R.string.birthday_today)
            val island = HyperIslandNotification.Builder(
                context,
                "contacts_birthday",
                context.getString(R.string.birthday_reminders)
            )
                .setBaseInfo(
                    title = birthday.displayName,
                    content = birthdayText,
                    pictureKey = HYPER_ISLAND_ICON_KEY
                )
                .setSmallIsland(HYPER_ISLAND_ICON_KEY)
                .setBigIslandInfo(
                    left = ImageTextInfoLeft(
                        type = 1,
                        picInfo = PicInfo(type = 1, pic = HYPER_ISLAND_ICON_KEY),
                        textInfo = TextInfo(title = birthday.displayName, content = birthdayText)
                    )
                )
                .setTimeout(HYPER_ISLAND_TIMEOUT_MILLIS)
                .setIslandConfig(timeout = HYPER_ISLAND_TIMEOUT_SECONDS, dismissible = true)
                .addPicture(HyperPicture(HYPER_ISLAND_ICON_KEY, context, R.drawable.ic_cake_vector))
            val notification = NotificationCompat.Builder(context, CHANNEL_ID)
                .addExtras(island.buildResourceBundle())
                .setSmallIcon(R.drawable.ic_cake_vector)
                .setContentTitle(birthday.displayName)
                .setContentText(context.getString(R.string.birthday_today))
                .setCategory(NotificationCompat.CATEGORY_EVENT)
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                .setAutoCancel(true)
                .setContentIntent(contentIntent)
                .build()
                .apply {
                    extras.putString(FOCUS_NOTIFICATION_EXTRA, island.buildJsonParam())
                }

            NotificationManagerCompat.from(context).notify(
                "birthday_reminder_${birthday.contactId}",
                NOTIFICATION_ID_OFFSET + birthday.contactId.toInt(),
                notification
            )
        }
    }

    private fun getTodaysBirthdays(context: Context): List<Birthday> {
        val hasContactsPermission = ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) ==
            PackageManager.PERMISSION_GRANTED
        if (!hasContactsPermission) {
            return emptyList()
        }

        val today = LocalDate.now()
        val birthdays = mutableListOf<Birthday>()
        val projection = arrayOf(
            ContactsContract.Data.CONTACT_ID,
            ContactsContract.Contacts.DISPLAY_NAME_PRIMARY,
            ContactsContract.CommonDataKinds.Event.START_DATE
        )
        val selection = "${ContactsContract.Data.MIMETYPE} = ? AND ${ContactsContract.CommonDataKinds.Event.TYPE} = ?"
        val selectionArgs = arrayOf(
            ContactsContract.CommonDataKinds.Event.CONTENT_ITEM_TYPE,
            ContactsContract.CommonDataKinds.Event.TYPE_BIRTHDAY.toString()
        )

        val cursor: Cursor? = context.contentResolver.query(
            ContactsContract.Data.CONTENT_URI,
            projection,
            selection,
            selectionArgs,
            null
        )
        cursor?.use {
            val idIndex = it.getColumnIndex(ContactsContract.Data.CONTACT_ID)
            val nameIndex = it.getColumnIndex(ContactsContract.Contacts.DISPLAY_NAME_PRIMARY)
            val dateIndex = it.getColumnIndex(ContactsContract.CommonDataKinds.Event.START_DATE)
            while (it.moveToNext()) {
                val dateParts = it.getString(dateIndex)?.split('-')?.filter(String::isNotBlank) ?: continue
                if (dateParts.size < 2) continue
                val month = dateParts[dateParts.size - 2].toIntOrNull() ?: continue
                val day = dateParts.last().toIntOrNull() ?: continue
                if (month != today.monthValue || day != today.dayOfMonth) continue

                val contactId = it.getLong(idIndex)
                val name = it.getString(nameIndex)?.takeIf(String::isNotBlank)
                    ?: context.getString(R.string.unknown_contact)
                birthdays.add(Birthday(contactId, name))
            }
        }
        return birthdays.distinctBy(Birthday::contactId)
    }

    private fun createNotificationChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                context.getString(R.string.birthday_notifications),
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = context.getString(R.string.birthday_notifications_description)
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            }
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            manager.createNotificationChannel(channel)
        }
    }

    private fun hasNotificationPermission(context: Context) =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED

    private data class Birthday(val contactId: Long, val displayName: String)
}
