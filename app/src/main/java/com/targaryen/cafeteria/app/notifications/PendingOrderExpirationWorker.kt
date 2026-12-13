package com.targaryen.cafeteria.app.notifications

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.targaryen.cafeteria.app.R
import com.targaryen.cafeteria.feature_checkout.domain.CheckoutRepository
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject

class PendingOrderExpirationWorker(
    appContext: Context,
    workerParams: WorkerParameters,
) : CoroutineWorker(appContext, workerParams),
    KoinComponent {
    private val checkoutRepository: CheckoutRepository by inject()
    private val orderNotificationHelper: OrderNotificationHelper by inject()

    override suspend fun doWork(): Result = executeExpiration(checkoutRepository, orderNotificationHelper)

    internal suspend fun executeExpiration(
        repository: CheckoutRepository,
        notificationHelper: OrderNotificationHelper,
    ): Result {
        val orderId = inputData.getString(KEY_ORDER_ID).orEmpty()
        if (orderId.isBlank()) return Result.failure()

        val reason = applicationContext.getString(R.string.order_pending_expired_reason)
        val result = repository.cancelPendingOrderIfExpired(orderId, reason)

        return result.fold(
            onSuccess = { wasCancelled ->
                if (wasCancelled) {
                    notificationHelper.showOrderCancelledNotification(orderId)
                }
                Result.success()
            },
            onFailure = { Result.retry() },
        )
    }

    companion object {
        const val KEY_ORDER_ID = "order_id"
    }
}
