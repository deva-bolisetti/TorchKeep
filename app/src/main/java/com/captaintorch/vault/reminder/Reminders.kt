package com.captaintorch.vault.reminder

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.captaintorch.vault.MainActivity
import com.captaintorch.vault.R
import com.captaintorch.vault.data.CreditCard
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * Card payment due reminders.
 *
 * The vault itself can't be read in the background (its key needs the user's fingerprint or screen lock),
 * so each card with a reminder keeps a minimal plain schedule here: card title, due day, days before.
 * No number, expiry or CVV. On the lock screen the notification hides even the title.
 */
object Reminders {
    private const val PREFS = "reminders"
    private const val KEY_ENTRIES = "entries"
    private const val KEY_FIRED = "fired"
    private const val CHANNEL = "due_dates"
    val NOTIFY_AT: LocalTime = LocalTime.of(10, 0)

    data class Entry(val id: String, val title: String, val dueDay: Int, val daysBefore: Int) {
        fun nextDue(today: LocalDate) = CreditCard(id = id, number = "", dueDay = dueDay).nextDue(today)!!
    }

    private fun prefs(c: Context) = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun entries(c: Context): List<Entry> {
        val arr = runCatching { JSONArray(prefs(c).getString(KEY_ENTRIES, "[]")) }.getOrDefault(JSONArray())
        return (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            Entry(o.getString("id"), o.getString("title"), o.getInt("dueDay"), o.getInt("daysBefore"))
        }
    }

    /** Call whenever the vault changes (while unlocked). */
    fun sync(c: Context, cards: List<CreditCard>) {
        val list = cards.filter { it.dueDay != null && it.remindDaysBefore != null }
            .map { Entry(it.id, it.title, it.dueDay!!, it.remindDaysBefore!!) }
        if (list == entries(c)) return
        val arr = JSONArray()
        list.forEach { e -> arr.put(JSONObject().put("id", e.id).put("title", e.title).put("dueDay", e.dueDay).put("daysBefore", e.daysBefore)) }
        prefs(c).edit().putString(KEY_ENTRIES, arr.toString()).apply()
        schedule(c)
    }

    fun clear(c: Context) {
        prefs(c).edit().clear().apply()
        schedule(c)
    }

    /** The dates (at [NOTIFY_AT]) when [e] should notify for its next due date: the reminder day and the due day. */
    private fun dates(e: Entry, today: LocalDate): List<LocalDate> {
        val due = e.nextDue(today)
        return listOf(due.minusDays(e.daysBefore.toLong()), due).distinct()
    }

    private fun firedKey(e: Entry, date: LocalDate) = "${e.id}@$date"

    private fun fired(c: Context): MutableSet<String> = prefs(c).getStringSet(KEY_FIRED, emptySet())!!.toMutableSet()

    /** Sets one inexact alarm for the earliest pending reminder (or now, if today's was missed while off). */
    fun schedule(c: Context) {
        val am = c.getSystemService(AlarmManager::class.java)
        val pi = PendingIntent.getBroadcast(
            c, 0, Intent(c, ReminderReceiver::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        am.cancel(pi)
        val zone = ZoneId.systemDefault()
        val now = System.currentTimeMillis()
        val today = LocalDate.now()
        val done = fired(c)
        val next = entries(c).flatMap { e ->
            // Look at this month's and next month's cycle so a reminder day before "today" isn't skipped
            (dates(e, today) + dates(e, today.plusDays(1))).distinct()
                .filter { !it.isBefore(today) && firedKey(e, it) !in done }
        }.minOfOrNull { d ->
            maxOf(d.atTime(NOTIFY_AT).atZone(zone).toInstant().toEpochMilli(), now + 5_000)
        } ?: return
        am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next, pi)
    }

    /** Posts whatever is due today and not yet shown, then schedules the next one. */
    fun fire(c: Context) {
        val today = LocalDate.now()
        if (java.time.LocalTime.now().isBefore(NOTIFY_AT)) { schedule(c); return }
        val done = fired(c)
        val fmt = DateTimeFormatter.ofPattern("EEE, d MMM")
        entries(c).forEach { e ->
            val due = e.nextDue(today)
            if (today !in dates(e, today) || firedKey(e, today) in done) return@forEach
            val days = java.time.temporal.ChronoUnit.DAYS.between(today, due)
            val body = when (days) {
                0L -> "Payment due today"
                1L -> "Payment due tomorrow · ${due.format(fmt)}"
                else -> "Payment due in $days days · ${due.format(fmt)}"
            }
            notify(c, e, body)
            done += firedKey(e, today)
        }
        // Keep the fired set small: only this cycle's keys matter
        val keep = done.filter { k -> runCatching { !LocalDate.parse(k.substringAfter('@')).isBefore(today.minusDays(40)) }.getOrDefault(false) }.toSet()
        prefs(c).edit().putStringSet(KEY_FIRED, keep).apply()
        schedule(c)
    }

    private fun notify(c: Context, e: Entry, body: String) {
        if (ContextCompat.checkSelfPermission(c, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        val nm = c.getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel(CHANNEL) == null) {
            nm.createNotificationChannel(NotificationChannel(CHANNEL, "Card due dates", NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = "Reminders before a credit card payment is due"
                lockscreenVisibility = NotificationCompat.VISIBILITY_PRIVATE
            })
        }
        val open = PendingIntent.getActivity(
            c, e.id.hashCode(), Intent(c, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_IMMUTABLE,
        )
        val public = NotificationCompat.Builder(c, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("TorchKeep")
            .setContentText("A card payment is due soon")
            .build()
        val n = NotificationCompat.Builder(c, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(e.title)
            .setContentText(body)
            .setContentIntent(open)
            .setAutoCancel(true)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setPublicVersion(public)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .build()
        runCatching { NotificationManagerCompat.from(c).notify(e.id.hashCode(), n) }
    }
}

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) = Reminders.fire(context)
}

/** Alarms are cleared on reboot, time change or app update; set the next one again. */
class RescheduleReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) = Reminders.schedule(context)
}
