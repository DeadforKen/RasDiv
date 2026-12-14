package com.liebeblack.divtrack.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * El diagnóstico de fuentes ahora conserva la cifra de cada proveedor. La detección de
 * discrepancias es la parte "inteligente": no gasta red, pero avisa cuando dos APIs publican
 * la misma tasa con una diferencia que el usuario debe ver antes de convertir.
 */
class ProviderDiagnosticsTest {

    @Test
    fun `detecta dos fuentes que no coinciden en el oficial`() {
        val diagnostics = ProviderDiagnostics(
            statuses = listOf(
                status("DolarAPI", mapOf("oficial" to 866.56)),
                status("ExchangeRateAPI", mapOf("oficial" to 880.0)),
                status("Yadio", mapOf("paralelo" to 954.55)),
            ),
        )

        val disagreement = diagnostics.disagreements().single()

        assertEquals("oficial", disagreement.sourceKey)
        assertEquals(listOf("DolarAPI", "ExchangeRateAPI"), disagreement.values.map { it.providerId })
        assertTrue(disagreement.percentSpread > 1.0)
    }

    @Test
    fun `no avisa cuando las fuentes coinciden dentro del margen`() {
        val diagnostics = ProviderDiagnostics(
            statuses = listOf(
                status("DolarAPI", mapOf("oficial" to 866.56)),
                status("ExchangeRateAPI", mapOf("oficial" to 867.0)),
            ),
        )

        assertTrue(diagnostics.disagreements().isEmpty())
    }

    @Test
    fun `no compara tasas de distinto tipo`() {
        val diagnostics = ProviderDiagnostics(
            statuses = listOf(
                status("DolarAPI", mapOf("oficial" to 866.56)),
                status("Yadio", mapOf("paralelo" to 954.55)),
            ),
        )

        assertTrue(diagnostics.disagreements().isEmpty())
    }

    @Test
    fun `ignora valores no utilizables`() {
        val diagnostics = ProviderDiagnostics(
            statuses = listOf(
                status("DolarAPI", mapOf("oficial" to 866.56)),
                status("ExchangeRateAPI", mapOf("oficial" to 0.0)),
                status("DolarVZLA", mapOf("oficial" to Double.NaN)),
            ),
        )

        assertTrue(diagnostics.disagreements().isEmpty())
    }

    private fun status(providerId: String, values: Map<String, Double>) = ProviderStatus(
        providerId = providerId,
        isOk = true,
        sources = values.keys.toList(),
        rateValues = values,
    )
}
