package com.targaryen.cafeteria.app.notifications

import android.content.Context
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.targaryen.cafeteria.feature_checkout.domain.PendingOrderExpirationScheduler
import org.koin.core.annotation.Single
import java.util.concurrent.TimeUnit

@Single
class WorkManagerPendingOrderExpirationScheduler(
    private val context: Context,
) : PendingOrderExpirationScheduler {
    override fun scheduleExpiration(orderId: String) {
        val request =
            OneTimeWorkRequestBuilder<PendingOrderExpirationWorker>()
                .setInitialDelay(EXPIRATION_DELAY_MINUTES, TimeUnit.MINUTES)
                .setInputData(workDataOf(PendingOrderExpirationWorker.KEY_ORDER_ID to orderId))
                .build()

        WorkManager
            .getInstance(context)
            .enqueueUniqueWork(
                "$WORK_NAME_PREFIX$orderId",
                ExistingWorkPolicy.KEEP,
                request,
            )
    }

    companion object {
        private const val EXPIRATION_DELAY_MINUTES = 5L
        private const val WORK_NAME_PREFIX = "pending_order_expiration_"
    }
}
