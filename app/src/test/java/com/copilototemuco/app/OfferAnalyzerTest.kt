package com.copilototemuco.app

import com.copilototemuco.app.logic.AraucaniaZone
import com.copilototemuco.app.logic.OfferAnalyzer
import com.copilototemuco.app.logic.ParsedOffer
import com.copilototemuco.app.logic.UberOfferParser
import com.copilototemuco.app.logic.Verdict
import com.copilototemuco.app.model.CopilotSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OfferAnalyzerTest {

    private val settings = CopilotSettings()

    @Test
    fun freireTripOf8638IsRejectedDueToQuepeTollAndEmptyReturn() {
        val offer = ParsedOffer(
            offerClp = 8638,
            tripKm = 25.0,
            tripMinutes = 23,
            destinationText = "Avenida J. Schleyer, Freire, La Araucanía, Chile",
        )
        val eval = OfferAnalyzer.evaluate(offer, settings)
        assertEquals(AraucaniaZone.FREIRE_SUR, eval.zone)
        assertEquals(3800, eval.tollOutOfPocketClp)
        assertEquals(Verdict.REJECT, eval.verdict)
        assertTrue(eval.netProfitClp < 0)
    }

    @Test
    fun airportKm692IsDetectedWithoutQuepeToll() {
        val offer = ParsedOffer(
            offerClp = 14000,
            tripKm = 20.0,
            tripMinutes = 20,
            destinationText = "Longitudinal Sur Km 692, Freire, Chile",
        )
        val eval = OfferAnalyzer.evaluate(offer, settings)
        assertEquals(AraucaniaZone.AEROPUERTO, eval.zone)
        assertEquals(0, eval.tollOutOfPocketClp)
    }

    @Test
    fun temucoUrbanShortHighPayTripIsAccepted() {
        val offer = ParsedOffer(
            offerClp = 5690,
            tripKm = 5.3,
            tripMinutes = 8,
            destinationText = "Pasaje Antioquia, Temuco, La Araucanía, Chile",
        )
        val eval = OfferAnalyzer.evaluate(offer, settings)
        assertEquals(AraucaniaZone.TEMUCO_URBANO, eval.zone)
        assertEquals(Verdict.ACCEPT, eval.verdict)
        assertTrue(eval.netProfitClp > 4500)
    }

    @Test
    fun pillanlelbunLateralTollBecomesZeroWithActiveTroncalTicket() {
        val offer = ParsedOffer(
            offerClp = 9400,
            tripKm = 14.0,
            tripMinutes = 18,
            destinationText = "Miraflores, Lautaro, Araucanía, Chile",
        )
        val withoutTicket = OfferAnalyzer.evaluate(offer, settings.copy(hasActiveTroncalTicket = false))
        val withTicket = OfferAnalyzer.evaluate(offer, settings.copy(hasActiveTroncalTicket = true))
        assertEquals(900, withoutTicket.tollOutOfPocketClp)
        assertEquals(0, withTicket.tollOutOfPocketClp)
    }

    @Test
    fun uberOfferParserExtractsActiveOfferAndIgnoresEarningsHistory() {
        val activeOfferNodes = listOf(
            "UberX",
            "CLP 8,638",
            "4 min (1,5 km) de distancia",
            "23 min (25,0 km) de viaje",
            "Avenida Caupolicán, Temuco",
            "Freire, La Araucanía, Chile",
            "Aceptar",
        )
        val parsed = UberOfferParser.parseScreenTexts(activeOfferNodes)
        assertNotNull(parsed)
        assertEquals(8638, parsed!!.offerClp)
        assertEquals(1.5, parsed.pickupKm, 0.01)
        assertEquals(25.0, parsed.tripKm, 0.01)
        assertEquals(AraucaniaZone.FREIRE_SUR, OfferAnalyzer.detectZone(parsed.destinationText))

        val historyNodes = listOf(
            "Historial de ganancias",
            "CLP 8,638",
            "25 km",
            "Aceptar",
        )
        assertNull(UberOfferParser.parseScreenTexts(historyNodes))

        val suffixFormatNodes = listOf(
            "Exclusivo",
            "5.333 CLP",
            "3 min (650 m)",
            "18 min (14,2 km)",
            "Labranza, Temuco",
        )
        val parsedSuffix = UberOfferParser.parseScreenTexts(suffixFormatNodes)
        assertNotNull(parsedSuffix)
        assertEquals(5333, parsedSuffix!!.offerClp)
        assertEquals(0.65, parsedSuffix.pickupKm, 0.01)
        assertEquals(14.2, parsedSuffix.tripKm, 0.01)
    }
}
