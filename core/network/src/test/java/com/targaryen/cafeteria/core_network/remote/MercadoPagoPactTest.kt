package com.targaryen.cafeteria.core_network.remote

import au.com.dius.pact.consumer.dsl.PactDslJsonBody
import au.com.dius.pact.consumer.dsl.PactDslWithProvider
import au.com.dius.pact.consumer.junit.PactProviderRule
import au.com.dius.pact.consumer.junit.PactVerification
import au.com.dius.pact.core.model.RequestResponsePact
import au.com.dius.pact.core.model.annotations.Pact
import com.targaryen.cafeteria.core_network.model.MpBackUrls
import com.targaryen.cafeteria.core_network.model.MpItemRequest
import com.targaryen.cafeteria.core_network.model.MpPreferenceRequest
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class MercadoPagoPactTest {
    @get:Rule
    val mockProvider = PactProviderRule(PROVIDER_NAME, this)

    @Pact(consumer = CONSUMER_NAME)
    fun createPreferenceContract(builder: PactDslWithProvider): RequestResponsePact {
        val itemBody =
            PactDslJsonBody()
                .stringType("id", SAMPLE_ITEM_ID)
                .stringType("title", SAMPLE_ITEM_TITLE)
                .integerType("quantity", SAMPLE_ITEM_QUANTITY)
                .decimalType("unit_price", SAMPLE_ITEM_PRICE)
                .stringType("currency_id", CURRENCY_BRL)

        val backUrlsBody =
            PactDslJsonBody()
                .stringType("success", BACK_URL_SUCCESS)
                .stringType("failure", BACK_URL_FAILURE)
                .stringType("pending", BACK_URL_PENDING)

        val requestBody =
            PactDslJsonBody()
                .minArrayLike("items", 1, itemBody)
                .`object`("back_urls", backUrlsBody)
                .stringType("auto_return", AUTO_RETURN_APPROVED)
                .booleanType("expires", true)

        val responseBody =
            PactDslJsonBody()
                .stringType("id", SAMPLE_PREFERENCE_ID)
                .stringType("init_point", SAMPLE_INIT_POINT)
                .stringType("sandbox_init_point", SAMPLE_SANDBOX_INIT_POINT)

        return builder
            .given("credenciais de checkout validas")
            .uponReceiving("criacao de preferencia de pagamento do carrinho")
            .path(PREFERENCES_PATH)
            .method("POST")
            .matchHeader("Authorization", "^Bearer .+$", "Bearer $SAMPLE_TOKEN")
            .headers(mapOf("Content-Type" to "application/json"))
            .body(requestBody)
            .willRespondWith()
            .status(201)
            .headers(mapOf("Content-Type" to "application/json; charset=utf-8"))
            .body(responseBody)
            .toPact()
    }

    @Test
    @PactVerification(PROVIDER_NAME)
    fun createPreferenceMatchesMercadoPagoContract() =
        runTest {
            val httpClient = createPactTestHttpClient(mockProvider.url)
            val tokenProvider =
                object : MercadoPagoTokenProvider {
                    override fun getAccessToken(): String = SAMPLE_TOKEN

                    override fun getPublicKey(): String = SAMPLE_PUBLIC_KEY
                }
            val dataSource = MercadoPagoDataSource(httpClient = httpClient, tokenProvider = tokenProvider)
            val request =
                MpPreferenceRequest(
                    items =
                        listOf(
                            MpItemRequest(
                                id = SAMPLE_ITEM_ID,
                                title = SAMPLE_ITEM_TITLE,
                                quantity = SAMPLE_ITEM_QUANTITY,
                                unitPrice = SAMPLE_ITEM_PRICE,
                                currencyId = CURRENCY_BRL,
                            ),
                        ),
                    backUrls =
                        MpBackUrls(
                            success = BACK_URL_SUCCESS,
                            failure = BACK_URL_FAILURE,
                            pending = BACK_URL_PENDING,
                        ),
                    autoReturn = AUTO_RETURN_APPROVED,
                    expires = true,
                )

            try {
                val result = dataSource.createPreference(request)
                assertTrue(result.isSuccess)
                val response = result.getOrThrow()
                assertEquals(SAMPLE_PREFERENCE_ID, response.id)
                assertEquals(SAMPLE_INIT_POINT, response.initPoint)
                assertEquals(SAMPLE_SANDBOX_INIT_POINT, response.sandboxInitPoint)
            } finally {
                httpClient.close()
            }
        }

    companion object {
        private const val CONSUMER_NAME = "cafeteria-android"
        private const val PROVIDER_NAME = "mercadopago-api"
        private const val PREFERENCES_PATH = "/checkout/preferences"
        private const val SAMPLE_TOKEN = "TEST-TOKEN-123"
        private const val SAMPLE_PUBLIC_KEY = "TEST-PUBLIC-KEY"
        private const val SAMPLE_ITEM_ID = "item_dragon_latte"
        private const val SAMPLE_ITEM_TITLE = "Dragonfire Latte"
        private const val SAMPLE_ITEM_QUANTITY = 2
        private const val SAMPLE_ITEM_PRICE = 18.5
        private const val CURRENCY_BRL = "BRL"
        private const val BACK_URL_SUCCESS = "cafeteria://checkout/success"
        private const val BACK_URL_FAILURE = "cafeteria://checkout/failure"
        private const val BACK_URL_PENDING = "cafeteria://checkout/pending"
        private const val AUTO_RETURN_APPROVED = "approved"
        private const val SAMPLE_PREFERENCE_ID = "pref_987654321"
        private const val SAMPLE_INIT_POINT =
            "https://www.mercadopago.com.br/checkout/v1/redirect?pref_id=pref_987654321"
        private const val SAMPLE_SANDBOX_INIT_POINT =
            "https://sandbox.mercadopago.com.br/checkout/v1/redirect?pref_id=pref_987654321"
    }
}
