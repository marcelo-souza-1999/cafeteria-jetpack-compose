package com.targaryen.cafeteria.app.notifications

import android.app.Application
import android.content.Context
import androidx.work.ListenableWorker
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.targaryen.cafeteria.core_network.telemetry.AppTelemetry
import com.targaryen.cafeteria.feature_checkout.domain.CheckoutRepository
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class PendingOrderExpirationWorkerTest {
    private lateinit var context: Context
    private lateinit var checkoutRepository: CheckoutRepository
    private lateinit var orderNotificationHelper: OrderNotificationHelper

    @Before
    fun setup() {
        context = RuntimeEnvironment.getApplication()
        checkoutRepository = mockk(relaxed = true)
        orderNotificationHelper = mockk(relaxed = true)
    }

    @Test
    fun `executeExpiration without orderId returns failure`() =
        runTest {
            val worker = createWorker(orderId = null)

            val result = worker.executeExpiration(checkoutRepository, orderNotificationHelper)

            assertEquals(ListenableWorker.Result.failure(), result)
            verify(exactly = 0) { orderNotificationHelper.showOrderCancelledNotification(any()) }
        }

    @Test
    fun `executeExpiration when pending order is cancelled sends notification and returns success`() =
        runTest {
            coEvery {
                checkoutRepository.cancelPendingOrderIfExpired("order_42", any())
            } returns Result.success(true)
            every { orderNotificationHelper.showOrderCancelledNotification("order_42") } returns true
            val appTelemetry = mockk<AppTelemetry>(relaxed = true)
            val worker = createWorker(orderId = "order_42")

            val result = worker.executeExpiration(checkoutRepository, orderNotificationHelper, appTelemetry)

            assertEquals(ListenableWorker.Result.success(), result)
            verify(exactly = 1) { orderNotificationHelper.showOrderCancelledNotification("order_42") }
            verify(exactly = 1) { appTelemetry.trackEvent("order_auto_expired", mapOf("notified" to true)) }
        }

    @Test
    fun `executeExpiration when order already approved does not notify and returns success`() =
        runTest {
            coEvery {
                checkoutRepository.cancelPendingOrderIfExpired("order_42", any())
            } returns Result.success(false)
            val worker = createWorker(orderId = "order_42")

            val result = worker.executeExpiration(checkoutRepository, orderNotificationHelper)

            assertEquals(ListenableWorker.Result.success(), result)
            verify(exactly = 0) { orderNotificationHelper.showOrderCancelledNotification(any()) }
        }

    @Test
    fun `executeExpiration when repository fails returns retry`() =
        runTest {
            coEvery {
                checkoutRepository.cancelPendingOrderIfExpired("order_42", any())
            } returns Result.failure(IllegalStateException("Network error"))
            val worker = createWorker(orderId = "order_42")

            val result = worker.executeExpiration(checkoutRepository, orderNotificationHelper)

            assertEquals(ListenableWorker.Result.retry(), result)
            verify(exactly = 0) { orderNotificationHelper.showOrderCancelledNotification(any()) }
        }

    private fun createWorker(orderId: String?): PendingOrderExpirationWorker {
        val params = mockk<WorkerParameters>(relaxed = true)
        every { params.inputData } returns
            if (orderId != null) {
                workDataOf(PendingOrderExpirationWorker.KEY_ORDER_ID to orderId)
            } else {
                workDataOf()
            }
        return PendingOrderExpirationWorker(context, params)
    }
}
