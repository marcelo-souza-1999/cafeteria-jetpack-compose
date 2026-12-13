package com.targaryen.cafeteria.app.appfunctions

import androidx.annotation.RequiresApi
import androidx.appfunctions.AppFunctionDeclaration
import androidx.appfunctions.AppFunctionService
import androidx.appfunctions.AppFunctionServiceEntryPoint
import com.targaryen.cafeteria.core_network.telemetry.AppTelemetry
import com.targaryen.cafeteria.feature.auth.appfunctions.AuthAppFunctions
import com.targaryen.cafeteria.feature.auth.appfunctions.AuthSessionResponse
import com.targaryen.cafeteria.feature.auth.domain.repository.AuthRepository
import com.targaryen.cafeteria.feature_catalog.catalog.domain.repository.CatalogRepository
import com.targaryen.cafeteria.feature_catalog.chat.appfunctions.AddProductRequest
import com.targaryen.cafeteria.feature_catalog.chat.appfunctions.AddProductResponse
import com.targaryen.cafeteria.feature_catalog.chat.appfunctions.CartAppFunctions
import com.targaryen.cafeteria.feature_catalog.chat.appfunctions.CartSummaryResponse
import com.targaryen.cafeteria.feature_catalog.chat.appfunctions.CatalogAppFunctions
import com.targaryen.cafeteria.feature_catalog.chat.appfunctions.ClearCartResponse
import com.targaryen.cafeteria.feature_catalog.chat.appfunctions.FavoritesAppFunctions
import com.targaryen.cafeteria.feature_catalog.chat.appfunctions.FavoritesListResponse
import com.targaryen.cafeteria.feature_catalog.chat.appfunctions.RemoveProductRequest
import com.targaryen.cafeteria.feature_catalog.chat.appfunctions.RemoveProductResponse
import com.targaryen.cafeteria.feature_catalog.chat.appfunctions.SearchCatalogRequest
import com.targaryen.cafeteria.feature_catalog.chat.appfunctions.SearchCatalogResponse
import com.targaryen.cafeteria.feature_catalog.chat.appfunctions.ToggleFavoriteRequest
import com.targaryen.cafeteria.feature_catalog.chat.appfunctions.ToggleFavoriteResponse
import com.targaryen.cafeteria.feature_catalog.chat.domain.usecase.SendChatMessageUseCase
import com.targaryen.cafeteria.feature_checkout.appfunctions.CheckoutAppFunctions
import com.targaryen.cafeteria.feature_checkout.appfunctions.ConfirmCheckoutPaymentRequest
import com.targaryen.cafeteria.feature_checkout.appfunctions.ConfirmCheckoutPaymentResponse
import com.targaryen.cafeteria.feature_checkout.appfunctions.DeliveryAddressResponse
import com.targaryen.cafeteria.feature_checkout.appfunctions.OrderStatusResponse
import com.targaryen.cafeteria.feature_checkout.appfunctions.PrepareCheckoutPaymentRequest
import com.targaryen.cafeteria.feature_checkout.appfunctions.PrepareCheckoutPaymentResponse
import com.targaryen.cafeteria.feature_checkout.appfunctions.SetDeliveryAddressRequest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import org.koin.android.ext.android.inject

private const val ANDROID_16_API_LEVEL = 36

/**
 * Ponto de entrada do serviço oficial de AppFunctions da Cafeteria Targaryen no Android 16.
 *
 * Expõe as ações e ferramentas de domínio da Cafeteria para o sistema operacional Android,
 * permitindo que agentes de IA e assistentes executem comandos em segundo plano.
 */
@Suppress("TooManyFunctions") // Ponto de entrada único exigido pelo @AppFunctionServiceEntryPoint
@RequiresApi(ANDROID_16_API_LEVEL)
@AppFunctionServiceEntryPoint(
    serviceName = "CafeteriaAppFunctionService",
    appFunctionXmlFileName = "cafeteria_app_function_service",
)
abstract class BaseCafeteriaAppFunctionService : AppFunctionService() {
    private val catalogRepository: CatalogRepository by inject()
    private val authRepository: AuthRepository by inject()
    private val sendChatMessageUseCase: SendChatMessageUseCase by inject()
    private val checkoutAppFunctions: CheckoutAppFunctions by inject()
    private val telemetry: AppTelemetry by inject()

    private val cartAppFunctions by lazy { CartAppFunctions(catalogRepository) }
    private val catalogAppFunctions by lazy { CatalogAppFunctions(catalogRepository) }
    private val favoritesAppFunctions by lazy { FavoritesAppFunctions(catalogRepository) }
    private val authAppFunctions by lazy { AuthAppFunctions(authRepository) }

    /**
     * Adiciona um produto e sua quantidade ao carrinho de compras imperial.
     */
    @AppFunctionDeclaration(isDescribedByKDoc = true)
    suspend fun addProductToCart(request: AddProductRequest): AddProductResponse =
        withContext(Dispatchers.IO) {
            telemetry.traceAppFunction("addProductToCart") {
                cartAppFunctions.addProductToCart(request)
            }
        }

