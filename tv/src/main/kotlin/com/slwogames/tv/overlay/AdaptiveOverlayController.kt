package com.slwogames.tv.overlay

import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.TextView
import kotlin.math.roundToInt

data class AdaptiveBlockUi(
    val arabicText: String,
    val normX: Float,
    val normY: Float,
    val normW: Float,
    val normH: Float,
    val bgHex: String,
    val fgHex: String,
    val isBottom: Boolean
)

/**
 * Full-screen transparent overlay canvas over HDMI.
 * Sizes every Arabic box proportionally to the original English text (small words stay small,
 * large headings stay large) and uses the exact sampled game background color.
 */
class AdaptiveOverlayController(private val context: Context) {
    private val handler = Handler(Looper.getMainLooper())
    private var wm: WindowManager? = null
    private var canvasLayout: FrameLayout? = null
    private var attached = false
    private var hideRunnable: Runnable? = null

    @Volatile var visible = true
    @Volatile var fontScale = 1.0f

    fun attach(useAccessibility: Boolean = false): Boolean {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            handler.post { attach(useAccessibility) }
            return true
        }
        if (attached) return true

        val manager = (if (useAccessibility) {
            SlwoAccessibilityService.instance?.getSystemService(Context.WINDOW_SERVICE)
        } else {
            context.getSystemService(Context.WINDOW_SERVICE)
        }) as? WindowManager ?: return false

        val winType = if (useAccessibility) {
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY
        } else {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        }

        val root = FrameLayout(context).apply {
            layoutDirection = View.LAYOUT_DIRECTION_LTR
            visibility = View.GONE
        }

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            winType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON,
            PixelFormat.TRANSLUCENT
        )

        return runCatching {
            manager.addView(root, params)
            wm = manager
            canvasLayout = root
            attached = true
            true
        }.getOrDefault(false)
    }

    fun renderBlocks(blocks: List<AdaptiveBlockUi>, autoHideMs: Long = 9_000L) {
        handler.post {
            if (!attached) {
                attach(useAccessibility = !Settings.canDrawOverlays(context) && SlwoAccessibilityService.isRunning)
            }
            val root = canvasLayout ?: return@post
            root.removeAllViews()

            if (!visible || blocks.isEmpty()) {
                root.visibility = View.GONE
                return@post
            }

            val dm = context.resources.displayMetrics
            val screenW = dm.widthPixels
            val screenH = dm.heightPixels

            for (b in blocks) {
                val bgBase = runCatching { Color.parseColor(b.bgHex) }.getOrDefault(Color.parseColor("#0A0E17"))
                val bgColor = Color.argb(238, Color.red(bgBase), Color.green(bgBase), Color.blue(bgBase))
                val fgColor = runCatching { Color.parseColor(b.fgHex) }.getOrDefault(Color.WHITE)

                // Match Arabic font size proportionally to the original English bounding box height!
                val boxHeightPx = b.normH * screenH
                val dynamicTextPx = if (b.isBottom) {
                    (boxHeightPx * 0.56f).coerceIn(26f, 52f) * fontScale
                } else {
                    (boxHeightPx * 0.58f).coerceIn(18f, 46f) * fontScale
                }

                val padH = (dynamicTextPx * 0.45f).roundToInt().coerceIn(8, 22)
                val padV = (dynamicTextPx * 0.18f).roundToInt().coerceIn(3, 12)

                val tv = TextView(context).apply {
                    text = b.arabicText
                    layoutDirection = View.LAYOUT_DIRECTION_RTL
                    textDirection = View.TEXT_DIRECTION_RTL
                    gravity = if (b.isBottom) Gravity.CENTER else Gravity.START or Gravity.CENTER_VERTICAL
                    setTextColor(fgColor)
                    setTextSize(TypedValue.COMPLEX_UNIT_PX, dynamicTextPx)
                    typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
                    setPadding(padH, padV, padH, padV)
                    background = GradientDrawable().apply {
                        cornerRadius = (dynamicTextPx * 0.35f).coerceIn(6f, 16f)
                        setColor(bgColor)
                    }
                }

                val leftPx = (b.normX * screenW).roundToInt().coerceIn(8, screenW - 80)
                val topPx = (b.normY * screenH).roundToInt().coerceIn(8, screenH - 48)
                val targetW = (b.normW * screenW).roundToInt().coerceAtLeast(60)
                val maxAllowedW = (screenW - leftPx - 12).coerceAtLeast(60)
                tv.minWidth = targetW.coerceAtMost(maxAllowedW)
                tv.maxWidth = (targetW * 1.25f).roundToInt().coerceAtMost(maxAllowedW)

                val lp = FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.WRAP_CONTENT,
                    FrameLayout.LayoutParams.WRAP_CONTENT
                ).apply {
                    leftMargin = leftPx
                    topMargin = topPx
                }
                root.addView(tv, lp)
            }

            root.visibility = View.VISIBLE
            hideRunnable?.let { handler.removeCallbacks(it) }
            val r = Runnable { root.visibility = View.GONE }
            hideRunnable = r
            handler.postDelayed(r, autoHideMs)
        }
    }

    fun detach() {
        handler.post {
            if (attached) runCatching { wm?.removeView(canvasLayout) }
            attached = false
        }
    }
}
