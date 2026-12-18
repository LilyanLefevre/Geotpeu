package com.lilyan.geotpeu.data

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.lilyan.geotpeu.R
import com.lilyan.geotpeu.domain.ChargeAlert
import com.lilyan.geotpeu.domain.VehicleSnapshot
import com.lilyan.geotpeu.domain.chargeAlerts
import com.lilyan.geotpeu.ui.Format
import com.lilyan.geotpeu.ui.MainActivity

/** Notifications de charge (80 %, fin de charge), si l'utilisateur les a activées. */
class ChargeNotifier(private val context: Context, private val store: SessionStore) {

    suspend fun onNewSnapshot(previous: VehicleSnapshot?, current: VehicleSnapshot) {
        if (!store.current().chargeNotifications || !allowed()) return
        val alerts = chargeAlerts(previous, current, THRESHOLD)
        if (alerts.isEmpty()) return
        ensureChannel()
        val open = PendingIntent.getActivity(
            context, 0, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE,
        )
        alerts.forEach { alert ->
            val (id, title) = when (alert) {
                is ChargeAlert.ThresholdReached -> 1 to "Charge à ${alert.percent} %"
                ChargeAlert.Finished -> 2 to "Charge terminée"
            }
            val text = "${current.charge.soc.value} % · ${Format.km(current.charge.autonomy.km)} · relevé ${Format.stamp(current.charge.readAt)}"
            val n = NotificationCompat.Builder(context, CHANNEL)
                .setSmallIcon(R.drawable.ic_launcher_monochrome)
                .setContentTitle(title)
                .setContentText(text)
                .setContentIntent(open)
                .setAutoCancel(true)
                .setCategory(NotificationCompat.CATEGORY_STATUS)
                .build()
            @Suppress("MissingPermission") // vérifié par allowed()
            NotificationManagerCompat.from(context).notify(id, n)
        }
    }

    fun allowed(): Boolean = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    private fun ensureChannel() {
        val manager = context.getSystemService(NotificationManager::class.java)
        if (manager.getNotificationChannel(CHANNEL) == null) {
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL, "Charge", NotificationManager.IMPORTANCE_DEFAULT).apply {
                    description = "Charge à 80 % et fin de charge"
                }
            )
        }
    }

    companion object {
        const val THRESHOLD = 80
        private const val CHANNEL = "charge"
    }
}
