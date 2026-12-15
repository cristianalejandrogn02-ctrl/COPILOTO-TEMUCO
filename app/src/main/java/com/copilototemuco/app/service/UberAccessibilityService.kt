package com.copilototemuco.app.service

import android.accessibilityservice.AccessibilityService
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import com.copilototemuco.app.logic.OfferAnalyzer
import com.copilototemuco.app.logic.UberOfferParser
import com.copilototemuco.app.model.CopilotSettings
import com.copilototemuco.app.overlay.OverlayManager

/**
 * Servicio de accesibilidad de SOLO LECTURA para Uber Driver (com.ubercab.driver).
 * Lee las ofertas entrantes en pantalla y muestra la tarjeta flotante de rentabilidad real.
 */
class UberAccessibilityService : AccessibilityService() {

    private var lastSignature: String = ""
    private var lastShownMs: Long = 0L

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        val pkg = event.packageName?.toString() ?: return
        if (pkg != UBER_DRIVER_PACKAGE) return

        val settings = CopilotSettings.load(this)
        if (!settings.copilotEnabled) return

        val root = rootInActiveWindow ?: return
        val texts = mutableListOf<String>()
        collectTexts(root, texts, 0)
        if (texts.isEmpty()) return

        val parsed = UberOfferParser.parseScreenTexts(texts) ?: return

        val signature = "${parsed.offerClp}_${parsed.tripKm}_${parsed.destinationText.take(24)}"
        val now = System.currentTimeMillis()
        if (signature == lastSignature && (now - lastShownMs) < DEDUP_WINDOW_MS) {
            return
        }

        lastSignature = signature
        lastShownMs = now
        CopilotSettings.saveLastCapturedText(this, texts.joinToString(" | "))

        val evaluation = OfferAnalyzer.evaluate(parsed, settings)
        OverlayManager.showEvaluation(
            context = this,
            evaluation = evaluation,
            durationSeconds = settings.overlayDurationSec,
        )
    }

    override fun onInterrupt() {
        OverlayManager.dismiss(this)
    }

    override fun onDestroy() {
        OverlayManager.dismiss(this)
        super.onDestroy()
    }

    private fun collectTexts(
        node: AccessibilityNodeInfo?,
        out: MutableList<String>,
        depth: Int,
    ) {
        if (node == null || depth > 18 || out.size > 80) return

        val text = node.text?.toString()?.trim()
        if (!text.isNullOrEmpty() && text.length <= 140) {
            out.add(text)
        } else {
            val desc = node.contentDescription?.toString()?.trim()
            if (!desc.isNullOrEmpty() && desc.length <= 140) {
                out.add(desc)
            }
        }

        val count = node.childCount
        for (i in 0 until count) {
            collectTexts(node.getChild(i), out, depth + 1)
        }
    }

    companion object {
        const val UBER_DRIVER_PACKAGE = "com.ubercab.driver"
        private const val DEDUP_WINDOW_MS = 15_000L
    }
}
