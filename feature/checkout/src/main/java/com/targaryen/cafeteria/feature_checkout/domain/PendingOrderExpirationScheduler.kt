package com.targaryen.cafeteria.feature_checkout.domain

interface PendingOrderExpirationScheduler {
    fun scheduleExpiration(orderId: String)
}
