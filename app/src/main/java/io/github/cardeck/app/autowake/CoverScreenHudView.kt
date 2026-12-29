package io.github.cardeck.app.autowake

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.text.TextUtils
import android.util.TypedValue
import android.view.GestureDetector
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowInsets
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import io.github.cardeck.app.carui.MusicBridge
import io.github.cardeck.app.carui.NowPlaying
import io.github.cardeck.app.core.StatusStrings
import io.github.cardeck.app.navigation.AmapAutoNavigation
import io.github.cardeck.app.navigation.AmapLinkNavigation
import io.github.cardeck.app.navigation.AmapNavigation
import io.github.cardeck.app.navigation.BaiduNavigation
import io.github.cardeck.app.navigation.GoogleNavigation
import io.github.cardeck.app.navigation.NavigationCue
import io.github.cardeck.app.navigation.withDisplayInstruction
import io.github.cardeck.app.session.CarDeckRepo
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Borderless pure-black (#000000) OLED navigation HUD for Galaxy Z Flip7 cover screen (displayId=1).
 * Floats crisp guidance/clock typography and minimal pill controls directly on black glass
 * while keeping displayGroupId=0 awake so CarPlay touch remains interactive when folded.
 */
@SuppressLint("SetTextI18n", "ClickableViewAccessibility")
internal class CoverScreenHudView(
    context: Context,
    private val onToggleDim: (dimmed: Boolean) -> Unit,
    private val onHide: () -> Unit,
) : FrameLayout(context) {

    private val density = context.resources.displayMetrics.density
    private val strings = StatusStrings(context.resources::getString)
    private val clockFmt = SimpleDateFormat("HH:mm", Locale.getDefault())
    private val dateFmt = SimpleDateFormat("M月d日 E", Locale.getDefault())
    private val etaFmt = SimpleDateFormat("HH:mm", Locale.getDefault())

    var dimmed = false
        private set

    private val hudContainer: LinearLayout
    private val dimLayer: FrameLayout

    private val statusLabel: TextView
    private val navCard: LinearLayout
    private val arrowBadge: TextView
    private val distanceText: TextView
    private val roadText: TextView
    private val laneRow: LinearLayout
    private val tripSummaryText: TextView

    private val idleCard: LinearLayout
    private val clockText: TextView
    private val dateText: TextView

    private val musicTitleText: TextView
    private val musicArtistText: TextView
    private val playPauseBtn: TextView

    init {
        setBackgroundColor(Color.BLACK)

        val rootPadH = dp(18)
        val rootPadTop = dp(16)
        val rootPadBottom = dp(86) // Clears Z Flip7 bottom dual camera rings in both orientations

        hudContainer = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(rootPadH, rootPadTop, rootPadH, rootPadBottom)
        }
        addView(hudContainer, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))

        setOnApplyWindowInsetsListener { _, insets ->
            val padTop = rootPadTop + insetTop(insets)
            val padBottom = maxOf(rootPadBottom, dp(18) + insetBottom(insets))
            val padLeft = maxOf(rootPadH, dp(14) + insetLeft(insets))
            val padRight = maxOf(rootPadH, dp(14) + insetRight(insets))
            hudContainer.setPadding(padLeft, padTop, padRight, padBottom)
            insets
        }

        // ---- Top status bar (borderless floating pills) ----
        val topBar = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val statusDot = View(context).apply {
            background = roundBg("#34D399", 99)
        }
        topBar.addView(statusDot, LinearLayout.LayoutParams(dp(8), dp(8)).apply {
            marginEnd = dp(7)
        })
        statusLabel = TextView(context).apply {
            text = "CarPlay 已连接"
            setTextColor(Color.parseColor("#E2E8F0"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            typeface = Typeface.DEFAULT_BOLD
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }
        topBar.addView(statusLabel, LinearLayout.LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f))

        topBar.addView(makePillButton("暗屏", "#141416", "#CBD5E1") { setDimmed(!dimmed) },
            LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, dp(28)).apply { marginEnd = dp(6) })
        topBar.addView(makePillButton("隐藏", "#141416", "#94A3B8") { onHide() },
            LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, dp(28)))

        hudContainer.addView(topBar, LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
            bottomMargin = dp(8)
        })

        // ---- Center flexible slot (borderless pure-black float) ----
        val centerFrame = FrameLayout(context)
        hudContainer.addView(centerFrame, LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f).apply {
            bottomMargin = dp(8)
        })

        // Active Navigation
        navCard = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(4), dp(8), dp(4), dp(8))
            visibility = GONE
        }
        val navTopRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        arrowBadge = TextView(context).apply {
            text = "↑"
            gravity = Gravity.CENTER
            setTextColor(Color.parseColor("#38BDF8"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 38f)
            typeface = Typeface.DEFAULT_BOLD
            background = roundBg("#0B1D2E", 16)
        }
        navTopRow.addView(arrowBadge, LinearLayout.LayoutParams(dp(64), dp(64)).apply {
            marginEnd = dp(14)
        })
        val navTextCol = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
        }
        distanceText = TextView(context).apply {
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 30f)
            typeface = Typeface.DEFAULT_BOLD
            maxLines = 1
            includeFontPadding = false
        }
        roadText = TextView(context).apply {
            setTextColor(Color.parseColor("#CBD5E1"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            maxLines = 2
            ellipsize = TextUtils.TruncateAt.END
        }
        navTextCol.addView(distanceText, LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        navTextCol.addView(roadText, LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
            topMargin = dp(4)
        })
        navTopRow.addView(navTextCol, LinearLayout.LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f))
        navCard.addView(navTopRow, LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))

        laneRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            visibility = GONE
        }
        navCard.addView(laneRow, LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
            topMargin = dp(12)
        })

        tripSummaryText = TextView(context).apply {
            gravity = Gravity.CENTER
            setTextColor(Color.parseColor("#7DD3FC"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            typeface = Typeface.DEFAULT_BOLD
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            visibility = GONE
        }
        navCard.addView(tripSummaryText, LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
            topMargin = dp(10)
        })
        centerFrame.addView(navCard, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))

        // Idle Clock
        idleCard = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(8), dp(8), dp(8), dp(8))
        }
        clockText = TextView(context).apply {
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 58f)
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            includeFontPadding = false
            maxLines = 1
        }
        dateText = TextView(context).apply {
            setTextColor(Color.parseColor("#94A3B8"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            maxLines = 1
        }
        val idleSubtitle = TextView(context).apply {
            text = "车机导航已就绪 · 合盖持续触控"
            setTextColor(Color.parseColor("#34D399"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }
        idleCard.addView(clockText, LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT))
        idleCard.addView(dateText, LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
            topMargin = dp(6)
        })
        idleCard.addView(idleSubtitle, LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
            topMargin = dp(12)
        })
        centerFrame.addView(idleCard, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))

        // ---- Bottom music row (borderless, circular buttons) ----
        val musicBar = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(2), dp(6), dp(2), dp(2))
        }
        val musicTextCol = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
        }
        musicTitleText = TextView(context).apply {
            text = "未在播放音乐"
            setTextColor(Color.parseColor("#F1F5F9"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            typeface = Typeface.DEFAULT_BOLD
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }
        musicArtistText = TextView(context).apply {
            text = "蓝牙音频通道"
            setTextColor(Color.parseColor("#64748B"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }
        musicTextCol.addView(musicTitleText, LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        musicTextCol.addView(musicArtistText, LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        musicBar.addView(musicTextCol, LinearLayout.LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f).apply {
            marginEnd = dp(8)
        })
        musicBar.addView(makeRoundButton("⏮") { runCatching { MusicBridge.previous() } },
            LinearLayout.LayoutParams(dp(34), dp(34)))
        playPauseBtn = makeRoundButton("▶") { runCatching { MusicBridge.playPause() } }
        musicBar.addView(playPauseBtn, LinearLayout.LayoutParams(dp(34), dp(34)).apply {
            marginStart = dp(4)
            marginEnd = dp(4)
        })
        musicBar.addView(makeRoundButton("⏭") { runCatching { MusicBridge.next() } },
            LinearLayout.LayoutParams(dp(34), dp(34)))
        hudContainer.addView(musicBar, LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))

        // ---- Optional pure-black ultra-dim layer (when user taps "暗屏") ----
        dimLayer = FrameLayout(context).apply {
            setBackgroundColor(Color.BLACK)
            visibility = GONE
        }
        val dimHintText = TextView(context).apply {
            text = "点击恢复外屏仪表 · 双击隐藏"
            setTextColor(Color.parseColor("#2A2A2A"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            gravity = Gravity.CENTER
        }
        dimLayer.addView(dimHintText, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT, Gravity.CENTER))
        addView(dimLayer, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))

        val dimDetector = GestureDetector(context, object : GestureDetector.SimpleOnGestureListener() {
            override fun onSingleTapConfirmed(e: MotionEvent): Boolean {
                setDimmed(false)
                return true
            }
            override fun onDoubleTap(e: MotionEvent): Boolean {
                onHide()
                return true
            }
        })
        dimLayer.setOnTouchListener { _, ev ->
            dimDetector.onTouchEvent(ev)
            true
        }

        val hudDetector = GestureDetector(context, object : GestureDetector.SimpleOnGestureListener() {
            override fun onDoubleTap(e: MotionEvent): Boolean {
                setDimmed(true)
                return true
            }
        })
        setOnTouchListener { _, ev ->
            hudDetector.onTouchEvent(ev)
            false
        }

        refresh()
    }

    fun setDimmed(value: Boolean) {
        if (dimmed == value) return
        dimmed = value
        dimLayer.visibility = if (value) VISIBLE else GONE
        hudContainer.visibility = if (value) INVISIBLE else VISIBLE
        setBackgroundColor(Color.BLACK)
        onToggleDim(value)
    }

    fun refresh() {
        val now = System.currentTimeMillis()
        val cue = currentNavigationCue()
        val music = runCatching { MusicBridge.state.value }.getOrDefault(NowPlaying())

        if (cue != null && cue.state == 1) {
            navCard.visibility = VISIBLE
            idleCard.visibility = GONE
            statusLabel.text = "${cue.sourceName} · 导航中"
            val localized = cue.withDisplayInstruction(strings)
            arrowBadge.text = maneuverArrow(cue.maneuver)
            distanceText.text = cue.distanceMeters?.let(::formatDistance).orEmpty().ifBlank { "行驶中" }
            roadText.text = localized.instruction.ifBlank { localized.nextRoad }.ifBlank { "沿当前道路行驶" }

            updateLanes(cue)
            val trip = formatTripSummary(cue, now)
            if (trip.isNotBlank()) {
                tripSummaryText.text = trip
                tripSummaryText.visibility = VISIBLE
            } else {
                tripSummaryText.visibility = GONE
            }
        } else {
            navCard.visibility = GONE
            idleCard.visibility = VISIBLE
            statusLabel.text = "CarPlay 已连接"
            val d = Date(now)
            clockText.text = clockFmt.format(d)
            dateText.text = dateFmt.format(d)
        }

        if (music.available && music.title.isNotBlank()) {
            musicTitleText.text = music.title
            musicArtistText.text = music.artist.ifBlank { music.appLabel.ifBlank { "正在播放" } }
            playPauseBtn.text = if (music.playing) "❚❚" else "▶"
        } else {
            musicTitleText.text = "未在播放音乐"
            musicArtistText.text = "Honda HFT 音频通道"
            playPauseBtn.text = "▶"
        }
    }

    private fun currentNavigationCue(): NavigationCue? = runCatching {
        AmapAutoNavigation.snapshot()
            ?: (if (CarDeckRepo.mapNavigationAllowed) AmapLinkNavigation.snapshot() ?: AmapNavigation.snapshot() else null)
            ?: BaiduNavigation.snapshot()
            ?: GoogleNavigation.snapshot()
    }.getOrNull()

    private fun updateLanes(cue: NavigationCue) {
        if (cue.lanes.isEmpty()) {
            laneRow.visibility = GONE
            laneRow.removeAllViews()
            return
        }
        laneRow.visibility = VISIBLE
        laneRow.removeAllViews()
        cue.lanes.take(8).forEach { lane ->
            val symbol = laneSymbol(lane.foregroundDirection ?: lane.direction)
            val tv = TextView(context).apply {
                text = symbol
                gravity = Gravity.CENTER
                setTextColor(if (lane.recommended) Color.parseColor("#34D399") else Color.parseColor("#334155"))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, if (cue.lanes.size > 6) 14f else 18f)
                typeface = Typeface.DEFAULT_BOLD
                maxLines = 1
            }
            laneRow.addView(tv, LinearLayout.LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f))
        }
    }

    private fun formatTripSummary(cue: NavigationCue, nowMs: Long): String {
        val parts = mutableListOf<String>()
        cue.remainingDistanceMeters?.takeIf { it >= 0 }?.let { parts += "剩 ${formatDistance(it)}" }
        cue.remainingTimeSeconds?.takeIf { it > 0 }?.let { secs ->
            val mins = (secs / 60).coerceAtLeast(1)
            parts += if (mins >= 60) "${mins / 60}小时${mins % 60}分" else "${mins}分钟"
        }
        val etaSec = cue.estimatedArrivalEpochSeconds?.takeIf { it > 0 }
            ?: cue.remainingTimeSeconds?.takeIf { it > 0 }?.let { (nowMs / 1000L) + it }
        etaSec?.let { parts += "${etaFmt.format(Date(it * 1000L))} 到达" }
        return parts.joinToString("  ·  ")
    }

    private fun formatDistance(meters: Long): String =
        if (meters < 1000) "$meters 米"
        else String.format(Locale.getDefault(), "%.1f 公里", meters / 1000.0)

    private fun maneuverArrow(maneuver: Int?): String = when (maneuver) {
        1 -> "↰"; 2 -> "↱"; 3 -> "↑"; 4 -> "↶"; 6 -> "⟳"; 7 -> "⤴"
        11 -> "▲"; 12 -> "⚑"; 13, 49 -> "↖"; 14, 50 -> "↗"; 19 -> "↺"
        47 -> "↙"; 48 -> "↘"
        else -> "↑"
    }

    private fun laneSymbol(action: Int): String = when (action) {
        0 -> "↑"; 1 -> "↰"; 2 -> "↰↑"; 3 -> "↱"; 4 -> "↑↱"; 5 -> "↶"
        6 -> "↰↱"; 7 -> "↰↑↱"; 8 -> "↷"; 9 -> "↑↶"; 10 -> "↑↷"; 11 -> "↰↶"; 12 -> "↱↷"
        else -> "·"
    }

    private fun makePillButton(label: String, bgHex: String, fgHex: String, onClick: () -> Unit): TextView =
        TextView(context).apply {
            text = label
            gravity = Gravity.CENTER
            setTextColor(Color.parseColor(fgHex))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            typeface = Typeface.DEFAULT_BOLD
            background = roundBg(bgHex, 99)
            setPadding(dp(10), 0, dp(10), 0)
            setOnClickListener { onClick() }
        }

    private fun makeRoundButton(symbol: String, onClick: () -> Unit): TextView =
        TextView(context).apply {
            text = symbol
            gravity = Gravity.CENTER
            setTextColor(Color.parseColor("#E2E8F0"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            background = roundBg("#141416", 99)
            setOnClickListener { onClick() }
        }

    private fun roundBg(hex: String, radiusDp: Int) = GradientDrawable().apply {
        setColor(Color.parseColor(hex))
        cornerRadius = dp(radiusDp).toFloat()
    }

    private fun dp(value: Int): Int = (value * density + 0.5f).toInt()

    private fun insetTop(insets: WindowInsets): Int =
        if (Build.VERSION.SDK_INT >= 30) insets.getInsets(WindowInsets.Type.statusBars() or WindowInsets.Type.displayCutout()).top
        else @Suppress("DEPRECATION") insets.systemWindowInsetTop

    private fun insetBottom(insets: WindowInsets): Int =
        if (Build.VERSION.SDK_INT >= 30) insets.getInsets(WindowInsets.Type.navigationBars() or WindowInsets.Type.displayCutout()).bottom
        else @Suppress("DEPRECATION") insets.systemWindowInsetBottom

    private fun insetLeft(insets: WindowInsets): Int =
        if (Build.VERSION.SDK_INT >= 30) insets.getInsets(WindowInsets.Type.displayCutout()).left else 0

    private fun insetRight(insets: WindowInsets): Int =
        if (Build.VERSION.SDK_INT >= 30) insets.getInsets(WindowInsets.Type.displayCutout()).right else 0
}
