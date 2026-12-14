package com.targaryen.cafeteria.app.notifications

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.targaryen.cafeteria.app.R
import org.koin.core.annotation.Single

@Single
class OrderNotificationHelper(
    private val context: Context,
) {
    fun showOrderCancelledNotification(orderId: String): Boolean {
        ensureChannel()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted =
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS,
                ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return false
        }

        val tapIntent =
            Intent(Intent.ACTION_VIEW, Uri.parse(DEEP_LINK_ORDER_STATUS)).apply {
                setPackage(context.packageName)
                putExtra(EXTRA_ENTRY_SOURCE, ENTRY_SOURCE_ORDER_EXPIRED_NOTIFICATION)
                flags =
                    Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP
            }
        val pendingIntent =
            PendingIntent.getActivity(
                context,
                orderId.hashCode(),
                tapIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )

        val largeIcon = BitmapFactory.decodeResource(context.resources, R.mipmap.ic_launcher)
        val notification =
            NotificationCompat
                .Builder(context, CHANNEL_ID)
                .setSmallIcon(R.mipmap.ic_launcher_foreground)
                .setLargeIcon(largeIcon)
                .setContentTitle(context.getString(R.string.notification_order_cancelled_title))
                .setContentText(context.getString(R.string.notification_order_cancelled_body))
                .setStyle(
                    NotificationCompat
                        .BigTextStyle()
                        .bigText(context.getString(R.string.notification_order_cancelled_body)),
                ).setContentIntent(pendingIntent)
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setAutoCancel(true)
                .build()

        NotificationManagerCompat.from(context).notify(orderId.hashCode(), notification)
        return true
    }

    private fun ensureChannel() {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        val existing = manager.getNotificationChannel(CHANNEL_ID)
        if (existing == null) {
            val channel =
                NotificationChannel(
                    CHANNEL_ID,
                    context.getString(R.string.notification_channel_orders_name),
                    NotificationManager.IMPORTANCE_HIGH,
                ).apply {
                    description = context.getString(R.string.notification_channel_orders_desc)
                }
            manager.createNotificationChannel(channel)
        }
    }

    companion object {
        const val EXTRA_ENTRY_SOURCE = "extra_entry_source"
        const val ENTRY_SOURCE_ORDER_EXPIRED_NOTIFICATION = "notification_order_expired"
        private const val CHANNEL_ID = "targaryen_orders_channel"
        private const val DEEP_LINK_ORDER_STATUS = "cafeteria://action/status"
    }
}
