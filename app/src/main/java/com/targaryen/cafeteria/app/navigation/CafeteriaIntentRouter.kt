package com.targaryen.cafeteria.app.navigation

import android.app.SearchManager
import android.content.Intent
import android.net.Uri
import com.targaryen.cafeteria.app.notifications.OrderNotificationHelper
import com.targaryen.cafeteria.core_designsystem.model.TargaryenTab
import com.targaryen.cafeteria.core_designsystem.tracker.AppActionNavigationTracker
import com.targaryen.cafeteria.core_network.telemetry.AppTelemetry
import com.targaryen.cafeteria.core_network.tracker.PaymentStatus
import com.targaryen.cafeteria.core_network.tracker.PaymentStatusTracker
import com.targaryen.cafeteria.feature_catalog.catalog.domain.repository.CatalogRepository
import com.targaryen.cafeteria.feature_catalog.chat.appfunctions.findBestMatchingProduct
import com.targaryen.cafeteria.feature_catalog.chat.appfunctions.isCoffeeBeverage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import org.koin.core.annotation.Single
import java.net.URLDecoder
import java.nio.charset.StandardCharsets

private val FEATURE_TAB_RULES: List<Pair<List<String>, TargaryenTab>> =
    listOf(
        listOf(AppActionConstants.FeatureName.CARRINHO, AppActionConstants.FeatureName.CART) to TargaryenTab.CART,
        listOf(AppActionConstants.FeatureName.FAVORITOS, AppActionConstants.FeatureName.FAVORITES) to
            TargaryenTab.FAVORITES,
        listOf(
            AppActionConstants.FeatureName.CHAT,
            AppActionConstants.FeatureName.ASSISTENTE,
            AppActionConstants.FeatureName.RHAENYRA,
        ) to TargaryenTab.CHAT,
        listOf(AppActionConstants.FeatureName.PERFIL, AppActionConstants.FeatureName.PROFILE) to TargaryenTab.PROFILE,
    )

private fun resolveTabByKeyword(rawText: String?): TargaryenTab? {
    val normalized = rawText?.trim()?.lowercase() ?: return null
    return FEATURE_TAB_RULES
        .firstOrNull { rule -> rule.first.any { keyword -> normalized.contains(keyword) } }
        ?.second
}

private fun decodeParam(rawValue: String): String =
    runCatching {
        URLDecoder.decode(rawValue, StandardCharsets.UTF_8.name())
    }.getOrDefault(rawValue)

private fun forwardChatQuery(
    tracker: AppActionNavigationTracker,
    rawQuery: String,
) {
    if (rawQuery.isNotBlank()) {
        tracker.requestChatMessage(decodeParam(rawQuery).trim())
    }
    tracker.navigateToTab(TargaryenTab.CHAT)
}

private fun extractSearchQuery(
    data: Uri,
    intent: Intent,
): String =
    data.getQueryParameter(AppActionConstants.Param.QUERY)
        ?: intent.getStringExtra(AppActionConstants.Extra.QUERY)
        ?: intent.getStringExtra(SearchManager.QUERY).orEmpty()

private fun trackEntryPoint(
    telemetry: AppTelemetry,
    intent: Intent,
    isColdStart: Boolean,
) {
    val source = resolveEntrySource(intent)
    telemetry.setCustomKey("last_entry_source", source)
    telemetry.trackEvent(
        name = "app_entry_point",
        params = mapOf("source" to source, "is_cold_start" to isColdStart),
    )
}

private fun resolveEntrySource(intent: Intent): String {
    val explicitSource = intent.getStringExtra(OrderNotificationHelper.EXTRA_ENTRY_SOURCE)
    val hasVoiceExtra =
        !intent.getStringExtra(AppActionConstants.Extra.ACTION).isNullOrBlank() ||
            !intent.getStringExtra(AppActionConstants.Extra.FEATURE).isNullOrBlank() ||
            !intent.getStringExtra(AppActionConstants.Extra.FEATURE_LEGACY).isNullOrBlank()
    return when {
        !explicitSource.isNullOrBlank() -> explicitSource
        intent.data?.scheme == AppActionConstants.SCHEME &&
            intent.data?.host == AppActionConstants.Host.CHECKOUT -> "deep_link_checkout"
        intent.data?.scheme == AppActionConstants.SCHEME -> "voice_action"
        intent.action == Intent.ACTION_SEARCH ||
            intent.action == AppActionConstants.GMS_SEARCH_ACTION ||
            hasVoiceExtra -> "voice_action"
        intent.action == Intent.ACTION_MAIN -> "launcher"
        else -> "deep_link_other"
    }
}

