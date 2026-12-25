package de.fembiond.app

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationManagerCompat
import de.fembiond.app.domain.MedicationNames
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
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
                // Name, Dosis und Schema der letzten zyklischen Phase übernehmen – sonst entstünde jedes Mal ein neuer Name
                val known = kotlinx.coroutines.withTimeoutOrNull(3000) { app.repository.data.filterNotNull().first() }?.medications.orEmpty()
                app.repository.saveMedication(MedicationNames.nextCyclicPhase(known, LocalDate.now()))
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
