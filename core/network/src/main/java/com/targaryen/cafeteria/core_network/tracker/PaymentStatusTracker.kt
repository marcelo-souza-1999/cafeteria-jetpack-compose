package com.targaryen.cafeteria.core_network.tracker

import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import org.koin.core.annotation.Single
import java.util.concurrent.atomic.AtomicBoolean

enum class PaymentStatus {
    SUCCESS,
    FAILURE,
    PENDING,
    CANCELLED,
}

@Single
class PaymentStatusTracker {
    private val pendingCompletionClaim = AtomicBoolean(false)

    val paymentStatus: SharedFlow<PaymentStatus>
        field: MutableSharedFlow<PaymentStatus> = MutableSharedFlow(replay = 1, extraBufferCapacity = 1)

    fun updateStatus(status: PaymentStatus) {
        pendingCompletionClaim.set(status == PaymentStatus.SUCCESS || status == PaymentStatus.PENDING)
        paymentStatus.tryEmit(status)
    }

    fun tryClaimCompletion(): Boolean = pendingCompletionClaim.compareAndSet(true, false)

    fun hasActiveCollector(): Boolean = paymentStatus.subscriptionCount.value > 0
}
