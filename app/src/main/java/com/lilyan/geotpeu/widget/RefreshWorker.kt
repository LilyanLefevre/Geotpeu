package com.lilyan.geotpeu.widget

import android.content.Context
import androidx.glance.appwidget.updateAll
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.lilyan.geotpeu.data.AppGraph
import com.lilyan.geotpeu.domain.RefreshError
import java.util.concurrent.TimeUnit

class RefreshWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val result = AppGraph.get(applicationContext).repository.refresh()
        ChargeWidget().updateAll(applicationContext)
        val error = result.exceptionOrNull()
        return when {
            error == null -> Result.success()
            error is RefreshError.NotAuthenticated -> Result.failure() // inutile de réessayer
            error is RefreshError.RateLimited -> Result.success() // surtout ne pas insister
            runAttemptCount >= 2 -> Result.success() // le prochain cycle périodique prendra le relais
            else -> Result.retry()
        }
    }

    companion object {
        private const val PERIODIC = "charge_refresh_periodic"
        private const val NOW = "charge_refresh_now"

        private val network = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()

        /** 15 min, c'est le minimum de WorkManager. */
        fun schedule(context: Context) {
            val request = PeriodicWorkRequestBuilder<RefreshWorker>(15, TimeUnit.MINUTES)
                .setConstraints(network)
                .build()
            WorkManager.getInstance(context)
                .enqueueUniquePeriodicWork(PERIODIC, ExistingPeriodicWorkPolicy.KEEP, request)
        }

        fun runNow(context: Context) {
            val request = OneTimeWorkRequestBuilder<RefreshWorker>()
                .setConstraints(network)
                .build()
            WorkManager.getInstance(context)
                .enqueueUniqueWork(NOW, ExistingWorkPolicy.REPLACE, request)
        }

        fun cancel(context: Context) {
            WorkManager.getInstance(context).cancelUniqueWork(PERIODIC)
        }
    }
}
