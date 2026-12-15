package com.copilototemuco.app.model

import android.content.Context

/**
 * Parámetros reales del conductor y su JAC S3 2016 en Temuco / La Araucanía.
 */
data class CopilotSettings(
    val kmPerLiter: Double = 12.0,
    val fuelPriceClp: Int = 1320,
    val maintenancePerKm: Int = 30,
    val quepeTollClp: Int = 3600,
    val uberTollReimburseClp: Int = 3400,
    val lateralTollClp: Int = 900,
    val hasActiveTroncalTicket: Boolean = false,
    val targetNetPerHour: Int = 10000,
    val targetNetPerKm: Int = 420,
    val overlayDurationSec: Int = 12,
    val copilotEnabled: Boolean = true,
) {
    val fuelCostPerKm: Double
        get() = if (kmPerLiter > 0) fuelPriceClp / kmPerLiter else 110.0

    val totalCarCostPerKm: Double
        get() = fuelCostPerKm + maintenancePerKm

    companion object {
        private const val PREFS = "copiloto_temuco_prefs"

        fun load(context: Context): CopilotSettings {
            val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            return CopilotSettings(
                kmPerLiter = p.getFloat("km_per_liter", 12.0f).toDouble(),
                fuelPriceClp = p.getInt("fuel_price", 1320),
                maintenancePerKm = p.getInt("maint_per_km", 30),
                quepeTollClp = p.getInt("quepe_toll", 3600),
                uberTollReimburseClp = p.getInt("uber_toll_reimburse", 3400),
                lateralTollClp = p.getInt("lateral_toll", 900),
                hasActiveTroncalTicket = p.getBoolean("has_troncal_ticket", false),
                targetNetPerHour = p.getInt("target_net_hour", 10000),
                targetNetPerKm = p.getInt("target_net_km", 420),
                overlayDurationSec = p.getInt("overlay_sec", 12),
                copilotEnabled = p.getBoolean("copilot_enabled", true),
            )
        }

        fun save(context: Context, s: CopilotSettings) {
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .putFloat("km_per_liter", s.kmPerLiter.toFloat())
                .putInt("fuel_price", s.fuelPriceClp)
                .putInt("maint_per_km", s.maintenancePerKm)
                .putInt("quepe_toll", s.quepeTollClp)
                .putInt("uber_toll_reimburse", s.uberTollReimburseClp)
                .putInt("lateral_toll", s.lateralTollClp)
                .putBoolean("has_troncal_ticket", s.hasActiveTroncalTicket)
                .putInt("target_net_hour", s.targetNetPerHour)
                .putInt("target_net_km", s.targetNetPerKm)
                .putInt("overlay_sec", s.overlayDurationSec)
                .putBoolean("copilot_enabled", s.copilotEnabled)
                .apply()
        }

        fun saveLastCapturedText(context: Context, text: String) {
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .putString("last_captured_text", text.take(600))
                .apply()
        }

        fun loadLastCapturedText(context: Context): String {
            return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .getString("last_captured_text", "") ?: ""
        }
    }
}
