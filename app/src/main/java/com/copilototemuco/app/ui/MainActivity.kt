package com.copilototemuco.app.ui

import android.content.ComponentName
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.text.TextUtils
import android.view.View
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.copilototemuco.app.R
import com.copilototemuco.app.logic.AraucaniaZone
import com.copilototemuco.app.logic.OfferAnalyzer
import com.copilototemuco.app.logic.ParsedOffer
import com.copilototemuco.app.logic.Verdict
import com.copilototemuco.app.model.CopilotSettings
import com.copilototemuco.app.overlay.OverlayManager
import com.copilototemuco.app.service.UberAccessibilityService
import com.google.android.material.switchmaterial.SwitchMaterial
import kotlin.math.roundToInt

class MainActivity : AppCompatActivity() {

    private lateinit var tvOverlayStatus: TextView
    private lateinit var tvAccessibilityStatus: TextView
    private lateinit var swCopilotEnabled: SwitchMaterial
    private lateinit var swTroncalTicket: SwitchMaterial

    private lateinit var etEvalOffer: EditText
    private lateinit var etEvalKm: EditText
    private lateinit var etEvalMin: EditText
    private lateinit var spZone: Spinner
    private lateinit var tvManualResult: TextView

    private lateinit var etKmPerLiter: EditText
    private lateinit var etFuelPrice: EditText
    private lateinit var etQuepeToll: EditText
    private lateinit var etLateralToll: EditText
    private lateinit var etTargetHour: EditText
    private lateinit var etTargetKm: EditText
    private lateinit var tvLastDebug: TextView

