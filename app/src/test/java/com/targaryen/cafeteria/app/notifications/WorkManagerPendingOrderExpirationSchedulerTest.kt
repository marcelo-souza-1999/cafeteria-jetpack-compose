package com.targaryen.cafeteria.app.notifications

import android.app.Application
import android.content.Context
import androidx.work.Configuration
import androidx.work.WorkInfo
import androidx.work.WorkManager
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class WorkManagerPendingOrderExpirationSchedulerTest {
    private lateinit var context: Context
    private lateinit var scheduler: WorkManagerPendingOrderExpirationScheduler

    @Before
    fun setup() {
        context = RuntimeEnvironment.getApplication()
        if (!WorkManager.isInitialized()) {
            WorkManager.initialize(context, Configuration.Builder().build())
        }
        scheduler = WorkManagerPendingOrderExpirationScheduler(context)
    }

    @Test
    fun `scheduleExpiration enqueues unique work for order`() {
        scheduler.scheduleExpiration("order_777")

        val workInfos =
            WorkManager
                .getInstance(context)
                .getWorkInfosForUniqueWork("pending_order_expiration_order_777")
                .get()

        assertEquals(1, workInfos.size)
        assertEquals(WorkInfo.State.ENQUEUED, workInfos.first().state)
    }
}
