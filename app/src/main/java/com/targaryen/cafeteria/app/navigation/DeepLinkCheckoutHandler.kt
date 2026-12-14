package com.targaryen.cafeteria.app.navigation

import com.targaryen.cafeteria.core_designsystem.model.TargaryenTab
import com.targaryen.cafeteria.core_designsystem.tracker.AppActionNavigationTracker
import com.targaryen.cafeteria.core_network.auth.UserSessionProvider
import com.targaryen.cafeteria.core_network.tracker.PaymentStatus
import com.targaryen.cafeteria.coredatabase.address.AddressProvider
import com.targaryen.cafeteria.feature_catalog.catalog.domain.repository.CatalogRepository
import com.targaryen.cafeteria.feature_checkout.domain.CheckoutRepository
import com.targaryen.cafeteria.feature_checkout.domain.PendingOrderExpirationScheduler
import kotlinx.coroutines.flow.first
import org.koin.core.annotation.Single

data class DeepLinkCheckoutOutcome(
    val status: PaymentStatus,
    val totalPrice: Double,
    val itemCount: Int,
)

@Single
class DeepLinkCheckoutHandler(
    private val catalogRepository: CatalogRepository,
    private val checkoutRepository: CheckoutRepository,
    private val addressProvider: AddressProvider,
    private val userSessionProvider: UserSessionProvider,
    private val appActionNavigationTracker: AppActionNavigationTracker,
    private val pendingOrderExpirationScheduler: PendingOrderExpirationScheduler,
) {
    suspend fun completeIfNotHandledByCheckoutScreen(status: PaymentStatus): DeepLinkCheckoutOutcome? {
        val cartItems = catalogRepository.getProducts().first().filter { product -> product.quantityInCart > 0 }
        if (cartItems.isEmpty()) return null

        val totalPrice = cartItems.sumOf { product -> product.price * product.quantityInCart }
        val userId = userSessionProvider.getCurrentUserId()
        if (userId != null) {
            val itemsSummary =
                cartItems.joinToString { product ->
                    "${product.quantityInCart}x ${product.name}"
                }
            val orderStatus = if (status == PaymentStatus.SUCCESS) "Aprovado" else "Pendente"
            checkoutRepository
                .saveOrder(
                    userId = userId,
                    itemsSummary = itemsSummary,
                    totalPrice = totalPrice,
                    status = orderStatus,
                ).onSuccess { orderId ->
                    if (status == PaymentStatus.PENDING) {
                        pendingOrderExpirationScheduler.scheduleExpiration(orderId)
                    }
                }
        }
        addressProvider.clearAddress()
        catalogRepository.clearCart()
        appActionNavigationTracker.requestOpenLatestOrder()
        appActionNavigationTracker.navigateToTab(TargaryenTab.PROFILE)
        return DeepLinkCheckoutOutcome(
            status = status,
            totalPrice = totalPrice,
            itemCount = cartItems.size,
        )
    }
}
