package com.liebeblack.divtrack.domain.model

import com.liebeblack.divtrack.core.common.error.DataError

/** Fallo de un proveedor concreto durante una sincronización. */
data class ProviderFailure(
    val providerId: String,
    val error: DataError,
)

/**
 * Estado de un proveedor tras un chequeo puntual.
 *
 * @param sources claves de tasa que el proveedor respondió (`oficial`, `paralelo`): una
 * conexión "sana" que devuelve JSON sin pares utilizables no cuenta como OK.
 * @param lastUpdatedAtMillis la marca de tiempo MÁS RECIENTE entre lo que trajo: alimenta
 * la edad del dato que se muestra en el diagnóstico. `null` si no publicó ninguna.
 * @param rateValues cifra de cada tasa que respondió esta fuente, para pintarla en Ajustes y
 * comparar proveedores sin otra petición de red.
 */
data class ProviderStatus(
    val providerId: String,
    val isOk: Boolean,
    val sources: List<String>,
    val lastUpdatedAtMillis: Long? = null,
    val error: ProviderFailure? = null,
    /**
     * Valor que trajo esta fuente para cada tasa (`oficial`, `paralelo`).
     *
     * El diagnóstico ya descargaba las cifras; antes las tiraba y solo enseñaba "OK". Con
     * ellas, Ajustes puede mostrar cuánto dijo cada API y detectar dos fuentes que no
     * coinciden, sin una sola petición extra.
     */
    val rateValues: Map<String, Double> = emptyMap(),
)

/** Valor de una tasa aportado por un proveedor concreto. */
data class ProviderRateValue(
    val providerId: String,
    val value: Double,
)

/** Dos o más fuentes publicaron la misma tasa con una diferencia mayor a la esperada. */
data class RateDisagreement(
    val sourceKey: String,
    val values: List<ProviderRateValue>,
    val percentSpread: Double,
)

/**
 * Diagnóstico completo de las fuentes: qué respondió cada una, en su orden de consulta.
 *
 * Alimenta la pantalla de Ajustes; se calcula contra las APIs de verdad en el momento del
 * chequeo, así que refleja el estado real del día y no una opinión cacheada.
 */
data class ProviderDiagnostics(
    val statuses: List<ProviderStatus>,
) {
    val allOk: Boolean get() = statuses.isNotEmpty() && statuses.all { it.isOk }

    val reachableCount: Int get() = statuses.count { it.isOk }

    val total: Int get() = statuses.size

    /**
     * Fuentes que publicaron la misma tasa con una diferencia superior a
     * [thresholdPercent]. Una discrepancia no es un error de red: es una señal de que una
     * de las cifras está atrasada o mal, y el usuario merece verlo antes de convertir.
     */
    fun disagreements(
        thresholdPercent: Double = DISAGREEMENT_THRESHOLD_PERCENT,
    ): List<RateDisagreement> = statuses
        .flatMap { status ->
            status.rateValues.map { (sourceKey, value) ->
                Triple(status.providerId, sourceKey, value)
            }
        }
        .groupBy { (_, sourceKey, _) -> sourceKey }
        .mapNotNull { (sourceKey, entries) ->
            val usable = entries.filter { (_, _, value) -> value.isFinite() && value > 0.0 }
            if (usable.size < 2) return@mapNotNull null
            val lowest = usable.minOf { (_, _, value) -> value }
            val highest = usable.maxOf { (_, _, value) -> value }
            val spread = (highest - lowest) / lowest * PERCENT_FACTOR
            if (spread <= thresholdPercent) return@mapNotNull null
            RateDisagreement(
                sourceKey = sourceKey,
                values = usable
                    .map { (providerId, _, value) -> ProviderRateValue(providerId, value) }
                    .sortedBy { value -> value.providerId },
                percentSpread = spread,
            )
        }
        .sortedBy { disagreement -> disagreement.sourceKey }

    private companion object {
        const val DISAGREEMENT_THRESHOLD_PERCENT = 1.0
        const val PERCENT_FACTOR = 100.0
    }
}