    private var settings = CopilotSettings()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        bindViews()
        setupZoneSpinner()
        loadIntoUi()
        setupListeners()
    }

    override fun onResume() {
        super.onResume()
        refreshPermissionStatus()
        refreshLastCaptured()
    }

    private fun bindViews() {
        tvOverlayStatus = findViewById(R.id.tvOverlayStatus)
        tvAccessibilityStatus = findViewById(R.id.tvAccessibilityStatus)
        swCopilotEnabled = findViewById(R.id.swCopilotEnabled)
        swTroncalTicket = findViewById(R.id.swTroncalTicket)

        etEvalOffer = findViewById(R.id.etEvalOffer)
        etEvalKm = findViewById(R.id.etEvalKm)
        etEvalMin = findViewById(R.id.etEvalMin)
        spZone = findViewById(R.id.spZone)
        tvManualResult = findViewById(R.id.tvManualResult)

        etKmPerLiter = findViewById(R.id.etKmPerLiter)
        etFuelPrice = findViewById(R.id.etFuelPrice)
        etQuepeToll = findViewById(R.id.etQuepeToll)
        etLateralToll = findViewById(R.id.etLateralToll)
        etTargetHour = findViewById(R.id.etTargetHour)
        etTargetKm = findViewById(R.id.etTargetKm)
        tvLastDebug = findViewById(R.id.tvLastDebug)
    }

    private fun setupZoneSpinner() {
        val labels = AraucaniaZone.entries.map { it.displayName }
        val adapter = ArrayAdapter(this, android.R.layout.simple_spinner_item, labels)
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
        spZone.adapter = adapter
    }

    private fun loadIntoUi() {
        settings = CopilotSettings.load(this)
        swCopilotEnabled.isChecked = settings.copilotEnabled
        swTroncalTicket.isChecked = settings.hasActiveTroncalTicket
        etKmPerLiter.setText(settings.kmPerLiter.toString())
        etFuelPrice.setText(settings.fuelPriceClp.toString())
        etQuepeToll.setText(settings.quepeTollClp.toString())
        etLateralToll.setText(settings.lateralTollClp.toString())
        etTargetHour.setText(settings.targetNetPerHour.toString())
        etTargetKm.setText(settings.targetNetPerKm.toString())
    }

    private fun setupListeners() {
        findViewById<Button>(R.id.btnGrantOverlay).setOnClickListener {
            val intent = Intent(
                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:$packageName"),
            )
            startActivity(intent)
        }

        findViewById<Button>(R.id.btnGrantAccessibility).setOnClickListener {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        }

        swCopilotEnabled.setOnCheckedChangeListener { _, isChecked ->
            settings = settings.copy(copilotEnabled = isChecked)
            CopilotSettings.save(this, settings)
        }

        swTroncalTicket.setOnCheckedChangeListener { _, isChecked ->
            settings = settings.copy(hasActiveTroncalTicket = isChecked)
            CopilotSettings.save(this, settings)
            val msg = if (isChecked) {
                "Ticket Troncal activo: peaje lateral se calculará en \$0"
            } else {
                "Peaje lateral vuelto a ${OfferAnalyzer.formatClp(settings.lateralTollClp)}"
            }
            Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
        }

        findViewById<Button>(R.id.btnSimFreire).setOnClickListener {
            runSimulation(
                ParsedOffer(
                    offerClp = 8638,
                    tripKm = 25.0,
                    tripMinutes = 23,
                    destinationText = "Freire, La Araucanía, Chile",
                ),
            )
        }

        findViewById<Button>(R.id.btnSimTemuco).setOnClickListener {
            runSimulation(
                ParsedOffer(
                    offerClp = 5690,
                    tripKm = 5.3,
                    tripMinutes = 8,
                    destinationText = "Temuco, La Araucanía, Chile",
                ),
            )
        }

        findViewById<Button>(R.id.btnSimLabranza).setOnClickListener {
            runSimulation(
                ParsedOffer(
                    offerClp = 5333,
                    tripKm = 16.3,
                    tripMinutes = 20,
                    destinationText = "Labranza, Temuco, Chile",
                ),
            )
        }

        findViewById<Button>(R.id.btnSimAirport).setOnClickListener {
            runSimulation(
                ParsedOffer(
                    offerClp = 13500,
                    tripKm = 20.0,
                    tripMinutes = 20,
                    destinationText = "Aeropuerto La Araucanía, Km 692, Freire",
                ),
            )
        }

        findViewById<Button>(R.id.btnEvaluateManual).setOnClickListener {
            evaluateManual()
        }

        findViewById<Button>(R.id.btnSaveSettings).setOnClickListener {
            saveSettingsFromUi()
        }
    }

    private fun runSimulation(offer: ParsedOffer) {
        val eval = OfferAnalyzer.evaluate(offer, settings)
        if (OverlayManager.canDrawOverlays(this)) {
            OverlayManager.showEvaluation(this, eval, durationSeconds = 10)
        } else {
            Toast.makeText(
                this,
                "Activa primero el permiso 'Tarjeta flotante sobre Uber' para verla flotar.",
                Toast.LENGTH_LONG,
            ).show()
        }
        showManualText(eval)
    }

    private fun evaluateManual() {
        val amount = etEvalOffer.text.toString().filter { it.isDigit() }.toIntOrNull() ?: 0
        val km = etEvalKm.text.toString().replace(",", ".").toDoubleOrNull() ?: 0.0
        val mins = etEvalMin.text.toString().filter { it.isDigit() }.toIntOrNull()
            ?: (km * 1.8).roundToInt().coerceAtLeast(5)

        if (amount <= 0 || km <= 0.0) {
            Toast.makeText(this, "Ingresa al menos el monto y los km.", Toast.LENGTH_SHORT).show()
            return
        }

        val zone = AraucaniaZone.entries[spZone.selectedItemPosition]
        val offer = ParsedOffer(
            offerClp = amount,
            tripKm = km,
            tripMinutes = mins,
            zoneOverride = zone,
        )
        val eval = OfferAnalyzer.evaluate(offer, settings)
        showManualText(eval)
        if (OverlayManager.canDrawOverlays(this)) {
            OverlayManager.showEvaluation(this, eval, durationSeconds = 10)
        }
    }

    private fun showManualText(eval: com.copilototemuco.app.logic.OfferEvaluation) {
        val colorRes = when (eval.verdict) {
            Verdict.ACCEPT -> R.color.mint
            Verdict.CAUTION -> R.color.peach
            Verdict.REJECT -> R.color.rose
        }
        tvManualResult.visibility = View.VISIBLE
        tvManualResult.setTextColor(ContextCompat.getColor(this, colorRes))
        tvManualResult.text = buildString {
            append("${eval.headline} · Limpio real: ${OfferAnalyzer.formatClp(eval.netProfitClp, true)}\n")
            append("${eval.tollBadge}\n")
            append("${OfferAnalyzer.formatClp(eval.netPerHourClp)}/h · ${OfferAnalyzer.formatClp(eval.netPerKmClp)}/km real\n")
            append(eval.explanation)
        }
    }

    private fun saveSettingsFromUi() {
        val kmL = etKmPerLiter.text.toString().replace(",", ".").toDoubleOrNull()?.coerceIn(5.0, 30.0)
            ?: settings.kmPerLiter
        val fuel = etFuelPrice.text.toString().toIntOrNull()?.coerceIn(500, 3000)
            ?: settings.fuelPriceClp
        val quepe = etQuepeToll.text.toString().toIntOrNull()?.coerceIn(0, 15000)
            ?: settings.quepeTollClp
        val lateral = etLateralToll.text.toString().toIntOrNull()?.coerceIn(0, 5000)
            ?: settings.lateralTollClp
        val targetH = etTargetHour.text.toString().toIntOrNull()?.coerceIn(3000, 50000)
            ?: settings.targetNetPerHour
        val targetKm = etTargetKm.text.toString().toIntOrNull()?.coerceIn(100, 3000)
            ?: settings.targetNetPerKm

        settings = settings.copy(
            kmPerLiter = kmL,
            fuelPriceClp = fuel,
            quepeTollClp = quepe,
            lateralTollClp = lateral,
            targetNetPerHour = targetH,
            targetNetPerKm = targetKm,
        )
        CopilotSettings.save(this, settings)
        Toast.makeText(this, "Configuración guardada ✅", Toast.LENGTH_SHORT).show()
    }

    private fun refreshPermissionStatus() {
        val overlayOk = OverlayManager.canDrawOverlays(this)
        tvOverlayStatus.text = if (overlayOk) "Activo ✅" else "Pendiente de activar"
        tvOverlayStatus.setTextColor(
            ContextCompat.getColor(this, if (overlayOk) R.color.mint else R.color.peach),
        )

        val accOk = isAccessibilityServiceEnabled()
        tvAccessibilityStatus.text = if (accOk) "Activo ✅" else "Pendiente de activar"
        tvAccessibilityStatus.setTextColor(
            ContextCompat.getColor(this, if (accOk) R.color.mint else R.color.peach),
        )
    }

    private fun refreshLastCaptured() {
        val last = CopilotSettings.loadLastCapturedText(this)
        tvLastDebug.text = if (last.isBlank()) {
            "Última oferta leída en Uber: aún ninguna (abre Uber Driver para detectar ofertas)."
        } else {
            "Última oferta leída en Uber:\n$last"
        }
    }

    private fun isAccessibilityServiceEnabled(): Boolean {
        val expected = ComponentName(this, UberAccessibilityService::class.java).flattenToString()
        val enabledServices = Settings.Secure.getString(
            contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
        ) ?: return false

        val splitter = TextUtils.SimpleStringSplitter(':')
        splitter.setString(enabledServices)
        while (splitter.hasNext()) {
            if (splitter.next().equals(expected, ignoreCase = true)) {
                return true
            }
        }
        return false
    }
}
