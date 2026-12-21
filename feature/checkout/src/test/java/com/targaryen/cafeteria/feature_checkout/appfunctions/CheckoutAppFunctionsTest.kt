package com.targaryen.cafeteria.feature_checkout.appfunctions

import com.google.android.gms.tasks.Task
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.firestore.CollectionReference
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.QuerySnapshot
import com.targaryen.cafeteria.core_network.model.MpPreferenceResponse
import com.targaryen.cafeteria.core_network.model.ViaCepResponse
import com.targaryen.cafeteria.coredatabase.address.AddressProvider
import com.targaryen.cafeteria.coredatabase.address.DeliveryAddress
import com.targaryen.cafeteria.feature_catalog.catalog.domain.model.Product
import com.targaryen.cafeteria.feature_catalog.catalog.domain.repository.CatalogRepository
import com.targaryen.cafeteria.feature_checkout.domain.CheckoutRepository
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import io.mockk.runs
import io.mockk.verify
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class CheckoutAppFunctionsTest {
    private val firestore: FirebaseFirestore = mockk()
    private val firebaseAuth: FirebaseAuth = mockk()
    private val checkoutRepository: CheckoutRepository = mockk()
    private val addressProvider: AddressProvider = mockk()
    private val catalogRepository: CatalogRepository = mockk()
    private val collectionRef: CollectionReference = mockk()
    private val queryTask: Task<QuerySnapshot> = mockk()
    private val querySnapshot: QuerySnapshot = mockk()
    private val mockUser: FirebaseUser = mockk()

    private lateinit var checkoutAppFunctions: CheckoutAppFunctions

    @Before
    fun setUp() {
        every { firestore.collection("orders") } returns collectionRef
        every { collectionRef.whereEqualTo("userId", any()) } returns collectionRef
        every { collectionRef.get() } returns queryTask
        every { queryTask.isComplete } returns true
        every { queryTask.isSuccessful } returns true
        every { queryTask.isCanceled } returns false
        every { queryTask.result } returns querySnapshot
        every { queryTask.exception } returns null

        checkoutAppFunctions =
            CheckoutAppFunctions(
                firestore = firestore,
                firebaseAuth = firebaseAuth,
                checkoutRepository = checkoutRepository,
                addressProvider = addressProvider,
                catalogRepository = catalogRepository,
            )
    }

    @Test
    fun getLastOrderStatus_whenUserNotAuthenticated_returnsUnauthenticatedStatus() =
        runTest {
            every { firebaseAuth.currentUser } returns null

            val response = checkoutAppFunctions.getLastOrderStatus()

            assertEquals("Não Autenticado", response.status)
            assertTrue(response.message.contains("Nenhum usuário imperial autenticado"))
        }

    @Test
    fun getLastOrderStatus_whenNoOrdersExist_returnsNoOrdersStatus() =
        runTest {
            every { firebaseAuth.currentUser } returns mockUser
            every { mockUser.uid } returns "user_123"
            every { querySnapshot.documents } returns emptyList()

            val response = checkoutAppFunctions.getLastOrderStatus()

            assertEquals("Nenhum Pedido", response.status)
            assertTrue(response.message.contains("Você ainda não realizou nenhum pedido"))
        }

    @Test
    fun getLastOrderStatus_withMultipleOrders_returnsMostRecentByDateMillis() =
        runTest {
            every { firebaseAuth.currentUser } returns mockUser
            every { mockUser.uid } returns "user_123"

            val olderDoc: DocumentSnapshot = mockk()
            every { olderDoc.getString("status") } returns "Entregue"
            every { olderDoc.getString("itemsSummary") } returns "1x Capuccino Porto Real"
            every { olderDoc.getDouble("totalPrice") } returns 13.9
            every { olderDoc.getLong("dateMillis") } returns 1000L

            val recentDoc: DocumentSnapshot = mockk()
            every { recentDoc.getString("status") } returns "Preparando"
            every { recentDoc.getString("itemsSummary") } returns "2x Café Expresso Valíria"
            every { recentDoc.getDouble("totalPrice") } returns 17.0
            every { recentDoc.getLong("dateMillis") } returns 5000L

            every { querySnapshot.documents } returns listOf(olderDoc, recentDoc)

            val response = checkoutAppFunctions.getLastOrderStatus()

            assertEquals("Preparando", response.status)
            assertEquals("2x Café Expresso Valíria", response.summary)
            assertEquals(17.0, response.totalPrice, 0.01)
            assertEquals(5000L, response.dateMillis)
            assertTrue(response.message.contains("2x Café Expresso Valíria com status 'Preparando'"))
        }

    @Test
    fun setDeliveryAddress_whenCepInvalid_returnsFailure() =
        runTest {
            every { firebaseAuth.currentUser } returns mockUser

            val response =
                checkoutAppFunctions.setDeliveryAddress(
                    SetDeliveryAddressRequest(
                        cep = "123",
                        number = "100",
                        recipientName = "Daenerys",
                    ),
                )

            assertFalse(response.success)
            assertTrue(response.message.contains("CEP inválido"))
        }

    @Test
    fun setDeliveryAddress_whenValidCep_savesAddressAndReturnsSuccess() =
        runTest {
            every { firebaseAuth.currentUser } returns mockUser
            coEvery { checkoutRepository.fetchAddressByCep("01001000") } returns
                Result.success(
                    ViaCepResponse(
                        cep = "01001-000",
                        logradouro = "Praça da Sé",
                        localidade = "São Paulo",
                        uf = "SP",
                    ),
                )
            every { addressProvider.saveAddress(any()) } just runs

            val response =
                checkoutAppFunctions.setDeliveryAddress(
                    SetDeliveryAddressRequest(
                        cep = "01001-000",
                        number = "42",
                        referencePoint = "Portão de Obsidiana",
                        recipientName = "Rhaenyra Targaryen",
                    ),
                )

            assertTrue(response.success)
            assertTrue(response.formattedAddress.contains("Praça da Sé, 42"))
            verify {
                addressProvider.saveAddress(
                    DeliveryAddress(
                        cep = "01001000",
                        street = "Praça da Sé",
                        city = "São Paulo",
                        state = "SP",
                        number = "42",
                        referencePoint = "Portão de Obsidiana",
                        recipientName = "Rhaenyra Targaryen",
                    ),
                )
            }
        }

    @Test
    fun prepareCheckoutPayment_whenCartEmpty_returnsFailure() =
        runTest {
            every { firebaseAuth.currentUser } returns mockUser
            every { mockUser.uid } returns "user_123"
            every { catalogRepository.getProducts() } returns flowOf(emptyList())

            val response =
                checkoutAppFunctions.prepareCheckoutPayment(
                    PrepareCheckoutPaymentRequest(paymentMethod = "PIX"),
                )

            assertFalse(response.requiresConfirmation)
            assertTrue(response.message.contains("carrinho está vazio"))
        }

    @Test
    fun prepareAndConfirmCheckoutPayment_twoStepFlow_createsPreferenceAndConsumesToken() =
        runTest {
            stubAuthenticatedCheckoutFlow()

            val prepared =
                checkoutAppFunctions.prepareCheckoutPayment(
                    PrepareCheckoutPaymentRequest(paymentMethod = "PIX"),
                )

            assertTrue(prepared.requiresConfirmation)
            assertTrue(prepared.confirmationToken.isNotBlank())
            assertEquals(25.0, prepared.totalPrice, 0.01)

            val confirmed =
                checkoutAppFunctions.confirmCheckoutPayment(
                    ConfirmCheckoutPaymentRequest(confirmationToken = prepared.confirmationToken),
                )

            assertTrue(confirmed.success)
            assertEquals(
                "https://sandbox.mercadopago.com.br/checkout/v1/redirect?pref_id=pref_999",
                confirmed.paymentUrl,
            )
            assertEquals("pref_999", confirmed.preferenceId)
            coVerify(exactly = 0) {
                checkoutRepository.saveOrder(any(), any(), any(), any())
            }

            // Reuso do mesmo token deve ser bloqueado (consumo único)
            val replay =
                checkoutAppFunctions.confirmCheckoutPayment(
                    ConfirmCheckoutPaymentRequest(confirmationToken = prepared.confirmationToken),
                )
            assertFalse(replay.success)
            assertTrue(replay.message.contains("Token de confirmação inválido"))
        }

    @Test
    fun confirmCheckoutPayment_whenCartChangedAfterPrepare_returnsFailure() =
        runTest {
            stubAuthenticatedCheckoutFlow()

            val prepared =
                checkoutAppFunctions.prepareCheckoutPayment(
                    PrepareCheckoutPaymentRequest(paymentMethod = "PIX"),
                )
            assertTrue(prepared.requiresConfirmation)

            val alteredProduct =
                Product(
                    id = "1",
                    name = "Expresso Valíria",
                    description = "Café forte",
                    price = 12.5,
                    imageUrl = "",
                    category = "Cafés",
                    isFavorite = false,
                    quantityInCart = 3,
                )
            every { catalogRepository.getProducts() } returns flowOf(listOf(alteredProduct))

            val confirmed =
                checkoutAppFunctions.confirmCheckoutPayment(
                    ConfirmCheckoutPaymentRequest(confirmationToken = prepared.confirmationToken),
                )

            assertFalse(confirmed.success)
            assertTrue(confirmed.message.contains("carrinho foi alterado"))
        }

    @Test
    fun prepareCheckoutPayment_whenCalledTwiceForSameUser_evictsPreviousToken() =
        runTest {
            stubAuthenticatedCheckoutFlow()

            val firstPrepared =
                checkoutAppFunctions.prepareCheckoutPayment(
                    PrepareCheckoutPaymentRequest(paymentMethod = "PIX"),
                )
            val secondPrepared =
                checkoutAppFunctions.prepareCheckoutPayment(
                    PrepareCheckoutPaymentRequest(paymentMethod = "PIX"),
                )

            val firstAttempt =
                checkoutAppFunctions.confirmCheckoutPayment(
                    ConfirmCheckoutPaymentRequest(confirmationToken = firstPrepared.confirmationToken),
                )
            assertFalse(firstAttempt.success)
            assertTrue(firstAttempt.message.contains("Token de confirmação inválido"))

            val secondAttempt =
                checkoutAppFunctions.confirmCheckoutPayment(
                    ConfirmCheckoutPaymentRequest(confirmationToken = secondPrepared.confirmationToken),
                )
            assertTrue(secondAttempt.success)
        }

    private fun stubAuthenticatedCheckoutFlow() {
        every { firebaseAuth.currentUser } returns mockUser
        every { mockUser.uid } returns "user_123"
        val sampleProduct =
            Product(
                id = "1",
                name = "Expresso Valíria",
                description = "Café forte",
                price = 12.5,
                imageUrl = "",
                category = "Cafés",
                isFavorite = false,
                quantityInCart = 2,
            )
        every { catalogRepository.getProducts() } returns flowOf(listOf(sampleProduct))
        every { addressProvider.getAddress() } returns
            DeliveryAddress(
                cep = "01001000",
                street = "Praça da Sé",
                city = "São Paulo",
                state = "SP",
                number = "42",
                recipientName = "Rhaenyra",
            )
        coEvery { checkoutRepository.createPreferenceForCart(listOf(sampleProduct)) } returns
            Result.success(
                MpPreferenceResponse(
                    id = "pref_999",
                    initPoint = "https://mpago.la/pay/999",
                    sandboxInitPoint = "https://sandbox.mercadopago.com.br/checkout/v1/redirect?pref_id=pref_999",
                ),
            )
        coEvery {
            checkoutRepository.saveOrder(
                userId = "user_123",
                itemsSummary = "2x Expresso Valíria",
                totalPrice = 25.0,
                status = "Aguardando Pagamento",
            )
        } returns Result.success("order_1")
    }
}
