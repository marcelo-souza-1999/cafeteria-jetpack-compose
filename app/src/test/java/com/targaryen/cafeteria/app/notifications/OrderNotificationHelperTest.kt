package com.targaryen.cafeteria.app.notifications

import android.Manifest
import android.app.Application
import android.app.NotificationManager
import android.content.Context
import com.targaryen.cafeteria.app.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class OrderNotificationHelperTest {
    private lateinit var context: Application
    private lateinit var notificationManager: NotificationManager
    private lateinit var helper: OrderNotificationHelper

    @Before
    fun setup() {
        context = RuntimeEnvironment.getApplication()
        notificationManager =
            context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        Shadows.shadowOf(context).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        helper = OrderNotificationHelper(context)
    }

    @Test
    fun `showOrderCancelledNotification creates channel and posts notification with status intent`() {
        helper.showOrderCancelledNotification("order_abc")

        val shadowManager = Shadows.shadowOf(notificationManager)
        val channel = notificationManager.getNotificationChannel("targaryen_orders_channel")
        assertNotNull(channel)

        val notifications = shadowManager.allNotifications
        assertEquals(1, notifications.size)
        val notification = notifications.first()
        assertEquals(
            context.getString(R.string.notification_order_cancelled_title),
            notification.extras.getString("android.title"),
        )
        assertNotNull(notification.contentIntent)
        val shadowIntent = Shadows.shadowOf(notification.contentIntent)
        assertEquals("cafeteria://action/status", shadowIntent.savedIntent.dataString)
    }

    @Test
    fun `showOrderCancelledNotification without permission creates channel but does not post`() {
        Shadows.shadowOf(context).denyPermissions(Manifest.permission.POST_NOTIFICATIONS)

        helper.showOrderCancelledNotification("order_denied")

        val shadowManager = Shadows.shadowOf(notificationManager)
        assertNotNull(notificationManager.getNotificationChannel("targaryen_orders_channel"))
        assertEquals(0, shadowManager.allNotifications.size)
    }
}
