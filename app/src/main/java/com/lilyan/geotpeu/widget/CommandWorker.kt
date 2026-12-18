package com.lilyan.geotpeu.widget

import android.content.Context
import androidx.glance.GlanceId
import androidx.glance.action.ActionParameters
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.updateAll
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.lilyan.geotpeu.data.AppGraph
import com.lilyan.geotpeu.domain.VehicleCommand
import com.lilyan.geotpeu.ui.Format
import kotlinx.coroutines.delay

/** Bouton du widget → commande envoyée en arrière-plan (le widget ne peut pas attendre la voiture). */
class WidgetCommandAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val name = parameters[COMMAND] ?: return
        AppGraph.get(context).store.update { it.copy(lastCommand = "${Format.commandName(name)} · envoi…") }
        ChargeWidget().updateAll(context)
        WorkManager.getInstance(context).enqueueUniqueWork(
            "widget_command",
            ExistingWorkPolicy.KEEP, // une commande à la fois
            OneTimeWorkRequestBuilder<CommandWorker>()
                .setInputData(workDataOf(KEY to name))
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .build(),
        )
    }

    companion object {
        val COMMAND = ActionParameters.Key<String>("command")
        const val KEY = "command"
    }
}

class CommandWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val name = inputData.getString(WidgetCommandAction.KEY) ?: return Result.failure()
        val command = commandOf(name) ?: return Result.failure()
        val graph = AppGraph.get(applicationContext)
        val label = Format.commandName(name)
        val result = graph.control.send(command)
        val text = result.fold({ Format.commandDone(command) }, { "$label · ${it.message ?: "échec"}" })
        graph.store.update { it.copy(lastCommand = "$text · ${Format.clock(java.time.Instant.now())}") }
        ChargeWidget().updateAll(applicationContext)
        // La voiture remonte son nouvel état après quelques secondes.
        if (result.isSuccess) {
            delay(10_000)
            graph.repository.refresh()
            ChargeWidget().updateAll(applicationContext)
        }
        return Result.success() // jamais de nouvel essai automatique d'une commande
    }

    companion object {
        fun commandOf(name: String): VehicleCommand? = when (name) {
            "StartClimate" -> VehicleCommand.StartClimate
            "StopClimate" -> VehicleCommand.StopClimate
            "StartCharge" -> VehicleCommand.StartCharge
            "StopCharge" -> VehicleCommand.StopCharge
            "Lock" -> VehicleCommand.Lock
            else -> null // pas de déverrouillage depuis l'écran d'accueil
        }
    }
}
