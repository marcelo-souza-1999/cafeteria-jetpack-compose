package com.targaryen.cafeteria.app.notifications

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.targaryen.cafeteria.app.R
import com.targaryen.cafeteria.core_network.telemetry.AppTelemetry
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
    private val telemetry: AppTelemetry by inject()

    override suspend fun doWork(): Result = executeExpiration(checkoutRepository, orderNotificationHelper, telemetry)

    internal suspend fun executeExpiration(
        repository: CheckoutRepository,
        notificationHelper: OrderNotificationHelper,
        appTelemetry: AppTelemetry? = null,
    ): Result {
        val orderId = inputData.getString(KEY_ORDER_ID).orEmpty()
        if (orderId.isBlank()) return Result.failure()

        val reason = applicationContext.getString(R.string.order_pending_expired_reason)
        val result = repository.cancelPendingOrderIfExpired(orderId, reason)

        return result.fold(
            onSuccess = { wasCancelled ->
                if (wasCancelled) {
                    val notified = notificationHelper.showOrderCancelledNotification(orderId)
                    appTelemetry?.trackEvent(
                        name = EVENT_ORDER_AUTO_EXPIRED,
                        params = mapOf("notified" to notified),
                    )
                }
                Result.success()
            },
            onFailure = { error ->
                appTelemetry?.trackNonFatalError(STAGE_ORDER_EXPIRATION, error)
                Result.retry()
            },
        )
    }

    companion object {
        const val KEY_ORDER_ID = "order_id"
        private const val EVENT_ORDER_AUTO_EXPIRED = "order_auto_expired"
        private const val STAGE_ORDER_EXPIRATION = "order_expiration_worker"
    }
}
