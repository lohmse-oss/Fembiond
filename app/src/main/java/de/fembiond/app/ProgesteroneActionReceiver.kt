package de.fembiond.app

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationManagerCompat
import de.fembiond.app.domain.MedicationPhase
import de.fembiond.app.domain.ScheduleType
import kotlinx.coroutines.launch
import java.time.LocalDate

/** Aktion „Ja, anlegen“ aus der Progesteron-Erinnerung an Zyklustag 14. */
class ProgesteroneActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val notificationId = intent.getIntExtra(EXTRA_NOTIFICATION, 0)
        val app = context.applicationContext as FembiondApp
        val pending = goAsync()
        app.scope.launch {
            try {
                app.repository.saveMedication(
                    MedicationPhase(
                        name = "Progesteron", form = "oral", dose = "", schedule = ScheduleType.CYCLIC,
                        cycleDayFrom = 14, cycleDayTo = 25, start = LocalDate.now(),
                        note = "12 Tage ab Zyklustag 14, danach Neubefund",
                    )
                )
                NotificationManagerCompat.from(context).cancel(notificationId)
                de.fembiond.app.widget.CycleWidget.refresh(context)
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        const val EXTRA_NOTIFICATION = "notificationId"
    }
}
