package com.targaryen.cafeteria.core_network.remote

import au.com.dius.pact.consumer.dsl.PactDslJsonBody
import au.com.dius.pact.consumer.dsl.PactDslWithProvider
import au.com.dius.pact.consumer.junit.PactProviderRule
import au.com.dius.pact.consumer.junit.PactVerification
import au.com.dius.pact.core.model.RequestResponsePact
import au.com.dius.pact.core.model.annotations.Pact
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class ViaCepPactTest {
    @get:Rule
    val mockProvider = PactProviderRule(PROVIDER_NAME, this)

    @Pact(consumer = CONSUMER_NAME)
    fun fetchAddressContract(builder: PactDslWithProvider): RequestResponsePact {
        val responseBody =
            PactDslJsonBody()
                .stringType("cep", SAMPLE_CEP_FORMATTED)
                .stringType("logradouro", SAMPLE_STREET)
                .stringType("complemento", SAMPLE_COMPLEMENT)
                .stringType("bairro", SAMPLE_DISTRICT)
                .stringType("localidade", SAMPLE_CITY)
                .stringType("uf", SAMPLE_STATE)

        return builder
            .given("CEP 01001000 cadastrado")
            .uponReceiving("consulta de endereco por CEP valido")
            .path(CEP_PATH)
            .method("GET")
            .willRespondWith()
            .status(200)
            .headers(mapOf("Content-Type" to "application/json; charset=utf-8"))
            .body(responseBody)
            .toPact()
    }

    @Test
    @PactVerification(PROVIDER_NAME)
    fun fetchAddressByCepMatchesViaCepContract() =
        runTest {
            val httpClient = createPactTestHttpClient(mockProvider.url)
            val dataSource = ViaCepDataSource(httpClient = httpClient)

            try {
                val result = dataSource.fetchAddressByCep(SAMPLE_CEP_FORMATTED)
                assertTrue(result.isSuccess)
                val response = result.getOrThrow()
                assertEquals(SAMPLE_CEP_FORMATTED, response.cep)
                assertEquals(SAMPLE_STREET, response.logradouro)
                assertEquals(SAMPLE_DISTRICT, response.bairro)
                assertEquals(SAMPLE_CITY, response.localidade)
                assertEquals(SAMPLE_STATE, response.uf)
            } finally {
                httpClient.close()
            }
        }

    companion object {
        private const val CONSUMER_NAME = "cafeteria-android"
        private const val PROVIDER_NAME = "viacep-api"
        private const val SAMPLE_CEP_FORMATTED = "01001-000"
        private const val CEP_PATH = "/ws/01001000/json/"
        private const val SAMPLE_STREET = "Praca da Se"
        private const val SAMPLE_COMPLEMENT = "lado impar"
        private const val SAMPLE_DISTRICT = "Se"
        private const val SAMPLE_CITY = "Sao Paulo"
        private const val SAMPLE_STATE = "SP"
    }
}