    /**
     * Retorna o resumo completo com itens e valores do carrinho de compras.
     */
    @AppFunctionDeclaration(isDescribedByKDoc = true)
    suspend fun getCartSummary(): CartSummaryResponse =
        withContext(Dispatchers.IO) {
            telemetry.traceAppFunction("getCartSummary") {
                cartAppFunctions.getCartSummary()
            }
        }

    /**
     * Limpa completamente todos os itens do carrinho de compras.
     */
    @AppFunctionDeclaration(isDescribedByKDoc = true)
    suspend fun clearCart(): ClearCartResponse =
        withContext(Dispatchers.IO) {
            telemetry.traceAppFunction("clearCart") {
                cartAppFunctions.clearCart()
            }
        }

    /**
     * Remove ou diminui a quantidade de um produto específico do carrinho de compras.
     */
    @AppFunctionDeclaration(isDescribedByKDoc = true)
    suspend fun removeProductFromCart(request: RemoveProductRequest): RemoveProductResponse =
        withContext(Dispatchers.IO) {
            telemetry.traceAppFunction("removeProductFromCart") {
                cartAppFunctions.removeProductFromCart(request)
            }
        }

    /**
     * Pesquisa produtos no cardápio da cafeteria por termo ou palavra-chave.
     */
    @AppFunctionDeclaration(isDescribedByKDoc = true)
    suspend fun searchCatalog(request: SearchCatalogRequest): SearchCatalogResponse =
        withContext(Dispatchers.IO) {
            telemetry.traceAppFunction("searchCatalog") {
                catalogAppFunctions.searchCatalog(request)
            }
        }

    /**
     * Alterna o status de favorito de um produto (adiciona ou remove dos favoritos).
     */
    @AppFunctionDeclaration(isDescribedByKDoc = true)
    suspend fun toggleFavoriteProduct(request: ToggleFavoriteRequest): ToggleFavoriteResponse =
        withContext(Dispatchers.IO) {
            telemetry.traceAppFunction("toggleFavoriteProduct") {
                favoritesAppFunctions.toggleFavoriteProduct(request)
            }
        }

    /**
     * Retorna a lista de banquetes e cafés favoritos do usuário.
     */
    @AppFunctionDeclaration(isDescribedByKDoc = true)
    suspend fun getFavoriteProducts(): FavoritesListResponse =
        withContext(Dispatchers.IO) {
            telemetry.traceAppFunction("getFavoriteProducts") {
                favoritesAppFunctions.getFavoriteProducts()
            }
        }

    /**
     * Recupera o status e informações do último pedido realizado pelo usuário.
     */
    @AppFunctionDeclaration(isDescribedByKDoc = true)
    suspend fun getLastOrderStatus(): OrderStatusResponse =
        withContext(Dispatchers.IO) {
            telemetry.traceAppFunction("getLastOrderStatus") {
                checkoutAppFunctions.getLastOrderStatus()
            }
        }

    /**
     * Consulta o CEP no ViaCEP e salva o endereço de entrega do usuário no repositório local.
     */
    @AppFunctionDeclaration(isDescribedByKDoc = true)
    suspend fun setDeliveryAddress(request: SetDeliveryAddressRequest): DeliveryAddressResponse =
        withContext(Dispatchers.IO) {
            telemetry.traceAppFunction("setDeliveryAddress") {
                checkoutAppFunctions.setDeliveryAddress(request)
            }
        }

    /**
     * Etapa 1 (Human-in-the-Loop): Prepara o pagamento do carrinho e gera token de confirmação sem cobrar.
     */
    @AppFunctionDeclaration(isDescribedByKDoc = true)
    suspend fun prepareCheckoutPayment(request: PrepareCheckoutPaymentRequest): PrepareCheckoutPaymentResponse =
        withContext(Dispatchers.IO) {
            telemetry.traceAppFunction("prepareCheckoutPayment") {
                checkoutAppFunctions.prepareCheckoutPayment(request)
            }
        }

    /**
     * Etapa 2 (Human-in-the-Loop): Confirma o token aprovado pelo usuário e gera a cobrança no Mercado Pago.
     */
    @AppFunctionDeclaration(isDescribedByKDoc = true)
    suspend fun confirmCheckoutPayment(request: ConfirmCheckoutPaymentRequest): ConfirmCheckoutPaymentResponse =
        withContext(Dispatchers.IO) {
            telemetry.traceAppFunction("confirmCheckoutPayment") {
                checkoutAppFunctions.confirmCheckoutPayment(request)
            }
        }

    /**
     * Verifica o status de autenticação da sessão do usuário na Cafeteria Targaryen.
     */
    @AppFunctionDeclaration(isDescribedByKDoc = true)
    suspend fun checkAuthSession(): AuthSessionResponse =
        withContext(Dispatchers.IO) {
            telemetry.traceAppFunction("checkAuthSession") {
                authAppFunctions.checkAuthSession()
            }
        }

    /**
     * Realiza uma consulta ou diálogo de conversação informal com a assistente Rhaenyra.
     */
    @AppFunctionDeclaration(isDescribedByKDoc = true)
    suspend fun askRhaenyra(query: String): String =
        withContext(Dispatchers.IO) {
            telemetry.traceAppFunction("askRhaenyra") {
                sendChatMessageUseCase(query, emptyList()).first()
            }
        }
}
