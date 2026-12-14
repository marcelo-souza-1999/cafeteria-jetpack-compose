package com.targaryen.cafeteria.feature_checkout.appfunctions

import androidx.appfunctions.AppFunctionDeclaration
import androidx.appfunctions.AppFunctionSerializable
import com.google.firebase.FirebaseException
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.targaryen.cafeteria.coredatabase.address.AddressProvider
import com.targaryen.cafeteria.coredatabase.address.DeliveryAddress
import com.targaryen.cafeteria.feature_catalog.catalog.domain.model.Product
import com.targaryen.cafeteria.feature_catalog.catalog.domain.repository.CatalogRepository
import com.targaryen.cafeteria.feature_checkout.domain.CheckoutRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.tasks.await
import org.koin.core.annotation.Single
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs

/**
 * Informações e status do último pedido realizado pelo usuário imperial.
 */
@AppFunctionSerializable(isDescribedByKDoc = true)
data class OrderStatusResponse(
    /** O status atual do pedido no sistema (ex: "Pendente", "Preparando", "Finalizado", "Cancelado"). */
    val status: String,
    /** O resumo textual legível dos produtos inclusos no pedido. */
    val summary: String,
    /** O valor total cobrado pelo pedido em Dragões de Ouro. */
    val totalPrice: Double,
    /** O timestamp em milissegundos da realização do pedido. */
    val dateMillis: Long,
    /** Mensagem legível resumida com as informações do pedido. */
    val message: String,
)

/**
 * Dados de entrada para definir o endereço de entrega via AppFunction.
 */
@AppFunctionSerializable(isDescribedByKDoc = true)
data class SetDeliveryAddressRequest(
    /** CEP brasileiro de 8 dígitos (com ou sem hífen). */
    val cep: String,
    /** Número do imóvel ou residência. */
    val number: String,
    /** Ponto de referência opcional para facilitar a entrega. */
    val referencePoint: String? = null,
    /** Nome completo do destinatário que receberá o pedido. */
    val recipientName: String,
)

/**
 * Resultado da definição do endereço de entrega.
 */
@AppFunctionSerializable(isDescribedByKDoc = true)
data class DeliveryAddressResponse(
    /** Indica se o endereço foi validado e salvo com sucesso. */
    val success: Boolean,
    /** Endereço completo formatado após consulta ao ViaCEP. */
    val formattedAddress: String,
    /** Nome do destinatário salvo para a entrega. */
    val recipientName: String,
    /** Mensagem explicativa para o usuário ou assistente. */
    val message: String,
)

/**
 * Dados de entrada para preparar o pagamento do carrinho (Etapa 1 - Human-in-the-Loop).
 */
@AppFunctionSerializable(isDescribedByKDoc = true)
data class PrepareCheckoutPaymentRequest(
    /** Preferência informativa de meio de pagamento (a seleção final ocorre no Checkout Pro do Mercado Pago). */
    val paymentMethod: String? = null,
)

/**
 * Resumo da pré-autorização do checkout aguardando confirmação explícita do usuário.
 */
@AppFunctionSerializable(isDescribedByKDoc = true)
data class PrepareCheckoutPaymentResponse(
    /** Indica se o preparo foi concluído e aguarda confirmação humana. */
    val requiresConfirmation: Boolean,
    /** Token único e temporário obrigatório para confirmar o pagamento na Etapa 2. */
    val confirmationToken: String,
    /** Resumo dos itens incluídos no carrinho. */
    val itemsSummary: String,
    /** Valor total calculado em Dragões de Ouro. */
    val totalPrice: Double,
    /** Resumo do endereço de entrega configurado. */
    val deliveryAddressSummary: String,
    /** Método de pagamento selecionado. */
    val paymentMethod: String,
    /** Mensagem clara instruindo o usuário a confirmar antes da cobrança. */
    val message: String,
)

/**
 * Dados de entrada para confirmar e gerar o pagamento (Etapa 2 - Human-in-the-Loop).
 */
@AppFunctionSerializable(isDescribedByKDoc = true)
data class ConfirmCheckoutPaymentRequest(
    /** Token de confirmação emitido pela etapa prepareCheckoutPayment após aceite explícito do usuário. */
    val confirmationToken: String,
)

/**
 * Resultado da confirmação de pagamento e criação da preferência no Mercado Pago.
 */
