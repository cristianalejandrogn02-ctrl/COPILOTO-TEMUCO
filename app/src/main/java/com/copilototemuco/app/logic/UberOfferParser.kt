package com.copilototemuco.app.logic

import java.text.Normalizer

/**
 * Extrae monto CLP, km, minutos y dirección destino desde el texto visible
 * en la tarjeta de solicitud de viaje de Uber Driver en Chile.
 */
object UberOfferParser {

    // Pantallas de Uber que NO son solicitudes entrantes (evitar falsos positivos)
    private val ignoredScreens = listOf(
        "historial de ganancias",
        "desglose de la tarifa",
        "billetera",
        "retirar ganancias",
        "estadisticas",
        "como calculamos",
        "resumen semanal",
        "fin de las actividades",
        "ver detalles",
    )

    // Señales de que sí es una tarjeta de oferta activa de Uber Driver
    private val offerHints = listOf(
        "aceptar",
        "uberx",
        "prioridad",
        "comfort",
        "viaje",
        "distancia",
        "excluir",
        "match",
        "radar",
        "solicitud",
        "exclusivo",
        "min",
    )

    // Soporta: "CLP 8.638", "CLP 8,638", "$8.638", "$ 8.638", "CLP8638"
    private val clpPrefixRegex = Regex(
        """(?:CLP\s*|\$\s*)(\d{1,3}(?:[.,]\d{3})+|\d{4,6})\b""",
        RegexOption.IGNORE_CASE,
    )

    // Soporta: "8.638 CLP", "8,638 CLP"
    private val clpSuffixRegex = Regex(
        """\b(\d{1,3}(?:[.,]\d{3})+|\d{4,6})\s*CLP\b""",
        RegexOption.IGNORE_CASE,
    )

    // Ejemplos: "25,05 km", "2.1 km", "16 km"
    private val kmRegex = Regex(
        """(\d{1,3}(?:[.,]\d{1,2})?)\s*km\b""",
        RegexOption.IGNORE_CASE,
    )

    // Metros (por si la recogida aparece como "650 m" y el viaje en km)
    private val metersRegex = Regex(
        """\b(\d{2,4})\s*m\b""",
        RegexOption.IGNORE_CASE,
    )

    // Ejemplos: "23 min", "5 min"
    private val minRegex = Regex(
        """(\d{1,3})\s*min\b""",
        RegexOption.IGNORE_CASE,
    )

    private val hourMinRegex = Regex(
        """(\d)\s*h(?:oras?)?\s*(\d{1,2})?\s*min?""",
        RegexOption.IGNORE_CASE,
    )

    fun parseScreenTexts(nodes: List<String>): ParsedOffer? {
        if (nodes.isEmpty()) return null
        val joined = nodes.joinToString("\n")
        val lower = Normalizer.normalize(joined.lowercase(), Normalizer.Form.NFD)
            .replace(Regex("\\p{InCombiningDiacriticalMarks}+"), "")

        // Evitar disparar en historial o billetera
        if (ignoredScreens.any { lower.contains(it) }) return null

        // Debe parecer una tarjeta de oferta
        val hasOfferHint = offerHints.any { lower.contains(it) }
        if (!hasOfferHint) return null

        // 1. Extraer monto en CLP (prefijo o sufijo, rango razonable $1.000 - $250.000)
        val amounts = mutableListOf<Int>()
        for (m in clpPrefixRegex.findAll(joined)) {
            val raw = m.groupValues[1].replace(".", "").replace(",", "")
            val value = raw.toIntOrNull()
            if (value != null && value in 1000..250000) amounts.add(value)
        }
        if (amounts.isEmpty()) {
            for (m in clpSuffixRegex.findAll(joined)) {
                val raw = m.groupValues[1].replace(".", "").replace(",", "")
                val value = raw.toIntOrNull()
                if (value != null && value in 1000..250000) amounts.add(value)
            }
        }
        val offerClp = amounts.firstOrNull() ?: return null

        // 2. Extraer distancias (km y metros)
        val distancesKm = mutableListOf<Double>()
        for (node in nodes) {
            for (m in kmRegex.findAll(node)) {
                val v = m.groupValues[1].replace(",", ".").toDoubleOrNull()
                if (v != null && v in 0.1..300.0) distancesKm.add(v)
            }
            for (m in metersRegex.findAll(node)) {
                val meters = m.groupValues[1].toDoubleOrNull()
                if (meters != null && meters in 50.0..2000.0) {
                    distancesKm.add(meters / 1000.0)
                }
            }
        }

        // 3. Extraer tiempos en minutos
        val mins = mutableListOf<Int>()
        for (node in nodes) {
            val hm = hourMinRegex.find(node)
            if (hm != null) {
                val h = hm.groupValues[1].toIntOrNull() ?: 0
                val m = hm.groupValues[2].toIntOrNull() ?: 0
                mins.add(h * 60 + m)
            } else {
                for (mMatch in minRegex.findAll(node)) {
                    val mVal = mMatch.groupValues[1].toIntOrNull()
                    if (mVal != null && mVal in 1..240) {
                        mins.add(mVal)
                    }
                }
            }
        }

        // Requiere al menos una distancia o un tiempo para confirmar que es una oferta real
        if (distancesKm.isEmpty() && mins.isEmpty()) return null

        val pickupKm: Double
        val tripKm: Double
        when {
            distancesKm.size >= 2 -> {
                pickupKm = distancesKm[0]
                tripKm = distancesKm[1]
            }
            distancesKm.size == 1 -> {
                pickupKm = 0.0
                tripKm = distancesKm[0]
            }
            else -> {
                // Respaldo por tiempo si Uber solo mostró minutos
                val estMin = mins.last()
                pickupKm = 0.0
                tripKm = (estMin * 0.55).coerceAtLeast(1.5)
            }
        }

        val pickupMin: Int
        val tripMin: Int
        when {
            mins.size >= 2 -> {
                pickupMin = mins[0]
                tripMin = mins[1]
            }
            mins.size == 1 -> {
                pickupMin = 0
                tripMin = mins[0]
            }
            else -> {
                pickupMin = 0
                tripMin = (tripKm * 1.8).toInt().coerceAtLeast(4)
            }
        }

        // 4. Extraer direcciones / destino
        val addressCandidates = nodes.filter { line ->
            val l = Normalizer.normalize(line.lowercase(), Normalizer.Form.NFD)
                .replace(Regex("\\p{InCombiningDiacriticalMarks}+"), "")
            line.length >= 6 && (
                l.contains("temuco") ||
                    l.contains("padre las casas") ||
                    l.contains("freire") ||
                    l.contains("labranza") ||
                    l.contains("lautaro") ||
                    l.contains("pillanlelb") ||
                    l.contains("araucan") ||
                    l.contains("aeropuerto") ||
                    l.contains("km 692") ||
                    l.contains("quepe") ||
                    l.contains("miraflores") ||
                    l.contains("pitrufqu") ||
                    l.contains("vilc") ||
                    l.contains("cajon") ||
                    l.contains(",")
                )
        }

        val destination = when {
            addressCandidates.size >= 2 -> addressCandidates.last()
            addressCandidates.size == 1 -> addressCandidates.first()
            else -> joined
        }

        return ParsedOffer(
            offerClp = offerClp,
            tripKm = tripKm,
            tripMinutes = tripMin,
            pickupKm = pickupKm,
            pickupMinutes = pickupMin,
            destinationText = destination,
        )
    }
}
