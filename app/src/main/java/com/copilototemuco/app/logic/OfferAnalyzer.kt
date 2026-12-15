package com.copilototemuco.app.logic

import com.copilototemuco.app.model.CopilotSettings
import java.text.Normalizer
import kotlin.math.max
import kotlin.math.roundToInt

enum class AraucaniaZone(val displayName: String) {
    TEMUCO_URBANO("Temuco / Padre Las Casas"),
    LABRANZA("Labranza / Poniente"),
    AEROPUERTO("Aeropuerto Km 692"),
    PILLANLELBUN_LAUTARO("Pillanlelbún / Lautaro"),
    FREIRE_SUR("Freire / Sur Peaje Quepe"),
}

enum class Verdict {
    ACCEPT,
    CAUTION,
    REJECT,
}

data class ParsedOffer(
    val offerClp: Int,
    val tripKm: Double,
    val tripMinutes: Int,
    val pickupKm: Double = 0.0,
    val pickupMinutes: Int = 0,
    val destinationText: String = "",
    val zoneOverride: AraucaniaZone? = null,
)

data class OfferEvaluation(
    val offer: ParsedOffer,
    val zone: AraucaniaZone,
    val verdict: Verdict,
    val headline: String,
    val tollBadge: String,
    val totalKmReal: Double,
    val totalMinutesReal: Int,
    val returnEmptyKm: Double,
    val fuelCostClp: Int,
    val maintenanceCostClp: Int,
    val tollOutOfPocketClp: Int,
    val netProfitClp: Int,
    val netPerHourClp: Int,
    val netPerKmClp: Int,
    val explanation: String,
)

/**
 * Motor de rentabilidad real diseñado específicamente para La Araucanía (Temuco,
 * Padre Las Casas, Labranza, Aeropuerto Km 692, Peaje Quepe, Freire, Pillanlelbún y Lautaro).
 */
object OfferAnalyzer {

    fun detectZone(destinationRaw: String): AraucaniaZone {
        val text = normalize(destinationRaw)
        if (text.isBlank()) return AraucaniaZone.TEMUCO_URBANO

        // 1. Aeropuerto La Araucanía (Km 692 — ANTES del Peaje Quepe)
        // Ojo: Uber suele mostrar "Longitudinal Sur Km 692, Freire". Si dice km 692 o aeropuerto
        // y NO va al pueblo de Freire después, se clasifica como Aeropuerto (sin peaje troncal).
        val mentionsAirport = text.contains("aeropuerto") ||
            text.contains("km 692") ||
            text.contains("km692") ||
            text.contains("692")
        val mentionsFreireTown = (text.contains("freire") && !mentionsAirport) ||
            text.contains("pitrufquen") ||
            text.contains("gorbea") ||
            text.contains("quepe") ||
            text.contains("lastarria") ||
            text.contains("loncoche") ||
            text.contains("allipen") ||
            text.contains("radal") ||
            text.contains("teodoro schmidt") ||
            text.contains("villarrica") ||
            text.contains("pucon")

        if (mentionsFreireTown) return AraucaniaZone.FREIRE_SUR
        if (mentionsAirport) return AraucaniaZone.AEROPUERTO

        // 2. Norte: Pillanlelbún / Miraflores / Lautaro / Cajón / Vilcún (posible Peaje Lateral $900)
        if (text.contains("pillanlelbun") ||
            text.contains("lautaro") ||
            text.contains("miraflores") ||
            text.contains("vilcun") ||
            text.contains("cajon") ||
            text.contains("perquenco") ||
            text.contains("pua")
        ) {
            return AraucaniaZone.PILLANLELBUN_LAUTARO
        }

        // 3. Poniente: Labranza / Nueva Imperial (sin peaje, pero vuelta vacía nocturna)
        if (text.contains("labranza") ||
            text.contains("nueva imperial") ||
            text.contains("imperial") ||
            text.contains("botrolhue") ||
            text.contains("cholchol") ||
            text.contains("boca budi")
        ) {
            return AraucaniaZone.LABRANZA
        }

        return AraucaniaZone.TEMUCO_URBANO
    }

