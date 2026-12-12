package com.example.callershieldapp

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.text.TextUtils
import android.util.Log
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import kotlin.math.roundToInt

/**
 * Управляет плавающим поп-апом поверх экрана входящего звонка (SYSTEM_ALERT_WINDOW).
 * Работает напрямую через WindowManager на главном потоке без запуска фонового Service.
 */
object CallerOverlayController {

    private const val TAG = "CallerOverlay"

    private enum class OverlayMode {
        NONE,
        LOADING,
        MANUAL_PROMPT,
        RESULT,
        ERROR
    }

    private val mainHandler = Handler(Looper.getMainLooper())
    private var windowManager: WindowManager? = null
    private var rootContainer: FrameLayout? = null
    private var cardContainer: LinearLayout? = null
    private var headerContainer: LinearLayout? = null
    private var brandLabelView: TextView? = null
    private var closeBtnView: TextView? = null
    private var bodyContainer: LinearLayout? = null
    private var statusBadgeView: TextView? = null
    private var layoutParams: WindowManager.LayoutParams? = null
    private var currentMode: OverlayMode = OverlayMode.NONE

    fun canDrawOverlays(context: Context): Boolean = Settings.canDrawOverlays(context)

    fun showLoading(context: Context, phone: String) {
        val appContext = context.applicationContext
        runOnMain {
            if (!canDrawOverlays(appContext)) return@runOnMain
            ensureAttached(appContext)
            currentMode = OverlayMode.LOADING

            val palette = OverlayPalette.from(appContext)
            applyChromePalette(appContext, palette)
            applyBadge(
                text = appContext.getString(R.string.overlay_badge_checking),
                bgColor = palette.warningContainer,
                textColor = palette.onWarningContainer
            )

            val body = bodyContainer ?: return@runOnMain
            body.removeAllViews()

            body.addView(buildPhoneTextView(appContext, OsintReportParser.formatPhonePretty(phone), palette))

            val row = LinearLayout(appContext).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(0, dp(appContext, 10), 0, dp(appContext, 2))
            }
            val progress = ProgressBar(appContext, null, android.R.attr.progressBarStyleSmall).apply {
                isIndeterminate = true
                indeterminateTintList = ColorStateList.valueOf(palette.primaryAccent)
            }
            val label = TextView(appContext).apply {
                text = appContext.getString(R.string.overlay_loading_message)
                textSize = 14f
                setTextColor(palette.textSecondary)
                setPadding(dp(appContext, 10), 0, 0, 0)
            }
            row.addView(progress)
            row.addView(label)
            body.addView(row)
        }
    }

    fun showManualPrompt(
        context: Context,
        phone: String,
        onCheckNow: () -> Unit
    ) {
        val appContext = context.applicationContext
        runOnMain {
            if (!canDrawOverlays(appContext)) return@runOnMain
            ensureAttached(appContext)
            currentMode = OverlayMode.MANUAL_PROMPT

            val palette = OverlayPalette.from(appContext)
            applyChromePalette(appContext, palette)
            applyBadge(
                text = appContext.getString(R.string.overlay_badge_manual),
                bgColor = palette.neutralPillBg,
                textColor = palette.neutralPillText
            )

            val body = bodyContainer ?: return@runOnMain
            body.removeAllViews()

            body.addView(buildPhoneTextView(appContext, OsintReportParser.formatPhonePretty(phone), palette))

            val hint = TextView(appContext).apply {
                text = appContext.getString(R.string.overlay_manual_hint)
                textSize = 13f
                setTextColor(palette.textSecondary)
                setPadding(0, dp(appContext, 6), 0, dp(appContext, 12))
            }
            body.addView(hint)

            val checkBtn = buildActionButton(
                context = appContext,
                label = appContext.getString(R.string.overlay_check_now_button),
                bgColor = palette.primaryAccent,
                textColor = 0xFFFFFFFF.toInt(),
                strokeColor = null
            ) {
                onCheckNow()
            }
            body.addView(
                checkBtn,
                LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                )
            )
        }
    }

    fun showResult(context: Context, report: OsintReportParser.ParsedCallerReport) {
        val appContext = context.applicationContext
        runOnMain {
            if (!canDrawOverlays(appContext)) return@runOnMain
            ensureAttached(appContext)
            currentMode = OverlayMode.RESULT

            val palette = OverlayPalette.from(appContext)
            applyChromePalette(appContext, palette)
            val (badgeText, badgeBg, badgeFg) = when (report.riskLevel) {
                OsintReportParser.RiskLevel.HIGH -> Triple(
                    report.interestCount?.let {
                        appContext.getString(R.string.overlay_badge_high_interest, it)
                    } ?: appContext.getString(R.string.risk_high_label),
                    palette.dangerContainer,
                    palette.onDangerContainer
                )
                OsintReportParser.RiskLevel.CAUTION -> Triple(
                    report.interestCount?.let {
                        appContext.getString(R.string.overlay_badge_caution_interest, it)
                    } ?: appContext.getString(R.string.risk_caution_label),
                    palette.warningContainer,
                    palette.onWarningContainer
                )
                OsintReportParser.RiskLevel.LOW -> Triple(
                    appContext.getString(R.string.risk_low_label),
                    palette.safeContainer,
                    palette.onSafeContainer
                )
                OsintReportParser.RiskLevel.UNKNOWN -> Triple(
                    appContext.getString(R.string.risk_unknown_label),
                    palette.neutralPillBg,
                    palette.neutralPillText
                )
            }
            applyBadge(badgeText, badgeBg, badgeFg)

            val body = bodyContainer ?: return@runOnMain
            body.removeAllViews()

            val primaryTitle = report.displayName?.takeIf { it.isNotBlank() }
                ?: report.carrier?.takeIf { it.isNotBlank() }
                ?: appContext.getString(R.string.overlay_unknown_caller_name)

            body.addView(TextView(appContext).apply {
                text = primaryTitle
                textSize = 18f
                setTypeface(Typeface.DEFAULT_BOLD)
                setTextColor(palette.textPrimary)
                maxLines = 2
                ellipsize = TextUtils.TruncateAt.END
            })

            body.addView(buildPhoneTextView(appContext, report.phone, palette, topPadDp = 2))

            val metaParts = listOfNotNull(
                report.carrier?.takeIf { it.isNotBlank() && it != primaryTitle },
                report.region?.takeIf { it.isNotBlank() },
                report.ageOrDob?.takeIf { it.isNotBlank() }
            )
            if (metaParts.isNotEmpty()) {
                body.addView(TextView(appContext).apply {
                    text = metaParts.joinToString(" · ")
                    textSize = 13.5f
                    setTextColor(palette.textSecondary)
                    setPadding(0, dp(appContext, 4), 0, 0)
                    maxLines = 2
                    ellipsize = TextUtils.TruncateAt.END
                })
            }

            if (report.phonebookTags.isNotEmpty()) {
                val tagRow = LinearLayout(appContext).apply {
                    orientation = LinearLayout.HORIZONTAL
                    setPadding(0, dp(appContext, 10), 0, 0)
                }
                val visibleTags = report.phonebookTags.take(3)
                visibleTags.forEachIndexed { index, tag ->
                    val chip = TextView(appContext).apply {
                        text = tag
                        textSize = 12f
                        setTextColor(palette.chipText)
                        maxLines = 1
                        ellipsize = TextUtils.TruncateAt.END
                        background = roundedDrawable(palette.chipBg, dp(appContext, 8).toFloat(), null)
                        setPadding(dp(appContext, 8), dp(appContext, 4), dp(appContext, 8), dp(appContext, 4))
                    }
                    val lp = LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT
                    ).apply {
                        if (index > 0) leftMargin = dp(appContext, 6)
                    }
                    tagRow.addView(chip, lp)
                }
                report.extraNamesCount?.takeIf { it > 0 }?.let { extra ->
                    val moreChip = TextView(appContext).apply {
                        text = "+$extra"
                        textSize = 12f
                        setTypeface(Typeface.MONOSPACE, Typeface.BOLD)
                        setTextColor(palette.neutralPillText)
                        background = roundedDrawable(palette.neutralPillBg, dp(appContext, 8).toFloat(), null)
                        setPadding(dp(appContext, 8), dp(appContext, 4), dp(appContext, 8), dp(appContext, 4))
                    }
                    val lp = LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT
                    ).apply { leftMargin = dp(appContext, 6) }
                    tagRow.addView(moreChip, lp)
                }
                body.addView(tagRow)
            }

            // Раскрываемый полный отчёт прямо внутри поп-апа
            val fullScroll = ScrollView(appContext).apply {
                visibility = View.GONE
                setPadding(0, dp(appContext, 10), 0, 0)
            }
            val fullText = TextView(appContext).apply {
                text = report.rawText
                textSize = 12.5f
                setTextColor(palette.textPrimary)
                background = roundedDrawable(palette.chipBg, dp(appContext, 12).toFloat(), palette.outlineColor)
                setPadding(dp(appContext, 10), dp(appContext, 8), dp(appContext, 10), dp(appContext, 8))
            }
            fullScroll.addView(fullText)
            val scrollLp = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(appContext, 190)
            ).apply {
                topMargin = dp(appContext, 10)
            }
            body.addView(fullScroll, scrollLp)

            val actionsRow = LinearLayout(appContext).apply {
                orientation = LinearLayout.HORIZONTAL
                setPadding(0, dp(appContext, 12), 0, 0)
            }

            var expanded = false
            lateinit var toggleBtn: Button
            toggleBtn = buildActionButton(
                context = appContext,
                label = appContext.getString(R.string.overlay_expand_button),
                bgColor = palette.secondaryBtnBg,
                textColor = palette.textPrimary,
                strokeColor = palette.outlineColor
            ) {
                expanded = !expanded
                fullScroll.visibility = if (expanded) View.VISIBLE else View.GONE
                toggleBtn.text = appContext.getString(
                    if (expanded) R.string.overlay_collapse_button else R.string.overlay_expand_button
                )
            }
            val toggleLp = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                rightMargin = dp(appContext, 8)
            }
            actionsRow.addView(toggleBtn, toggleLp)

            val openAppBtn = buildActionButton(
                context = appContext,
                label = appContext.getString(R.string.overlay_open_app_button),
                bgColor = palette.primaryAccent,
                textColor = 0xFFFFFFFF.toInt(),
                strokeColor = null
            ) {
                val intent = Intent(appContext, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                }
                appContext.startActivity(intent)
                dismiss()
            }
            val openLp = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            actionsRow.addView(openAppBtn, openLp)

            body.addView(actionsRow)
        }
    }

    fun showError(
        context: Context,
        phone: String,
        errorMessage: String,
        onRetry: () -> Unit
    ) {
        val appContext = context.applicationContext
        runOnMain {
            if (!canDrawOverlays(appContext)) return@runOnMain
            ensureAttached(appContext)
            currentMode = OverlayMode.ERROR

            val palette = OverlayPalette.from(appContext)
            applyChromePalette(appContext, palette)
            applyBadge(
                text = appContext.getString(R.string.overlay_badge_error),
                bgColor = palette.dangerContainer,
                textColor = palette.onDangerContainer
            )

            val body = bodyContainer ?: return@runOnMain
            body.removeAllViews()

            body.addView(buildPhoneTextView(appContext, OsintReportParser.formatPhonePretty(phone), palette))
            body.addView(TextView(appContext).apply {
                text = errorMessage
                textSize = 13.5f
                setTextColor(palette.textSecondary)
                setPadding(0, dp(appContext, 6), 0, dp(appContext, 12))
                maxLines = 3
                ellipsize = TextUtils.TruncateAt.END
            })

            val retryBtn = buildActionButton(
                context = appContext,
                label = appContext.getString(R.string.overlay_retry_button),
                bgColor = palette.primaryAccent,
                textColor = 0xFFFFFFFF.toInt(),
                strokeColor = null
            ) {
                onRetry()
            }
            body.addView(
                retryBtn,
                LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                )
            )
        }
    }

    fun dismissIfStillTransient() {
        runOnMain {
            if (currentMode == OverlayMode.LOADING || currentMode == OverlayMode.MANUAL_PROMPT) {
                dismissInternal()
            }
        }
    }

    fun dismiss() {
        runOnMain { dismissInternal() }
    }

    private fun dismissInternal() {
        val root = rootContainer
        val wm = windowManager
        if (root != null && wm != null) {
            try {
                wm.removeViewImmediate(root)
            } catch (e: Exception) {
                Log.w(TAG, "Error removing overlay view", e)
            }
        }
        rootContainer = null
        cardContainer = null
        headerContainer = null
        brandLabelView = null
        closeBtnView = null
        bodyContainer = null
        statusBadgeView = null
        layoutParams = null
        currentMode = OverlayMode.NONE
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun ensureAttached(appContext: Context) {
        if (rootContainer != null && rootContainer?.isAttachedToWindow == true) {
            return
        }
        dismissInternal()

        val wm = appContext.getSystemService(Context.WINDOW_SERVICE) as WindowManager
        windowManager = wm

        val palette = OverlayPalette.from(appContext)
        val screenHeight = appContext.resources.displayMetrics.heightPixels

        val windowType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        val flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            windowType,
            flags,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            x = 0
            // Размещаем ниже стандартного heads-up уведомления звонка, не перекрывая нижние кнопки
            y = dp(appContext, 156)
        }
        layoutParams = params

        val wrapper = FrameLayout(appContext).apply {
            setPadding(dp(appContext, 12), 0, dp(appContext, 12), 0)
        }

        val card = LinearLayout(appContext).apply {
            orientation = LinearLayout.VERTICAL
            background = roundedDrawable(palette.cardBg, dp(appContext, 20).toFloat(), palette.outlineColor)
            elevation = dp(appContext, 12).toFloat()
            clipToOutline = true
        }
        cardContainer = card

        // Верхняя полоса поп-апа (сланец + ручка перетаскивания + бейдж + кнопка закрыть 48x48dp)
        val header = LinearLayout(appContext).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundColor(palette.headerBg)
            setPadding(dp(appContext, 14), dp(appContext, 8), dp(appContext, 6), dp(appContext, 8))
        }
        headerContainer = header

        val brandLabel = TextView(appContext).apply {
            text = "CallerShield"
            textSize = 13f
            setTypeface(Typeface.DEFAULT_BOLD)
            setTextColor(palette.headerText)
            setPadding(0, 0, dp(appContext, 8), 0)
        }
        brandLabelView = brandLabel
        header.addView(brandLabel)

        val badge = TextView(appContext).apply {
            textSize = 11.5f
            setTypeface(Typeface.DEFAULT_BOLD)
            setPadding(dp(appContext, 8), dp(appContext, 3), dp(appContext, 8), dp(appContext, 3))
        }
        statusBadgeView = badge
        header.addView(badge)

        val spacer = View(appContext)
        header.addView(spacer, LinearLayout.LayoutParams(0, 1, 1f))

        val closeBtn = TextView(appContext).apply {
            text = "✕"
            textSize = 16f
            gravity = Gravity.CENTER
            setTextColor(palette.headerMutedText)
            minWidth = dp(appContext, 48)
            minHeight = dp(appContext, 48)
            contentDescription = appContext.getString(R.string.overlay_close_cd)
            setOnClickListener { dismiss() }
        }
        closeBtnView = closeBtn
        header.addView(closeBtn)

        // Перетаскивание поп-апа по вертикали, чтобы не перекрывать кнопки звонилки
        var startY = 0
        var touchStartY = 0f
        header.setOnTouchListener { _, event ->
            val lp = layoutParams ?: return@setOnTouchListener false
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    startY = lp.y
                    touchStartY = event.rawY
                    false
                }
                MotionEvent.ACTION_MOVE -> {
                    val delta = (event.rawY - touchStartY).roundToInt()
                    lp.y = (startY + delta).coerceIn(dp(appContext, 20), screenHeight - dp(appContext, 160))
                    try {
                        wm.updateViewLayout(wrapper, lp)
                    } catch (_: Exception) {
                    }
                    true
                }
                else -> false
            }
        }

        val body = LinearLayout(appContext).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(appContext, 16), dp(appContext, 14), dp(appContext, 16), dp(appContext, 16))
        }
        bodyContainer = body

        card.addView(header, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        card.addView(body, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        wrapper.addView(card, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))

        try {
            wm.addView(wrapper, params)
            rootContainer = wrapper
        } catch (e: Exception) {
            Log.e(TAG, "Failed to add overlay view", e)
        }
    }

    private fun applyChromePalette(context: Context, palette: OverlayPalette) {
        cardContainer?.background = roundedDrawable(
            palette.cardBg,
            dp(context, 20).toFloat(),
            palette.outlineColor
        )
        headerContainer?.setBackgroundColor(palette.headerBg)
        brandLabelView?.setTextColor(palette.headerText)
        closeBtnView?.setTextColor(palette.headerMutedText)
    }

    private fun applyBadge(text: String, bgColor: Int, textColor: Int) {
        val badge = statusBadgeView ?: return
        badge.text = text
        badge.setTextColor(textColor)
        badge.background = roundedDrawable(bgColor, dp(badge.context, 10).toFloat(), null)
    }

    private fun buildPhoneTextView(
        context: Context,
        phone: String,
        palette: OverlayPalette,
        topPadDp: Int = 0
    ): TextView {
        return TextView(context).apply {
            text = phone.ifBlank { context.getString(R.string.unknown_number) }
            textSize = 16f
            typeface = Typeface.MONOSPACE
            fontFeatureSettings = "tnum"
            setTextColor(palette.textPrimary)
            setPadding(0, dp(context, topPadDp), 0, 0)
        }
    }

    private fun buildActionButton(
        context: Context,
        label: String,
        bgColor: Int,
        textColor: Int,
        strokeColor: Int?,
        onClick: () -> Unit
    ): Button {
        return Button(context).apply {
            text = label
            isAllCaps = false
            textSize = 13.5f
            setTypeface(Typeface.DEFAULT_BOLD)
            setTextColor(textColor)
            background = roundedDrawable(bgColor, dp(context, 12).toFloat(), strokeColor)
            minHeight = dp(context, 48)
            minimumHeight = dp(context, 48)
            setPadding(dp(context, 12), dp(context, 10), dp(context, 12), dp(context, 10))
            stateListAnimator = null
            setOnClickListener { onClick() }
        }
    }

    private fun roundedDrawable(fillColor: Int, radiusPx: Float, strokeColor: Int?): GradientDrawable {
        return GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = radiusPx
            setColor(fillColor)
            if (strokeColor != null) {
                setStroke(3, strokeColor)
            }
        }
    }

    private fun dp(context: Context, value: Int): Int =
        (value * context.resources.displayMetrics.density).roundToInt()

    private fun runOnMain(block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            block()
        } else {
            mainHandler.post(block)
        }
    }

    private data class OverlayPalette(
        val headerBg: Int,
        val headerText: Int,
        val headerMutedText: Int,
        val cardBg: Int,
        val outlineColor: Int,
        val textPrimary: Int,
        val textSecondary: Int,
        val primaryAccent: Int,
        val secondaryBtnBg: Int,
        val chipBg: Int,
        val chipText: Int,
        val safeContainer: Int,
        val onSafeContainer: Int,
        val warningContainer: Int,
        val onWarningContainer: Int,
        val dangerContainer: Int,
        val onDangerContainer: Int,
        val neutralPillBg: Int,
        val neutralPillText: Int
    ) {
        companion object {
            fun from(context: Context): OverlayPalette {
                val night = (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
                    Configuration.UI_MODE_NIGHT_YES
                return if (night) {
                    OverlayPalette(
                        headerBg = 0xFF0A161F.toInt(),
                        headerText = 0xFFE8F1F6.toInt(),
                        headerMutedText = 0xFF9FB4C2.toInt(),
                        cardBg = 0xFF132430.toInt(),
                        outlineColor = 0xFF284254.toInt(),
                        textPrimary = 0xFFEBF2F7.toInt(),
                        textSecondary = 0xFFA4BBC9.toInt(),
                        primaryAccent = 0xFF1C759E.toInt(),
                        secondaryBtnBg = 0xFF1A3040.toInt(),
                        chipBg = 0xFF1C3344.toInt(),
                        chipText = 0xFFD2E4F0.toInt(),
                        safeContainer = 0xFF114031.toInt(),
                        onSafeContainer = 0xFF7CE8BE.toInt(),
                        warningContainer = 0xFF47310D.toInt(),
                        onWarningContainer = 0xFFF4C56D.toInt(),
                        dangerContainer = 0xFF4E1720.toInt(),
                        onDangerContainer = 0xFFFF98A2.toInt(),
                        neutralPillBg = 0xFF213747.toInt(),
                        neutralPillText = 0xFFC8DAE6.toInt()
                    )
                } else {
                    OverlayPalette(
                        headerBg = 0xFF102533.toInt(),
                        headerText = 0xFFF4F8FA.toInt(),
                        headerMutedText = 0xFFB8CAD6.toInt(),
                        cardBg = 0xFFFFFFFF.toInt(),
                        outlineColor = 0xFFD0DCE4.toInt(),
                        textPrimary = 0xFF0E1D27.toInt(),
                        textSecondary = 0xFF4B606E.toInt(),
                        primaryAccent = 0xFF125A7D.toInt(),
                        secondaryBtnBg = 0xFFF1F5F8.toInt(),
                        chipBg = 0xFFEBF1F5.toInt(),
                        chipText = 0xFF1D3545.toInt(),
                        safeContainer = 0xFFD9F5E9.toInt(),
                        onSafeContainer = 0xFF0C5A3E.toInt(),
                        warningContainer = 0xFFFEF0D4.toInt(),
                        onWarningContainer = 0xFF7D4B07.toInt(),
                        dangerContainer = 0xFFFDE3E6.toInt(),
                        onDangerContainer = 0xFF991B28.toInt(),
                        neutralPillBg = 0xFF203A4D.toInt(),
                        neutralPillText = 0xFFE5EFF5.toInt()
                    )
                }
            }
        }
    }
}
