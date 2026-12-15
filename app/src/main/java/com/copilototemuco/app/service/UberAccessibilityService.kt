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
 * Recorre todas las ventanas activas de Uber (incluyendo tarjetas emergentes sobre Waze/Maps)
 * y muestra la tarjeta flotante de rentabilidad real.
 */
class UberAccessibilityService : AccessibilityService() {

    private var lastSignature: String = ""
    private var lastShownMs: Long = 0L
    private var lastScanMs: Long = 0L

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return

        val now = System.currentTimeMillis()
        if (now - lastScanMs < MIN_SCAN_INTERVAL_MS) return
        lastScanMs = now

        val settings = CopilotSettings.load(this)
        if (!settings.copilotEnabled) return

        // Recolectar nodos de TODAS las ventanas que pertenezcan a Uber Driver
        // (funciona tanto dentro de Uber como cuando Uber lanza la oferta encima de Waze/Maps)
        val uberRoots = mutableListOf<AccessibilityNodeInfo>()

        val activeRoot = rootInActiveWindow
        if (activeRoot != null && isUberPackage(activeRoot.packageName?.toString())) {
            uberRoots.add(activeRoot)
        }

        try {
            val allWindows = windows
            if (allWindows != null) {
                for (win in allWindows) {
                    val r = win.root ?: continue
                    if (isUberPackage(r.packageName?.toString())) {
                        uberRoots.add(r)
                    }
                }
            }
        } catch (_: Exception) {
            // Respaldo: usar solo rootInActiveWindow
        }

        if (uberRoots.isEmpty()) return

        val texts = LinkedHashSet<String>()
        for (root in uberRoots) {
            collectTexts(root, texts, 0)
        }
        if (texts.isEmpty()) return

        val textList = texts.toList()
        // Guardar muestra de diagnóstico si contiene dígitos (para calibrar si Uber cambia formato)
        if (textList.any { it.contains("km", ignoreCase = true) || it.contains("CLP", ignoreCase = true) || it.contains("$") }) {
            CopilotSettings.saveLastCapturedText(this, textList.take(25).joinToString(" | "))
        }

        val parsed = UberOfferParser.parseScreenTexts(textList) ?: return

        val signature = "${parsed.offerClp}_${parsed.tripKm}_${parsed.destinationText.take(24)}"
        if (signature == lastSignature && (now - lastShownMs) < DEDUP_WINDOW_MS) {
            return
        }

        lastSignature = signature
        lastShownMs = now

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

    private fun isUberPackage(pkg: String?): Boolean {
        if (pkg.isNullOrBlank()) return false
        return pkg == UBER_DRIVER_PACKAGE || pkg.startsWith("com.ubercab")
    }

    private fun collectTexts(
        node: AccessibilityNodeInfo?,
        out: MutableSet<String>,
        depth: Int,
    ) {
        if (node == null || depth > 50 || out.size > 300) return

        val text = node.text?.toString()?.trim()
        if (!text.isNullOrEmpty() && text.length <= 160) {
            out.add(text)
        }
        val desc = node.contentDescription?.toString()?.trim()
        if (!desc.isNullOrEmpty() && desc.length <= 160) {
            out.add(desc)
        }

        val count = node.childCount
        for (i in 0 until count) {
            collectTexts(node.getChild(i), out, depth + 1)
        }
    }

    companion object {
        const val UBER_DRIVER_PACKAGE = "com.ubercab.driver"
        private const val DEDUP_WINDOW_MS = 12_000L
        private const val MIN_SCAN_INTERVAL_MS = 220L
    }
}
