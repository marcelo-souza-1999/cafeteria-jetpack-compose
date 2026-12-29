package com.targaryen.cafeteria.app.navigation

import android.app.Application
import android.app.SearchManager
import android.content.Intent
import android.net.Uri
import com.targaryen.cafeteria.core_designsystem.model.TargaryenTab
import com.targaryen.cafeteria.core_designsystem.tracker.AppActionNavigationTracker
import com.targaryen.cafeteria.core_network.auth.UserSessionProvider
import com.targaryen.cafeteria.core_network.telemetry.AppTelemetry
import com.targaryen.cafeteria.core_network.tracker.PaymentStatusTracker
import com.targaryen.cafeteria.coredatabase.address.AddressProvider
import com.targaryen.cafeteria.feature_catalog.catalog.domain.model.Product
import com.targaryen.cafeteria.feature_catalog.catalog.domain.repository.CatalogRepository
import com.targaryen.cafeteria.feature_checkout.domain.CheckoutRepository
import com.targaryen.cafeteria.feature_checkout.domain.PendingOrderExpirationScheduler
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class CafeteriaIntentRouterTest {
    private lateinit var paymentStatusTracker: PaymentStatusTracker
    private lateinit var catalogRepository: CatalogRepository
    private lateinit var checkoutRepository: CheckoutRepository
    private lateinit var addressProvider: AddressProvider
    private lateinit var userSessionProvider: UserSessionProvider
    private lateinit var navigationTracker: AppActionNavigationTracker
    private lateinit var telemetry: AppTelemetry
    private lateinit var pendingOrderExpirationScheduler: PendingOrderExpirationScheduler
    private lateinit var router: CafeteriaIntentRouter

    @Before
    fun setup() {
        paymentStatusTracker = PaymentStatusTracker()
        catalogRepository = mockk(relaxed = true)
        checkoutRepository = mockk(relaxed = true)
        addressProvider = mockk(relaxed = true)
        userSessionProvider = mockk(relaxed = true)
        navigationTracker = AppActionNavigationTracker()
        telemetry = mockk(relaxed = true)
        pendingOrderExpirationScheduler = mockk(relaxed = true)
        val deepLinkCheckoutHandler =
            DeepLinkCheckoutHandler(
                catalogRepository = catalogRepository,
                checkoutRepository = checkoutRepository,
                addressProvider = addressProvider,
                userSessionProvider = userSessionProvider,
                appActionNavigationTracker = navigationTracker,
                pendingOrderExpirationScheduler = pendingOrderExpirationScheduler,
            )
        router =
            CafeteriaIntentRouter(
                paymentStatusTracker = paymentStatusTracker,
                catalogRepository = catalogRepository,
                deepLinkCheckoutHandler = deepLinkCheckoutHandler,
                appActionNavigationTracker = navigationTracker,
                telemetry = telemetry,
            )
    }

    @Test
    fun `routeIntent with checkout success deep link saves order and clears cart when cart is non-empty`() =
        runTest {
            val product =
                Product(
                    id = "1",
                    name = "Expresso Valíria",
                    description = "Forte",
                    price = 10.0,
                    imageUrl = "",
                    category = "Cafés",
                    isFavorite = false,
                    quantityInCart = 2,
                )
            every { catalogRepository.getProducts() } returns flowOf(listOf(product))
            every { userSessionProvider.getCurrentUserId() } returns "uid_1"
            coEvery { checkoutRepository.saveOrder(any(), any(), any(), any()) } returns Result.success("order_1")
            val intent =
                Intent(Intent.ACTION_VIEW).apply {
                    data = Uri.parse("cafeteria://checkout/success")
                }

            router.routeIntent(intent, this)
            advanceUntilIdle()

            coVerify(exactly = 1) {
                checkoutRepository.saveOrder("uid_1", "2x Expresso Valíria", 20.0, "Aprovado")
            }
            coVerify(exactly = 1) { catalogRepository.clearCart() }
            verify(exactly = 1) { addressProvider.clearAddress() }
            verify(exactly = 1) {
                telemetry.trackEvent(
                    "app_entry_point",
                    mapOf("source" to "deep_link_checkout", "is_cold_start" to true),
                )
            }
            verify(exactly = 1) {
                telemetry.trackEvent(
                    "purchase",
                    mapOf(
                        "value" to 20.0,
                        "currency" to "BRL",
                        "item_count" to 1,
                        "channel" to "voice_deeplink",
                    ),
                )
            }
            assertEquals(TargaryenTab.PROFILE, navigationTracker.navigationEvents.first())
        }

    @Test
    fun `routeIntent with checkout pending deep link saves pending order and schedules expiration`() =
        runTest {
            val product =
                Product(
                    id = "1",
                    name = "Expresso Valíria",
                    description = "Forte",
                    price = 10.0,
                    imageUrl = "",
                    category = "Cafés",
                    isFavorite = false,
                    quantityInCart = 1,
                )
            every { catalogRepository.getProducts() } returns flowOf(listOf(product))
            every { userSessionProvider.getCurrentUserId() } returns "uid_1"
            coEvery { checkoutRepository.saveOrder(any(), any(), any(), any()) } returns
                Result.success("order_pending_9")
            val intent =
                Intent(Intent.ACTION_VIEW).apply {
                    data = Uri.parse("cafeteria://checkout/pending")
                }

            router.routeIntent(intent, this)
            advanceUntilIdle()

            coVerify(exactly = 1) {
                checkoutRepository.saveOrder("uid_1", "1x Expresso Valíria", 10.0, "Pendente")
            }
            verify(exactly = 1) { pendingOrderExpirationScheduler.scheduleExpiration("order_pending_9") }
            coVerify(exactly = 1) { catalogRepository.clearCart() }
        }

    @Test
    fun `routeIntent with checkout success skips deep link handler when checkout screen collector is active`() =
        runTest {
            val collectorJob = launch { paymentStatusTracker.paymentStatus.collect { } }
            advanceUntilIdle()
            val intent =
                Intent(Intent.ACTION_VIEW).apply {
                    data = Uri.parse("cafeteria://checkout/success")
                }

            router.routeIntent(intent, this)
            advanceUntilIdle()

            coVerify(exactly = 0) { checkoutRepository.saveOrder(any(), any(), any(), any()) }
            coVerify(exactly = 0) { catalogRepository.clearCart() }
            collectorJob.cancel()
        }

    @Test
    fun `routeIntent with feature query param navigates to favorites`() =
        runTest {
            val intent =
                Intent(Intent.ACTION_VIEW).apply {
                    data = Uri.parse("cafeteria://action/feature?feature=favoritos")
                }

            router.routeIntent(intent, this)

            val navigatedTab = navigationTracker.navigationEvents.first()
            assertEquals(TargaryenTab.FAVORITES, navigatedTab)
        }

    @Test
    fun `routeIntent with legacy name query param navigates to cart`() =
        runTest {
            val intent =
                Intent(Intent.ACTION_VIEW).apply {
                    data = Uri.parse("cafeteria://action/feature?name=carrinho")
                }

            router.routeIntent(intent, this)

            val navigatedTab = navigationTracker.navigationEvents.first()
            assertEquals(TargaryenTab.CART, navigatedTab)
        }

    @Test
    fun `routeIntent with feature extra navigates to favorites`() =
        runTest {
            val intent =
                Intent(Intent.ACTION_VIEW).apply {
                    putExtra(AppActionConstants.Extra.FEATURE, "Meus Favoritos")
                }

            router.routeIntent(intent, this)

            val navigatedTab = navigationTracker.navigationEvents.first()
            assertEquals(TargaryenTab.FAVORITES, navigatedTab)
        }

    @Test
    fun `routeIntent with ACTION_SEARCH for carrinho navigates to cart`() =
        runTest {
            val intent =
                Intent(Intent.ACTION_SEARCH).apply {
                    putExtra(SearchManager.QUERY, "abrir carrinho")
                }

            router.routeIntent(intent, this)

            val navigatedTab = navigationTracker.navigationEvents.first()
            assertEquals(TargaryenTab.CART, navigatedTab)
        }

    @Test
    fun `routeIntent with cafeteria search URI for favoritos navigates to favorites`() =
        runTest {
            val intent =
                Intent(Intent.ACTION_VIEW).apply {
                    data = Uri.parse("cafeteria://action/search?query=favoritos")
                }

            router.routeIntent(intent, this)

            val navigatedTab = navigationTracker.navigationEvents.first()
            assertEquals(TargaryenTab.FAVORITES, navigatedTab)
        }

    @Test
    fun `routeIntent with status action requests latest order and navigates to profile`() =
        runTest {
            val intent =
                Intent(Intent.ACTION_VIEW).apply {
                    data = Uri.parse("cafeteria://action/status")
                }

            router.routeIntent(intent, this)

            val navigatedTab = navigationTracker.navigationEvents.first()
            assertEquals(TargaryenTab.PROFILE, navigatedTab)
            assertTrue(navigationTracker.openLatestOrderRequest.value)
        }

    @Test
    fun `routeIntent with search query filters catalog without mutating cart`() =
        runTest {
            val intent =
                Intent(Intent.ACTION_VIEW).apply {
                    data = Uri.parse("cafeteria://action/search?query=balerion")
                }

            router.routeIntent(intent, this)

            val navigatedTab = navigationTracker.navigationEvents.first()
            assertEquals(TargaryenTab.CATALOG, navigatedTab)
            assertEquals("balerion", navigationTracker.pendingSearchQuery.value)
            coVerify(exactly = 0) { catalogRepository.updateProductQuantity(any(), any()) }
        }

    @Test
    fun `routeIntent with chat query forwards message and navigates to chat`() =
        runTest {
            val intent =
                Intent(Intent.ACTION_VIEW).apply {
                    data = Uri.parse("cafeteria://action/chat?query=Qual+o+melhor+cafe")
                }

            router.routeIntent(intent, this)

            val navigatedTab = navigationTracker.navigationEvents.first()
            assertEquals(TargaryenTab.CHAT, navigatedTab)
            assertEquals("Qual o melhor cafe", navigationTracker.pendingChatMessage.value)
        }
}
