package io.github.cardeck.app.autowake

import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import android.view.Display
import android.view.WindowManager
import androidx.core.content.ContextCompat
import io.github.cardeck.app.session.CarDeckRepo
import io.github.cardeck.app.settings.SettingsStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Galaxy Z Flip7 (One UI 9.0 / Android 17) keeps virtual displays inside displayGroupId=0.
 * When folded shut, displayGroupId=0 enters Dozing and InputDispatcher marks all virtual
 * displays non-interactive. Keeping the outer cover screen (displayId=1) Awake with a
 * live navigation instrument HUD (optional one-tap dim mode) keeps displayGroupId=0
 * interactive so CarPlay map/touch run at full speed while folded.
 */
internal object CoverScreenKeepAwake {
    private const val BUILTIN_DISPLAY_CATEGORY = "android.hardware.display.category.ALL_INCLUDING_DISABLED"

    private fun findCoverDisplay(dm: DisplayManager): Display? {
        val all = runCatching { dm.getDisplays(BUILTIN_DISPLAY_CATEGORY) }.getOrElse { dm.displays }
        return all.firstOrNull { it.displayId == 1 && it.isValid }
            ?: dm.getDisplay(1)?.takeIf { it.isValid }
    }

    @SuppressLint("WakelockTimeout")
    suspend fun hold(service: Context) = withContext(Dispatchers.Main.immediate) {
        val dm = service.getSystemService(DisplayManager::class.java) ?: return@withContext
        val pm = service.getSystemService(PowerManager::class.java) ?: return@withContext
        val cover = findCoverDisplay(dm) ?: return@withContext
        if (!Settings.canDrawOverlays(service)) {
            CarDeckRepo.log("COVER-AWAKE: skipped (no overlay permission)")
            return@withContext
        }

        var hudView: CoverScreenHudView? = null
        var overlayLp: WindowManager.LayoutParams? = null
        var overlayWm: WindowManager? = null
        var coverWake: PowerManager.WakeLock? = null
        var dismissedManually = false
        var lastWakeAt = 0L

        fun removeOverlay(reason: String) {
            val view = hudView ?: return
            hudView = null
            overlayLp = null
            runCatching { overlayWm?.removeViewImmediate(view) }
            overlayWm = null
            runCatching { if (coverWake?.isHeld == true) coverWake?.release() }
            coverWake = null
            CarDeckRepo.log("COVER-AWAKE: overlay removed ($reason)")
        }

        @Suppress("DEPRECATION")
        fun ensureOverlayAndWake(reason: String) {
            if (!SettingsStore.coverHudEnabled) {
                removeOverlay("disabled_in_settings")
                return
            }
            if (dismissedManually) return
            val inner = dm.getDisplay(0)
            val folded = inner != null && inner.state == Display.STATE_OFF
            if (!folded) {
                removeOverlay("inner_display_on")
                return
            }
            if (hudView == null) {
                val target = findCoverDisplay(dm) ?: return
                val displayCtx = service.createDisplayContext(target)
                val wm = displayCtx.getSystemService(WindowManager::class.java) ?: return
                val lp = WindowManager.LayoutParams(
                    WindowManager.LayoutParams.MATCH_PARENT,
                    WindowManager.LayoutParams.MATCH_PARENT,
                    if (Build.VERSION.SDK_INT >= 26) WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                    else WindowManager.LayoutParams.TYPE_SYSTEM_ALERT,
                    WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON or
                        WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                        WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON or
                        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                        WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                        WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                    PixelFormat.OPAQUE,
                ).apply {
                    screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
                    if (Build.VERSION.SDK_INT >= 28) {
                        layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                    }
                }
                val view = CoverScreenHudView(
                    context = displayCtx,
                    onToggleDim = { dimmed ->
                        val activeView = hudView ?: return@CoverScreenHudView
                        val activeLp = overlayLp ?: return@CoverScreenHudView
                        activeLp.screenBrightness = if (dimmed) 0.004f
                            else WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
                        runCatching { overlayWm?.updateViewLayout(activeView, activeLp) }
                        CarDeckRepo.log("COVER-AWAKE: hud dim=$dimmed")
                    },
                    onHide = {
                        dismissedManually = true
                        removeOverlay("user_hide")
                    },
                )
                val added = runCatching {
                    wm.addView(view, lp)
                    hudView = view
                    overlayLp = lp
                    overlayWm = wm
                }.onFailure {
                    CarDeckRepo.log("COVER-AWAKE: overlay add failed: ${it.message}")
                }.isSuccess
                if (added) CarDeckRepo.log("COVER-AWAKE: nav HUD attached to display=${target.displayId} ($reason)")
            }
            val now = android.os.SystemClock.elapsedRealtime()
            if ((!pm.isInteractive || coverWake?.isHeld != true) && now - lastWakeAt >= 1500L) {
                lastWakeAt = now
                runCatching {
                    if (coverWake == null) {
                        coverWake = pm.newWakeLock(
                            PowerManager.SCREEN_DIM_WAKE_LOCK or PowerManager.ACQUIRE_CAUSES_WAKEUP or PowerManager.ON_AFTER_RELEASE,
                            "cardeck:cover-awake",
                        ).apply { setReferenceCounted(false) }
                    }
                    // Renew generously while folded so the screen never blinks off every 60s.
                    coverWake?.acquire(10 * 60_000L)
                    CarDeckRepo.log("COVER-AWAKE: woke cover screen for folded HUD ($reason)")
                }.onFailure {
                    CarDeckRepo.log("COVER-AWAKE: wake failed: ${it.message}")
                }
            }
        }

        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                when (intent?.action) {
                    Intent.ACTION_SCREEN_OFF -> {
                        dismissedManually = false
                        // Give One UI ~250ms to finish lid-fold transition to cover display.
                        android.os.Handler(service.mainLooper).postDelayed({ ensureOverlayAndWake("screen_off") }, 250L)
                    }
                    Intent.ACTION_USER_PRESENT -> {
                        dismissedManually = false
                        removeOverlay("user_present")
                    }
                }
            }
        }
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_USER_PRESENT)
        }
        ContextCompat.registerReceiver(service, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        val poll = launch {
            while (isActive) {
                val inner = dm.getDisplay(0)
                if (!SettingsStore.coverHudEnabled) {
                    removeOverlay("disabled_in_settings")
                } else if (inner != null && inner.state != Display.STATE_OFF) {
                    dismissedManually = false
                    removeOverlay("unfolded")
                } else if (!dismissedManually) {
                    if (!pm.isInteractive || hudView == null) {
                        ensureOverlayAndWake("poll_not_interactive")
                    } else if (coverWake?.isHeld != true) {
                        ensureOverlayAndWake("renew_wakelock")
                    }
                    hudView?.refresh()
                }
                delay(500L)
            }
        }
        CarDeckRepo.log("COVER-AWAKE: armed nav HUD for cover display=${cover.displayId}")
        try {
            if (!pm.isInteractive) ensureOverlayAndWake("initial")
            awaitCancellation()
        } finally {
            poll.cancel()
            runCatching { service.unregisterReceiver(receiver) }
            removeOverlay("session_end")
        }
    }
}
