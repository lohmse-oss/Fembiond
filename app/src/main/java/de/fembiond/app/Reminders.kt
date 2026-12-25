package de.fembiond.app

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import de.fembiond.app.domain.CycleEngine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import java.time.LocalDate
import java.time.LocalTime
import java.util.concurrent.TimeUnit

/**
 * Stündliche Prüfung; zur eingestellten Uhrzeit wird höchstens einmal täglich erinnert:
 * an fällige Einnahmen (zyklusbezogen) und an den GAD-7-Check.
 */
object Reminders {
    private const val CHANNEL = "reminders"

    fun schedule(context: Context) {
        val req = PeriodicWorkRequestBuilder<ReminderWorker>(1, TimeUnit.HOURS).build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork("reminders", ExistingPeriodicWorkPolicy.KEEP, req)
    }

    /** Zusätzliche Schaltfläche in einer Benachrichtigung. */
    data class Action(val label: String, val intent: PendingIntent)

    fun activityIntent(context: Context, route: String, requestCode: Int): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).putExtra(MainActivity.EXTRA_ROUTE, route)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        return PendingIntent.getActivity(context, requestCode, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    }

    fun notify(context: Context, id: Int, title: String, text: String, route: String, actions: List<Action> = emptyList()) {
        val nm = context.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CHANNEL, "Erinnerungen", NotificationManager.IMPORTANCE_DEFAULT))
        val pi = activityIntent(context, route, id)
        val b = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(pi)
            .setAutoCancel(true)
        actions.forEach { b.addAction(0, it.label, it.intent) }
        val n = b.build()
        val allowed = androidx.core.content.ContextCompat.checkSelfPermission(context, android.Manifest.permission.POST_NOTIFICATIONS) ==
            android.content.pm.PackageManager.PERMISSION_GRANTED
        if (allowed) runCatching { NotificationManagerCompat.from(context).notify(id, n) }
    }
}

/** Ab dieser Stunde wird morgens an eine gestern offen gebliebene Einnahme erinnert. */
private const val MORNING_HOUR = 8

class ReminderWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val app = applicationContext as FembiondApp
        val data = withTimeoutOrNull(20_000) { app.repository.data.filterNotNull().first() } ?: return Result.success()
        de.fembiond.app.widget.CycleWidget.refresh(applicationContext)
        val s = data.settings
        if (!s.reminderEnabled || !s.onboardingDone) return Result.success()
        val prefs = applicationContext.getSharedPreferences("reminders", Context.MODE_PRIVATE)
        val today = LocalDate.now()
        val hour = LocalTime.now().hour

        fun intakeAction(phaseId: Long, day: LocalDate, nid: Int) = android.app.PendingIntent.getBroadcast(
            applicationContext, nid,
            Intent(applicationContext, IntakeActionReceiver::class.java)
                .putExtra(IntakeActionReceiver.EXTRA_PHASE, phaseId)
                .putExtra(IntakeActionReceiver.EXTRA_DAY, day.toEpochDay())
                .putExtra(IntakeActionReceiver.EXTRA_NOTIFICATION, nid),
            android.app.PendingIntent.FLAG_IMMUTABLE or android.app.PendingIntent.FLAG_UPDATE_CURRENT,
        )

        // Am Morgen: Ist die Einnahme von gestern offen geblieben? Dann einmal nachfragen – mit Abhaken direkt aus der Meldung.
        if (hour >= MORNING_HOUR && prefs.getLong("lastOpen", -1) != today.toEpochDay()) {
            prefs.edit().putLong("lastOpen", today.toEpochDay()).apply()
            val yesterday = today.minusDays(1)
            de.fembiond.app.domain.IntakePlan.openOn(data.medications, data.summary, data.intakes, yesterday).forEach { d ->
                val m = d.phase ?: return@forEach
                val nid = 1500 + m.id.toInt()
                Reminders.notify(applicationContext, nid, "Einnahme gestern noch offen", "${m.displayName()}: Falls du sie genommen hast, kannst du sie hier abhaken.", Routes.HOME,
                    listOf(Reminders.Action("Gestern eingenommen", intakeAction(m.id, yesterday, nid))))
            }
        }

        if (hour != s.reminderHour) return Result.success()
        if (prefs.getLong("last", -1) == today.toEpochDay()) return Result.success()
        prefs.edit().putLong("last", today.toEpochDay()).apply()

        de.fembiond.app.domain.IntakePlan.openOn(data.medications, data.summary, data.intakes, today).forEach { d ->
            val m = d.phase ?: return@forEach
            val nid = 1000 + m.id.toInt()
            Reminders.notify(applicationContext, nid, "Einnahme: ${m.name}", "Heute laut Schema fällig (${m.scheduleLabel()}).", Routes.HOME,
                listOf(Reminders.Action("Eingenommen", intakeAction(m.id, today, nid))))
        }
        val cur = data.summary.current
        if (cur != null && cur.cycleDay == 14 && data.progesteronePhaseMissing &&
            data.settings.progesteroneAskDismissedCycleStart != cur.cycleStart.toEpochDay()
        ) {
            val nid = 5000
            val yes = android.app.PendingIntent.getBroadcast(
                applicationContext, nid,
                Intent(applicationContext, ProgesteroneActionReceiver::class.java)
                    .putExtra(ProgesteroneActionReceiver.EXTRA_NOTIFICATION, nid),
                android.app.PendingIntent.FLAG_IMMUTABLE or android.app.PendingIntent.FLAG_UPDATE_CURRENT,
            )
            val next = de.fembiond.app.domain.MedicationNames.nextCyclicPhase(data.medications, today)
            Reminders.notify(applicationContext, nid, "Zyklustag 14",
                "Neue Behandlungsphase mit ${next.name} beginnen (${next.scheduleLabel()})?", Routes.HOME,
                listOf(Reminders.Action("Ja, anlegen", yes)))
        }
        val risks = de.fembiond.app.domain.StressForecast.upcoming(data.summary, data.events, data.episodes, data.occurrences, today, 1)
        data.events.filter { it.date == today.plusDays(1) }.forEach { e ->
            val risk = risks.firstOrNull { it.event.id == e.id }
            val text = if (risk != null) "Gut vorbereiten: ${risk.factors.first()}. ${risk.tips.first()}."
            else "Plane Pausen ein und nimm dir mit, was dir sonst hilft. Unruhe kannst du direkt in der App festhalten."
            Reminders.notify(applicationContext, 3000 + e.id.toInt(), "Morgen: ${e.displayName}", text, Routes.EVENTS,
                listOf(Reminders.Action("Unruhe erfassen", Reminders.activityIntent(applicationContext, Routes.unrest(e.id), 3500 + e.id.toInt()))))
        }
        if (s.weeklyReview && de.fembiond.app.domain.WeeklyReviewBuilder.isReviewDay(today)) {
            val review = de.fembiond.app.domain.WeeklyReviewBuilder.build(data.summary, data.occurrences, data.episodes, data.events, today)
            val name = data.profile?.name?.let { "$it, dein" } ?: "Dein"
            Reminders.notify(applicationContext, 4000, "$name Wochenrückblick", de.fembiond.app.domain.WeeklyReviewBuilder.shortText(review), Routes.WEEKLY)
        }
        if (data.mrsDue && data.occurrences.size > 3) {
            Reminders.notify(applicationContext, 2001, "Menopause-Fragebogen", "Die MRS-Fragen sind wieder dran (11 kurze Fragen).", Routes.MRS)
        }
        if (data.gadDue && data.occurrences.size > 3) {
            Reminders.notify(applicationContext, 2000, "Kurzer Angst-Check", "Der GAD-7-Fragebogen ist wieder dran (7 Fragen).", Routes.GAD)
        }
        return Result.success()
    }
}
