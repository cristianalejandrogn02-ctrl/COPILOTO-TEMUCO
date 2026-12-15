package com.copilototemuco.app.overlay

import android.content.Context
import android.graphics.PixelFormat
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import com.copilototemuco.app.R
import com.copilototemuco.app.logic.OfferAnalyzer
import com.copilototemuco.app.logic.OfferEvaluation
import com.copilototemuco.app.logic.Verdict
import kotlin.math.roundToInt

/**
 * Muestra la tarjeta flotante Midnight Cockpit en la parte superior de la pantalla
 * sin bloquear los toques en Uber Driver.
 */
object OverlayManager {

    private var currentView: View? = null
    private val mainHandler = Handler(Looper.getMainLooper())
    private var hideRunnable: Runnable? = null

    fun canDrawOverlays(context: Context): Boolean = Settings.canDrawOverlays(context)

    fun showEvaluation(
        context: Context,
        evaluation: OfferEvaluation,
        durationSeconds: Int = 12,
    ) {
        if (!canDrawOverlays(context)) return

        mainHandler.post {
            dismissInternal(context)

            val appCtx = context.applicationContext
            val wm = appCtx.getSystemService(Context.WINDOW_SERVICE) as WindowManager
            val view = LayoutInflater.from(appCtx).inflate(R.layout.overlay_offer_card, null)

            bindEvaluation(appCtx, view, evaluation)

            view.findViewById<View>(R.id.btnDismiss).setOnClickListener {
                dismiss(appCtx)
            }
            view.setOnClickListener {
                dismiss(appCtx)
            }

            val density = appCtx.resources.displayMetrics.density
            val marginPx = (14 * density).roundToInt()
            val topOffsetPx = (44 * density).roundToInt()
            val screenWidth = appCtx.resources.displayMetrics.widthPixels

            val params = WindowManager.LayoutParams(
                screenWidth - (marginPx * 2),
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT,
            ).apply {
                gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
                y = topOffsetPx
            }

            try {
                wm.addView(view, params)
                currentView = view
                val runnable = Runnable { dismissInternal(appCtx) }
                hideRunnable = runnable
                mainHandler.postDelayed(runnable, durationSeconds.coerceIn(5, 30) * 1000L)
            } catch (_: Exception) {
                currentView = null
            }
        }
    }

    fun dismiss(context: Context) {
        mainHandler.post { dismissInternal(context.applicationContext) }
    }

    private fun dismissInternal(context: Context) {
        hideRunnable?.let { mainHandler.removeCallbacks(it) }
        hideRunnable = null
        currentView?.let { view ->
            try {
                val wm = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
                wm.removeView(view)
            } catch (_: Exception) {
                // La vista ya pudo haber sido removida
            }
        }
        currentView = null
    }

    private fun bindEvaluation(context: Context, view: View, eval: OfferEvaluation) {
        val root = view.findViewById<LinearLayout>(R.id.overlayRoot)
        val tvVerdict = view.findViewById<TextView>(R.id.tvVerdict)
        val tvNetProfit = view.findViewById<TextView>(R.id.tvNetProfit)
        val tvTollBadge = view.findViewById<TextView>(R.id.tvTollBadge)
        val tvPerHour = view.findViewById<TextView>(R.id.tvPerHour)
        val tvPerKm = view.findViewById<TextView>(R.id.tvPerKm)
        val tvOfferSummary = view.findViewById<TextView>(R.id.tvOfferSummary)
        val tvExplanation = view.findViewById<TextView>(R.id.tvExplanation)

        val (bgRes, accentColor) = when (eval.verdict) {
            Verdict.ACCEPT -> R.drawable.bg_overlay_mint to ContextCompat.getColor(context, R.color.mint)
            Verdict.CAUTION -> R.drawable.bg_overlay_peach to ContextCompat.getColor(context, R.color.peach)
            Verdict.REJECT -> R.drawable.bg_overlay_rose to ContextCompat.getColor(context, R.color.rose)
        }

        root.setBackgroundResource(bgRes)
        tvVerdict.text = eval.headline
        tvVerdict.setTextColor(accentColor)

        tvNetProfit.text = OfferAnalyzer.formatClp(eval.netProfitClp, showPlus = true)
        tvNetProfit.setTextColor(accentColor)

        tvTollBadge.text = eval.tollBadge
        tvTollBadge.setTextColor(
            if (eval.tollOutOfPocketClp > 0) {
                ContextCompat.getColor(context, R.color.rose)
            } else {
                ContextCompat.getColor(context, R.color.sky)
            },
        )

        tvPerHour.text = "${OfferAnalyzer.formatClp(eval.netPerHourClp)}/h"
        tvPerKm.text = "${OfferAnalyzer.formatClp(eval.netPerKmClp)}/km"
        val kmRounded = (eval.totalKmReal * 10).roundToInt() / 10.0
        tvOfferSummary.text = "${OfferAnalyzer.formatClp(eval.offer.offerClp)} · $kmRounded km"
        tvExplanation.text = eval.explanation
    }
}
