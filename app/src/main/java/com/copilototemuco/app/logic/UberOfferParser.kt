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
    )

    // Ejemplos: "CLP 8.638", "CLP 8,638", "$8.638", "CLP 12,450"
    private val clpRegex = Regex(
        """(?:CLP\s*|\$\s*)(\d{1,3}(?:[.,]\d{3})+|\d{4,6})\b""",
        RegexOption.IGNORE_CASE,
    )

    // Ejemplos: "25,05 km", "2.1 km", "16 km"
    private val kmRegex = Regex(
        """(\d{1,3}(?:[.,]\d{1,2})?)\s*km\b""",
        RegexOption.IGNORE_CASE,
    )

    // Ejemplos: "23 min", "5 min", "1 h 10 min"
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

        // 1. Extraer monto en CLP (tomar el monto principal más razonable entre $1.000 y $250.000)
        val amounts = clpRegex.findAll(joined)
            .mapNotNull { m ->
                val raw = m.groupValues[1].replace(".", "").replace(",", "")
                raw.toIntOrNull()
            }
            .filter { it in 1000..250000 }
            .toList()
        val offerClp = amounts.firstOrNull() ?: return null

        // 2. Extraer distancias en km (si hay 2: primera suele ser recogida, segunda el viaje)
        val kms = kmRegex.findAll(joined)
            .mapNotNull { m ->
                m.groupValues[1].replace(",", ".").toDoubleOrNull()
            }
            .filter { it in 0.1..300.0 }
            .toList()

        if (kms.isEmpty()) return null

        val pickupKm: Double
        val tripKm: Double
        if (kms.size >= 2) {
            pickupKm = kms[0]
            tripKm = kms[1]
        } else {
            pickupKm = 0.0
            tripKm = kms[0]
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
                // Respaldo estimado a 35 km/h si no se leyó tiempo explícito
                pickupMin = 0
                tripMin = (tripKm * 1.8).toInt().coerceAtLeast(4)
            }
        }

        // 4. Extraer direcciones / destino (buscar nodos que parezcan dirección o comuna)
        val addressCandidates = nodes.filter { line ->
            val l = line.lowercase()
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
                    l.contains("cajón") ||
                    l.contains(",")
                )
        }

        // La última dirección suele ser el destino del viaje (primera es recogida, última es bajada)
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
