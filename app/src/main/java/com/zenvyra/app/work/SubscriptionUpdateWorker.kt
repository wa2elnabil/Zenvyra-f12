package com.zenvyra.app.work

import android.content.Context
import android.util.Log
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.zenvyra.app.ZenvyraApp
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException

/**
 * Background subscription automation:
 *   Fetch → (optional) Latency test → (optional) Prune dead → (optional) Sort
 *
 * Scheduling is driven by [VpnSettings.autoUpdateHours] and per-subscription
 * `updateIntervalHours`. Custom headers (User-Agent, X-HWID, …) are applied
 * during fetch via [com.zenvyra.app.data.net.HeaderText].
 */
class SubscriptionUpdateWorker(
    context: Context,
    params: WorkerParameters
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val container = runCatching { (applicationContext as ZenvyraApp).container }.getOrNull()
            ?: return Result.success()
        val settings = container.store.settings.value
        val now = System.currentTimeMillis()
        val globalHours = settings.autoUpdateHours
        val forceAll = inputData.getBoolean(KEY_FORCE_ALL, false)
        if (!forceAll && globalHours <= 0) return Result.success()

        val due = container.store.subscriptions.value
            .filterNot { it.isManual }
            .filter { subscription ->
                if (forceAll) return@filter true
                val effectiveHours = subscription.updateIntervalHours.takeIf { it > 0 } ?: globalHours
                if (effectiveHours <= 0) return@filter false
                now - subscription.updatedAt >= TimeUnit.HOURS.toMillis(effectiveHours.toLong())
            }

        if (due.isEmpty()) {
            Log.i(TAG, "pipeline: no subscriptions due")
            return Result.success()
        }

        var failures = 0
        var successes = 0
        for (subscription in due) {
            // ---- Stage 1: Fetch ----
            val refreshed = try {
                container.subscriptionRepository.refreshSubscription(subscription.id)
                true
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                Log.w(TAG, "fetch failed for ${subscription.remark}: ${error.message}")
                failures++
                false
            }
            if (!refreshed) continue
            successes++

            // ---- Stages 2–4: Latency test → prune → sort (settings-gated) ----
            try {
                val protectedId = container.store.selectedProfile()?.id
                    .takeIf { container.vpnController.status.value.isActive }
                val summary = container.postUpdatePipeline.run(
                    subscription.id,
                    settings,
                    protectedId
                )
                if (summary != null) {
                    Log.i(
                        TAG,
                        "pipeline ${subscription.remark}: tested=${summary.tested} " +
                            "reachable=${summary.reachable} removed=${summary.removed}"
                    )
                } else {
                    Log.i(TAG, "pipeline ${subscription.remark}: fetch only (post-update tests off)")
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                Log.w(TAG, "post-update pipeline failed for ${subscription.remark}: ${error.message}")
            }
        }

        return when {
            successes == 0 && failures > 0 -> Result.retry()
            else -> Result.success()
        }
    }

    companion object {
        private const val TAG = "ZenvyraSubPipe"
        const val KEY_FORCE_ALL = "force_all"
        private const val PERIODIC_NAME = "zenvyra-subscription-update"
        private const val ONCE_NAME = "zenvyra-subscription-update-once"
    }
}

object SubscriptionScheduler {
    private const val PERIODIC_NAME = "zenvyra-subscription-update"
    private const val ONCE_NAME = "zenvyra-subscription-update-once"

    fun apply(context: Context, hours: Int, providerIntervals: List<Int> = emptyList()) {
        val manager = WorkManager.getInstance(context)
        if (hours <= 0) {
            manager.cancelUniqueWork(PERIODIC_NAME)
            return
        }
        val providerMinimum = providerIntervals.filter { it > 0 }.minOrNull()
        val effectiveScheduleHours = minOf(hours, providerMinimum ?: hours).coerceIn(1, 24 * 7)
        val request = PeriodicWorkRequestBuilder<SubscriptionUpdateWorker>(
            effectiveScheduleHours.toLong(),
            TimeUnit.HOURS
        )
            .setConstraints(
                Constraints.Builder()
                    .setRequiredNetworkType(NetworkType.CONNECTED)
                    .build()
            )
            .build()
        manager.enqueueUniquePeriodicWork(
            PERIODIC_NAME,
            ExistingPeriodicWorkPolicy.UPDATE,
            request
        )
    }

    /** Run Fetch → Test → Prune → Sort once as soon as network is available. */
    fun runOnceNow(context: Context) {
        val request = OneTimeWorkRequestBuilder<SubscriptionUpdateWorker>()
            .setConstraints(
                Constraints.Builder()
                    .setRequiredNetworkType(NetworkType.CONNECTED)
                    .build()
            )
            .setInputData(
                androidx.work.Data.Builder()
                    .putBoolean(SubscriptionUpdateWorker.KEY_FORCE_ALL, true)
                    .build()
            )
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(
            ONCE_NAME,
            ExistingWorkPolicy.REPLACE,
            request
        )
    }
}