private fun trackDeepLinkCheckoutOutcome(
    telemetry: AppTelemetry,
    outcome: DeepLinkCheckoutOutcome,
) {
    telemetry.trackEvent(
        name = "checkout_payment_result",
        params = mapOf("payment_status" to outcome.status.name, "channel" to "voice_deeplink"),
    )
    if (outcome.status == PaymentStatus.SUCCESS) {
        telemetry.trackEvent(
            name = "purchase",
            params =
                mapOf(
                    "value" to outcome.totalPrice,
                    "currency" to "BRL",
                    "item_count" to outcome.itemCount,
                    "channel" to "voice_deeplink",
                ),
        )
    }
}

@Single
class CafeteriaIntentRouter(
    private val paymentStatusTracker: PaymentStatusTracker,
    private val catalogRepository: CatalogRepository,
    private val deepLinkCheckoutHandler: DeepLinkCheckoutHandler,
    private val appActionNavigationTracker: AppActionNavigationTracker,
    private val telemetry: AppTelemetry,
) {
    fun routeIntent(
        intent: Intent?,
        scope: CoroutineScope,
        isColdStart: Boolean = true,
    ) {
        if (intent == null) return

        trackEntryPoint(telemetry, intent, isColdStart)

        when {
            intent.action == Intent.ACTION_SEARCH || intent.action == AppActionConstants.GMS_SEARCH_ACTION -> {
                telemetry.trackEvent("voice_intent_routed", mapOf("action_type" to "search_action"))
                routeQueryOrCatalog(intent.getStringExtra(SearchManager.QUERY).orEmpty())
            }
            !intent.getStringExtra(AppActionConstants.Extra.ACTION).isNullOrBlank() -> {
                handleExtraAction(intent, scope)
            }
            intent.data?.scheme == AppActionConstants.SCHEME -> {
                intent.data?.let { uri -> handleUriIntent(intent, uri, scope) }
            }
            !intent.getStringExtra(AppActionConstants.Extra.FEATURE).isNullOrBlank() ||
                !intent.getStringExtra(AppActionConstants.Extra.FEATURE_LEGACY).isNullOrBlank() -> {
                telemetry.trackEvent("voice_intent_routed", mapOf("action_type" to "feature_extra"))
                handleFeatureAction(intent, intent.data)
            }
        }
    }

    private fun routeQueryOrCatalog(rawQuery: String) {
        if (rawQuery.isBlank()) {
            appActionNavigationTracker.navigateToTab(TargaryenTab.CATALOG)
            return
        }
        val decodedQuery = decodeParam(rawQuery).trim()
        val matchedTab = resolveTabByKeyword(decodedQuery)
        if (matchedTab != null) {
            if (matchedTab == TargaryenTab.PROFILE) {
                appActionNavigationTracker.requestOpenLatestOrder()
            }
            appActionNavigationTracker.navigateToTab(matchedTab)
        } else {
            appActionNavigationTracker.requestCatalogSearch(decodedQuery)
            appActionNavigationTracker.navigateToTab(TargaryenTab.CATALOG)
        }
    }

    private fun handleExtraAction(
        intent: Intent,
        scope: CoroutineScope,
    ) {
        val action = intent.getStringExtra(AppActionConstants.Extra.ACTION).orEmpty()
        telemetry.trackEvent("voice_intent_routed", mapOf("action_type" to action.ifBlank { "extra_default" }))
        when (action) {
            AppActionConstants.Action.ORDER -> {
                val productName = intent.getStringExtra(AppActionConstants.Extra.PRODUCT_NAME).orEmpty()
                val quantity = intent.getStringExtra(AppActionConstants.Extra.QUANTITY)?.toIntOrNull() ?: 1
                handleOrderActionByName(productName, quantity, scope)
            }
            AppActionConstants.Action.CLEAR_CART -> handleClearCartAction(scope)
            AppActionConstants.Action.CART_SUMMARY,
            AppActionConstants.Action.CART,
            -> appActionNavigationTracker.navigateToTab(TargaryenTab.CART)
            AppActionConstants.Action.FAVORITES -> appActionNavigationTracker.navigateToTab(TargaryenTab.FAVORITES)
            AppActionConstants.Action.CHAT ->
                forwardChatQuery(
                    appActionNavigationTracker,
                    intent.getStringExtra(AppActionConstants.Extra.QUERY).orEmpty(),
                )
            AppActionConstants.Action.STATUS -> {
                appActionNavigationTracker.requestOpenLatestOrder()
                appActionNavigationTracker.navigateToTab(TargaryenTab.PROFILE)
            }
            AppActionConstants.Action.SEARCH -> appActionNavigationTracker.navigateToTab(TargaryenTab.CATALOG)
            else -> appActionNavigationTracker.navigateToTab(TargaryenTab.CATALOG)
        }
    }

    private fun handleUriIntent(
        intent: Intent,
        data: Uri,
        scope: CoroutineScope,
    ) {
        when (data.host) {
            AppActionConstants.Host.CHECKOUT -> handleCheckoutIntent(data, scope)
            AppActionConstants.Host.ACTION -> handleActionIntent(intent, data, scope)
        }
    }

    private fun handleCheckoutIntent(
        data: Uri,
        scope: CoroutineScope,
    ) {
        val status =
            when (data.lastPathSegment) {
                AppActionConstants.CheckoutStatus.SUCCESS -> PaymentStatus.SUCCESS
                AppActionConstants.CheckoutStatus.FAILURE -> PaymentStatus.FAILURE
                AppActionConstants.CheckoutStatus.PENDING -> PaymentStatus.PENDING
                else -> PaymentStatus.CANCELLED
            }
        paymentStatusTracker.updateStatus(status)
        val shouldCompleteViaDeepLink =
            (status == PaymentStatus.SUCCESS || status == PaymentStatus.PENDING) &&
                !paymentStatusTracker.hasActiveCollector() &&
                paymentStatusTracker.tryClaimCompletion()
        if (shouldCompleteViaDeepLink) {
            scope.launch {
                val outcome = deepLinkCheckoutHandler.completeIfNotHandledByCheckoutScreen(status)
                if (outcome != null) {
                    trackDeepLinkCheckoutOutcome(telemetry, outcome)
                }
            }
        }
    }

    private fun handleActionIntent(
        intent: Intent,
        data: Uri,
        scope: CoroutineScope,
    ) {
        val actionType = data.pathSegments.firstOrNull() ?: data.host
        telemetry.trackEvent("voice_intent_routed", mapOf("action_type" to (actionType ?: "uri_default")))
        when (actionType) {
            AppActionConstants.Action.ORDER -> handleOrderAction(data, scope)
            AppActionConstants.Action.CLEAR_CART -> handleClearCartAction(scope)
            AppActionConstants.Action.CART_SUMMARY,
            AppActionConstants.Action.CART,
            -> appActionNavigationTracker.navigateToTab(TargaryenTab.CART)
            AppActionConstants.Action.FAVORITES -> appActionNavigationTracker.navigateToTab(TargaryenTab.FAVORITES)
            AppActionConstants.Action.CHAT ->
                forwardChatQuery(
                    appActionNavigationTracker,
                    data.getQueryParameter(AppActionConstants.Param.QUERY)
                        ?: intent.getStringExtra(AppActionConstants.Extra.QUERY).orEmpty(),
                )
            AppActionConstants.Action.STATUS -> {
                appActionNavigationTracker.requestOpenLatestOrder()
                appActionNavigationTracker.navigateToTab(TargaryenTab.PROFILE)
            }
            AppActionConstants.Action.SEARCH -> routeQueryOrCatalog(extractSearchQuery(data, intent))
            AppActionConstants.Action.FEATURE -> handleFeatureAction(intent, data)
            else -> appActionNavigationTracker.navigateToTab(TargaryenTab.CATALOG)
        }
    }

    private fun handleOrderAction(
        data: Uri,
        scope: CoroutineScope,
    ) {
        val productName = data.getQueryParameter(AppActionConstants.Param.PRODUCT_NAME).orEmpty()
        val quantity = data.getQueryParameter(AppActionConstants.Param.QUANTITY)?.toIntOrNull() ?: 1
        handleOrderActionByName(productName, quantity, scope)
    }

    private fun handleOrderActionByName(
        productName: String,
        quantity: Int,
        scope: CoroutineScope,
    ) {
        scope.launch {
            val decodedName =
                runCatching {
                    URLDecoder.decode(productName, StandardCharsets.UTF_8.name())
                }.getOrDefault(productName)
            val products = catalogRepository.getProducts().first { productList -> productList.isNotEmpty() }
            val product =
                products.findBestMatchingProduct(decodedName)
                    ?: products.find { item -> item.isCoffeeBeverage() }
                    ?: products.firstOrNull()
            if (product != null) {
                catalogRepository.updateProductQuantity(
                    product.id,
                    product.quantityInCart + quantity.coerceAtLeast(1),
                )
            }
            appActionNavigationTracker.navigateToTab(TargaryenTab.CART)
        }
    }

    private fun handleClearCartAction(scope: CoroutineScope) {
        scope.launch {
            catalogRepository.clearCart()
            appActionNavigationTracker.navigateToTab(TargaryenTab.CATALOG)
        }
    }

    private fun handleFeatureAction(
        intent: Intent,
        data: Uri?,
    ) {
        val rawFeature =
            data?.getQueryParameter(AppActionConstants.Param.FEATURE)
                ?: data?.getQueryParameter(AppActionConstants.Param.FEATURE_LEGACY)
                ?: intent.getStringExtra(AppActionConstants.Extra.FEATURE)
                ?: intent.getStringExtra(AppActionConstants.Extra.FEATURE_LEGACY)
        val targetTab = resolveTabByKeyword(rawFeature) ?: TargaryenTab.CATALOG
        appActionNavigationTracker.navigateToTab(targetTab)
    }
}