@AppFunctionSerializable(isDescribedByKDoc = true)
data class ConfirmCheckoutPaymentResponse(
    /** Indica se a preferência de pagamento e o pedido foram criados com sucesso. */
    val success: Boolean,
    /** URL de pagamento gerada pelo Mercado Pago para conclusão. */
    val paymentUrl: String,
    /** Identificador da preferência gerada no Mercado Pago. */
    val preferenceId: String,
    /** Valor total do pedido em Dragões de Ouro. */
    val totalPrice: Double,
    /** Mensagem de status para o usuário. */
    val message: String,
)

private data class PendingCheckoutConfirmation(
    val userId: String,
    val itemsSummary: String,
    val totalPrice: Double,
    val paymentMethod: String,
    val expiresAtMillis: Long,
)

/**
 * Conjunto de funções para consulta de pedidos, endereço e finalização de compras da Cafeteria Targaryen.
 */
@Single
class CheckoutAppFunctions(
    private val firestore: FirebaseFirestore,
    private val firebaseAuth: FirebaseAuth,
    private val checkoutRepository: CheckoutRepository,
    private val addressProvider: AddressProvider,
    private val catalogRepository: CatalogRepository,
) {
    private val pendingConfirmations = ConcurrentHashMap<String, PendingCheckoutConfirmation>()

    /**
     * Recupera o status e os detalhes do último pedido realizado pelo usuário imperial autenticado.
     */
    @AppFunctionDeclaration(isDescribedByKDoc = true)
    suspend fun getLastOrderStatus(): OrderStatusResponse {
        val userId =
            firebaseAuth.currentUser?.uid ?: return OrderStatusResponse(
                status = STATUS_UNAUTHENTICATED,
                summary = "",
                totalPrice = 0.0,
                dateMillis = 0L,
                message = MSG_UNAUTHENTICATED,
            )

        return try {
            val querySnapshot =
                firestore
                    .collection("orders")
                    .whereEqualTo("userId", userId)
                    .get()
                    .await()

            val latestDocument =
                querySnapshot.documents.maxByOrNull { doc ->
                    doc.getLong("dateMillis") ?: 0L
                }

            if (latestDocument != null) {
                val status = latestDocument.getString("status") ?: "Pendente"
                val summary =
                    latestDocument.getString("itemsSummary")
                        ?: latestDocument.getString("summary")
                        ?: ""
                val totalPrice = latestDocument.getDouble("totalPrice") ?: 0.0
                val dateMillis = latestDocument.getLong("dateMillis") ?: 0L

                OrderStatusResponse(
                    status = status,
                    summary = summary,
                    totalPrice = totalPrice,
                    dateMillis = dateMillis,
                    message =
                        "Último pedido encontrado: $summary com status " +
                            "'$status' no valor de $totalPrice Dragões de Ouro.",
                )
            } else {
                OrderStatusResponse(
                    status = "Nenhum Pedido",
                    summary = "",
                    totalPrice = 0.0,
                    dateMillis = 0L,
                    message = "Você ainda não realizou nenhum pedido na Cafeteria Targaryen.",
                )
            }
        } catch (e: FirebaseException) {
            OrderStatusResponse(
                status = "Erro",
                summary = "",
                totalPrice = 0.0,
                dateMillis = 0L,
                message = "Erro ao buscar último pedido: ${e.localizedMessage}",
            )
        }
    }

    /**
     * Consulta o CEP no ViaCEP e salva o endereço de entrega do usuário no repositório local.
     */
    @AppFunctionDeclaration(isDescribedByKDoc = true)
    suspend fun setDeliveryAddress(request: SetDeliveryAddressRequest): DeliveryAddressResponse {
        val sanitizedCep = request.cep.filter { char -> char.isDigit() }
        val cleanNumber = request.number.trim()
        val cleanRecipient = request.recipientName.trim()
        val validationError =
            when {
                firebaseAuth.currentUser == null -> MSG_UNAUTHENTICATED
                sanitizedCep.length != CEP_LENGTH -> "CEP inválido. Informe um CEP brasileiro com 8 dígitos."
                cleanNumber.isEmpty() || cleanRecipient.isEmpty() ->
                    "Número do imóvel e nome do destinatário são obrigatórios."
                else -> null
            }

        return if (validationError != null) {
            addressFailure(validationError)
        } else {
            fetchAndSaveAddress(
                cep = sanitizedCep,
                number = cleanNumber,
                referencePoint = request.referencePoint.orEmpty().trim(),
                recipientName = cleanRecipient,
            )
        }
    }

    private suspend fun fetchAndSaveAddress(
        cep: String,
        number: String,
        referencePoint: String,
        recipientName: String,
    ): DeliveryAddressResponse =
        checkoutRepository.fetchAddressByCep(cep).fold(
            onSuccess = { viaCep ->
                val address =
                    DeliveryAddress(
                        cep = cep,
                        street = viaCep.logradouro.orEmpty(),
                        city = viaCep.localidade.orEmpty(),
                        state = viaCep.uf.orEmpty(),
                        number = number,
                        referencePoint = referencePoint,
                        recipientName = recipientName,
                    )
                addressProvider.saveAddress(address)
                val formatted =
                    "${address.street}, ${address.number} - ${address.city}/${address.state} (CEP ${address.cep})"
                DeliveryAddressResponse(
                    success = true,
                    formattedAddress = formatted,
                    recipientName = recipientName,
                    message = "Endereço de entrega salvo: $formatted para $recipientName.",
                )
            },
            onFailure = { error ->
                addressFailure("Falha ao consultar o CEP $cep: ${error.message}")
            },
        )

    /**
     * Etapa 1 (Human-in-the-Loop): Valida carrinho e endereço e gera um token de confirmação sem cobrar.
     */
    @AppFunctionDeclaration(isDescribedByKDoc = true)
    suspend fun prepareCheckoutPayment(request: PrepareCheckoutPaymentRequest): PrepareCheckoutPaymentResponse {
        val userId = firebaseAuth.currentUser?.uid
        val cartItems = if (userId != null) getActiveCartItems() else emptyList()
        val address = if (cartItems.isNotEmpty()) addressProvider.getAddress() else DeliveryAddress()
        val error =
            when {
                userId == null -> MSG_UNAUTHENTICATED
                cartItems.isEmpty() -> "Seu carrinho está vazio. Adicione itens antes de iniciar o checkout."
                address.cep.isBlank() || address.street.isBlank() || address.number.isBlank() ->
                    "Endereço de entrega não configurado. Chame setDeliveryAddress antes do pagamento."
                else -> null
            }

        return if (error != null || userId == null) {
            prepareFailure(error ?: MSG_UNAUTHENTICATED)
        } else {
            createPendingConfirmation(
                userId = userId,
                cartItems = cartItems,
                address = address,
                rawPaymentMethod = request.paymentMethod.orEmpty(),
            )
        }
    }

    private fun createPendingConfirmation(
        userId: String,
        cartItems: List<Product>,
        address: DeliveryAddress,
        rawPaymentMethod: String,
    ): PrepareCheckoutPaymentResponse {
        val itemsSummary = buildItemsSummary(cartItems)
        val totalPrice = cartItems.sumOf { product -> product.price * product.quantityInCart }
        val paymentMethod = rawPaymentMethod.trim().ifEmpty { DEFAULT_PAYMENT_METHOD }
        val token = UUID.randomUUID().toString()
        val addressSummary = "${address.street}, ${address.number} - ${address.city}/${address.state}"

        val nowMillis = System.currentTimeMillis()
        pruneConfirmations(userId = userId, nowMillis = nowMillis)

        pendingConfirmations[token] =
            PendingCheckoutConfirmation(
                userId = userId,
                itemsSummary = itemsSummary,
                totalPrice = totalPrice,
                paymentMethod = paymentMethod,
                expiresAtMillis = nowMillis + CONFIRMATION_TTL_MILLIS,
            )

        return PrepareCheckoutPaymentResponse(
            requiresConfirmation = true,
            confirmationToken = token,
            itemsSummary = itemsSummary,
            totalPrice = totalPrice,
            deliveryAddressSummary = addressSummary,
            paymentMethod = paymentMethod,
            message =
                "Confirmação humana obrigatória: pedido ($itemsSummary) no total de $totalPrice " +
                    "Dragões de Ouro para $addressSummary (preferência: $paymentMethod; seleção final no " +
                    "Checkout Pro do Mercado Pago). Confirme com o usuário antes de chamar confirmCheckoutPayment.",
        )
    }

    /**
     * Etapa 2 (Human-in-the-Loop): Valida o token confirmado pelo usuário e cria o pagamento no Mercado Pago.
     */
    @AppFunctionDeclaration(isDescribedByKDoc = true)
    suspend fun confirmCheckoutPayment(request: ConfirmCheckoutPaymentRequest): ConfirmCheckoutPaymentResponse {
        val userId = firebaseAuth.currentUser?.uid
        val pending =
            if (userId != null) {
                pendingConfirmations.remove(request.confirmationToken.trim())
            } else {
                null
            }
        val cartItems = if (pending != null) getActiveCartItems() else emptyList()
        val validationError = validateConfirmation(userId, pending, cartItems)

        return if (validationError != null || userId == null || pending == null) {
            confirmFailure(validationError ?: MSG_UNAUTHENTICATED)
        } else {
            executePaymentAndSaveOrder(pending, cartItems)
        }
    }

    private fun validateConfirmation(
        userId: String?,
        pending: PendingCheckoutConfirmation?,
        cartItems: List<Product>,
    ): String? {
        val currentSummary = buildItemsSummary(cartItems)
        val currentTotal = cartItems.sumOf { product -> product.price * product.quantityInCart }
        return when {
            userId == null -> MSG_UNAUTHENTICATED
            pending == null -> "Token de confirmação inválido ou já utilizado. Prepare o checkout novamente."
            pending.userId != userId -> "Token de confirmação pertence a outro usuário autenticado."
            System.currentTimeMillis() > pending.expiresAtMillis ->
                "Token de confirmação expirado. Prepare o checkout novamente."
            cartItems.isEmpty() -> "Seu carrinho ficou vazio antes da confirmação do pagamento."
            currentSummary != pending.itemsSummary || abs(currentTotal - pending.totalPrice) > PRICE_EPSILON ->
                "O carrinho foi alterado após a cotação. Prepare o checkout novamente para confirmar o novo valor."
            else -> null
        }
    }

    private suspend fun executePaymentAndSaveOrder(
        pending: PendingCheckoutConfirmation,
        cartItems: List<Product>,
    ): ConfirmCheckoutPaymentResponse =
        checkoutRepository.createPreferenceForCart(cartItems).fold(
            onSuccess = { preference ->
                val paymentUrl = preference.sandboxInitPoint ?: preference.initPoint.orEmpty()
                val preferenceId = preference.id.orEmpty()
                ConfirmCheckoutPaymentResponse(
                    success = true,
                    paymentUrl = paymentUrl,
                    preferenceId = preferenceId,
                    totalPrice = pending.totalPrice,
                    message = "Link de pagamento gerado ($preferenceId). Acesse $paymentUrl para concluir.",
                )
            },
            onFailure = { error ->
                confirmFailure("Falha ao criar pagamento no Mercado Pago: ${error.message}")
            },
        )

    private fun pruneConfirmations(
        userId: String,
        nowMillis: Long,
    ) {
        pendingConfirmations.entries.removeIf { entry ->
            entry.value.userId == userId || nowMillis > entry.value.expiresAtMillis
        }
    }

    private suspend fun getActiveCartItems(): List<Product> =
        catalogRepository.getProducts().first().filter { product -> product.quantityInCart > 0 }

    companion object {
        private const val CEP_LENGTH = 8
        private const val CONFIRMATION_TTL_MILLIS = 300_000L
        private const val PRICE_EPSILON = 0.01
        private const val DEFAULT_PAYMENT_METHOD = "MERCADO_PAGO"
        private const val STATUS_UNAUTHENTICATED = "Não Autenticado"
        private const val MSG_UNAUTHENTICATED =
            "Nenhum usuário imperial autenticado no momento. Faça login no aplicativo."
    }
}

private fun buildItemsSummary(cartItems: List<Product>): String =
    cartItems.joinToString(separator = ", ") { product ->
        "${product.quantityInCart}x ${product.name}"
    }

private fun addressFailure(message: String): DeliveryAddressResponse =
    DeliveryAddressResponse(
        success = false,
        formattedAddress = "",
        recipientName = "",
        message = message,
    )

private fun prepareFailure(message: String): PrepareCheckoutPaymentResponse =
    PrepareCheckoutPaymentResponse(
        requiresConfirmation = false,
        confirmationToken = "",
        itemsSummary = "",
        totalPrice = 0.0,
        deliveryAddressSummary = "",
        paymentMethod = "",
        message = message,
    )

private fun confirmFailure(message: String): ConfirmCheckoutPaymentResponse =
    ConfirmCheckoutPaymentResponse(
        success = false,
        paymentUrl = "",
        preferenceId = "",
        totalPrice = 0.0,
        message = message,
    )
