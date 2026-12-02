package com.safetrack.app.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.safetrack.app.service.EmergencyTrigger
import com.safetrack.app.util.Constants
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

/** Actions des notifications : annuler le décompte, ou déclencher un SOS depuis la notification de protection. */
@AndroidEntryPoint
class TriggerActionReceiver : BroadcastReceiver() {

    @Inject lateinit var emergencyTrigger: EmergencyTrigger

    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            Constants.ACTION_CANCEL_COUNTDOWN -> emergencyTrigger.cancel()
            Constants.ACTION_SOS_FROM_NOTIFICATION -> emergencyTrigger.request(Constants.TYPE_MANUEL)
        }
    }
}