    fun evaluate(offer: ParsedOffer, settings: CopilotSettings): OfferEvaluation {
        val zone = offer.zoneOverride ?: detectZone(offer.destinationText)

        // Distancia y tiempo de vuelta vacía estimada según zona nocturna
        val returnEmptyKm: Double
        val returnEmptyMin: Int
        val tollOutOfPocket: Int
        val tollBadge: String

        when (zone) {
            AraucaniaZone.FREIRE_SUR -> {
                // Peaje Quepe: Uber reembolsa ~$3.400 de ida (si tarifa actual es $3.600 pierdes $200)
                // + $3.600 completos de vuelta vacía que salen 100% de tu bolsillo.
                val idaGap = max(0, settings.quepeTollClp - settings.uberTollReimburseClp)
                tollOutOfPocket = settings.quepeTollClp + idaGap
                returnEmptyKm = max(18.0, offer.tripKm * 0.85)
                returnEmptyMin = max(18, (offer.tripMinutes * 0.80).roundToInt())
                tollBadge = "🚨 PEAJE QUEPE + VUELTA (-${formatClp(tollOutOfPocket)})"
            }

            AraucaniaZone.AEROPUERTO -> {
                // Aeropuerto Km 692 está ANTES del Peaje Quepe ($0 peaje), pero ojo con la vuelta vacía
                tollOutOfPocket = 0
                returnEmptyKm = max(16.0, offer.tripKm * 0.85)
                returnEmptyMin = max(16, (offer.tripMinutes * 0.80).roundToInt())
                tollBadge = "✈️ AEROPUERTO KM 692 · SIN PEAJE (ojo vuelta)"
            }

            AraucaniaZone.PILLANLELBUN_LAUTARO -> {
                val lateralFree = settings.hasActiveTroncalTicket
                tollOutOfPocket = if (lateralFree) 0 else settings.lateralTollClp
                returnEmptyKm = max(12.0, offer.tripKm * 0.75)
                returnEmptyMin = max(13, (offer.tripMinutes * 0.75).roundToInt())
                tollBadge = if (lateralFree) {
                    "🎟️ LATERAL GRATIS (<12h) · OJO VUELTA"
                } else {
                    "⚠️ PEAJE LATERAL (-${formatClp(tollOutOfPocket)}) + VUELTA"
                }
            }

            AraucaniaZone.LABRANZA -> {
                tollOutOfPocket = 0
                returnEmptyKm = max(10.0, offer.tripKm * 0.75)
                returnEmptyMin = max(12, (offer.tripMinutes * 0.70).roundToInt())
                tollBadge = "🌙 LABRANZA · SIN PEAJE (vuelta vacía)"
            }

            AraucaniaZone.TEMUCO_URBANO -> {
                tollOutOfPocket = 0
                returnEmptyKm = 0.0
                returnEmptyMin = 0
                tollBadge = "🏙️ TEMUCO / PLC · SIN PEAJE"
            }
        }

        val totalKmReal = max(0.5, offer.pickupKm + offer.tripKm + returnEmptyKm)
        val totalMinutesReal = max(2, offer.pickupMinutes + offer.tripMinutes + returnEmptyMin)

        val fuelCost = (totalKmReal * settings.fuelCostPerKm).roundToInt()
        val maintCost = (totalKmReal * settings.maintenancePerKm).roundToInt()
        val netProfit = offer.offerClp - fuelCost - maintCost - tollOutOfPocket

        val netPerHour = ((netProfit.toDouble() / totalMinutesReal) * 60.0).roundToInt()
        val netPerKm = (netProfit.toDouble() / totalKmReal).roundToInt()

        val verdict = when {
            netProfit <= 0 -> Verdict.REJECT
            netPerHour >= settings.targetNetPerHour && netPerKm >= settings.targetNetPerKm ->
                Verdict.ACCEPT
            netPerHour >= (settings.targetNetPerHour * 0.65).roundToInt() &&
                netPerKm >= (settings.targetNetPerKm * 0.65).roundToInt() ->
                Verdict.CAUTION
            else -> Verdict.REJECT
        }

        val headline = when (verdict) {
            Verdict.ACCEPT -> "ACEPTA"
            Verdict.CAUTION -> "EVALÚA"
            Verdict.REJECT -> if (netProfit <= 0) "PÉRDIDA · RECHAZA" else "RECHAZA"
        }

        val returnNote = if (returnEmptyKm > 0.0) {
            "Incluye ~${returnEmptyKm.roundToInt()} km de vuelta vacía"
        } else {
            "Quedas dentro de zona urbana"
        }

        val explanation = "Bencina -${formatClp(fuelCost)} · Desgaste -${formatClp(maintCost)}" +
            (if (tollOutOfPocket > 0) " · Peaje -${formatClp(tollOutOfPocket)}" else "") +
            " · $returnNote"

        return OfferEvaluation(
            offer = offer,
            zone = zone,
            verdict = verdict,
            headline = headline,
            tollBadge = tollBadge,
            totalKmReal = totalKmReal,
            totalMinutesReal = totalMinutesReal,
            returnEmptyKm = returnEmptyKm,
            fuelCostClp = fuelCost,
            maintenanceCostClp = maintCost,
            tollOutOfPocketClp = tollOutOfPocket,
            netProfitClp = netProfit,
            netPerHourClp = netPerHour,
            netPerKmClp = netPerKm,
            explanation = explanation,
        )
    }

    fun formatClp(amount: Int, showPlus: Boolean = false): String {
        val neg = amount < 0
        val digits = kotlin.math.abs(amount).toString()
        val sb = StringBuilder()
        for (i in digits.indices) {
            val fromRight = digits.length - i
            sb.append(digits[i])
            if (fromRight > 1 && fromRight % 3 == 1) {
                sb.append('.')
            }
        }
        return when {
            neg -> "-\$$sb"
            showPlus && amount > 0 -> "+\$$sb"
            else -> "\$$sb"
        }
    }

    private fun normalize(raw: String): String {
        val decomposed = Normalizer.normalize(raw.lowercase(), Normalizer.Form.NFD)
        return decomposed.replace(Regex("\\p{InCombiningDiacriticalMarks}+"), "")
    }
}
