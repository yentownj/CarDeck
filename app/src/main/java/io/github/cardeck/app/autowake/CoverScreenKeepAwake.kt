package io.github.cardeck.app.autowake

import android.annotation.SuppressLint
import android.app.ActivityOptions
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.os.Build
import android.os.PowerManager
import android.os.SystemClock
import android.provider.Settings
import android.view.Display
import android.view.WindowManager
import androidx.core.content.ContextCompat
import io.github.cardeck.app.session.CarDeckRepo
import io.github.cardeck.app.settings.SettingsStore
import io.github.cardeck.app.shizuku.ShizukuTools
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Galaxy Z Flip7 (One UI 9.0 / Android 17) keeps virtual displays inside displayGroupId=0.
 * When folded shut, launching a dedicated showWhenLocked Activity onto the cover display
 * (displayId=1) displays our pure-black navigation HUD above the One UI cover lockscreen
 * (TYPE_APPLICATION_OVERLAY is forced below Keyguard on Android 12+).
 * Falls back to the legacy overlay only if Activity launch fails.
 */
internal object CoverScreenKeepAwake {
    private const val BUILTIN_DISPLAY_CATEGORY = "android.hardware.display.category.ALL_INCLUDING_DISABLED"
    private const val WAKE_COOLDOWN_MS = 15_000L
    private const val LAUNCH_COOLDOWN_MS = 3_000L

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

        var hudView: CoverScreenHudView? = null
        var overlayLp: WindowManager.LayoutParams? = null
        var overlayWm: WindowManager? = null
        var coverWake: PowerManager.WakeLock? = null
        var dismissedManually = false
        var lastWakeAt = 0L
        var lastLaunchAt = 0L
        var triedShizukuLaunch = false

        fun releaseWake() {
            runCatching { if (coverWake?.isHeld == true) coverWake?.release() }
            coverWake = null
        }

        fun removeFallbackOverlay(reason: String) {
            val view = hudView ?: return
            hudView = null
            overlayLp = null
            runCatching { overlayWm?.removeViewImmediate(view) }
            overlayWm = null
            CarDeckRepo.log("COVER-AWAKE: fallback overlay removed ($reason)")
        }

        fun dismissAll(reason: String) {
            if (CoverScreenHudActivity.isActive) {
                CoverScreenHudActivity.finishCurrent()
                CarDeckRepo.log("COVER-AWAKE: hud activity closed ($reason)")
            }
            removeFallbackOverlay(reason)
            releaseWake()
            triedShizukuLaunch = false
        }

        CoverScreenHudActivity.onUserDismissed = {
            dismissedManually = true
            removeFallbackOverlay("user_hide")
            releaseWake()
        }

        @Suppress("DEPRECATION")
        fun pulseWakeIfAsleep(target: Display, reason: String, force: Boolean = false) {
            val now = SystemClock.elapsedRealtime()
            val asleep = !pm.isInteractive || target.state != Display.STATE_ON
            if (!force && !asleep) return
            if (now - lastWakeAt < WAKE_COOLDOWN_MS) return
            lastWakeAt = now
            runCatching {
                if (coverWake == null) {
                    coverWake = pm.newWakeLock(
                        PowerManager.SCREEN_BRIGHT_WAKE_LOCK or
                            PowerManager.ACQUIRE_CAUSES_WAKEUP or
                            PowerManager.ON_AFTER_RELEASE,
                        "cardeck:cover-awake",
                    ).apply { setReferenceCounted(false) }
                }
                coverWake?.acquire(8_000L)
                CarDeckRepo.log("COVER-AWAKE: pulsed cover wake ($reason, state=${target.state}, interactive=${pm.isInteractive})")
            }.onFailure {
                CarDeckRepo.log("COVER-AWAKE: wake failed: ${it.message}")
            }
        }

        fun attachFallbackOverlay(target: Display, reason: String) {
            if (hudView != null) return
            if (!Settings.canDrawOverlays(service)) return
            val displayCtx = service.createDisplayContext(target)
            val wm = displayCtx.getSystemService(WindowManager::class.java) ?: return
            @Suppress("DEPRECATION")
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
                    CarDeckRepo.log("COVER-AWAKE: fallback hud dim=$dimmed")
                },
                onHide = {
                    dismissedManually = true
                    dismissAll("user_hide")
                },
            )
            runCatching {
                wm.addView(view, lp)
                hudView = view
                overlayLp = lp
                overlayWm = wm
                CarDeckRepo.log("COVER-AWAKE: fallback overlay attached to display=${target.displayId} ($reason)")
            }.onFailure {
                CarDeckRepo.log("COVER-AWAKE: fallback overlay failed: ${it.message}")
            }
        }

        fun ensureCoverHud(reason: String, forceWake: Boolean = false) {
            if (!SettingsStore.coverHudEnabled) {
                dismissAll("disabled_in_settings")
                return
            }
            if (dismissedManually) return
            val inner = dm.getDisplay(0)
            val folded = inner != null && inner.state == Display.STATE_OFF
            if (!folded) {
                dismissAll("inner_display_on")
                return
            }
            val target = findCoverDisplay(dm) ?: return
            if (CoverScreenHudActivity.isActive) {
                removeFallbackOverlay("activity_active")
                CoverScreenHudActivity.refreshCurrent()
                if (forceWake) pulseWakeIfAsleep(target, reason, force = true)
                return
            }

            val now = SystemClock.elapsedRealtime()
            if (now - lastLaunchAt >= LAUNCH_COOLDOWN_MS) {
                lastLaunchAt = now
                val directOk = runCatching {
                    val intent = Intent(service, CoverScreenHudActivity::class.java).apply {
                        addFlags(
                            Intent.FLAG_ACTIVITY_NEW_TASK or
                                Intent.FLAG_ACTIVITY_SINGLE_TOP or
                                Intent.FLAG_ACTIVITY_REORDER_TO_FRONT or
                                Intent.FLAG_ACTIVITY_NO_ANIMATION,
                        )
                    }
                    val opts = ActivityOptions.makeBasic().apply {
                        launchDisplayId = target.displayId
                    }
                    service.startActivity(intent, opts.toBundle())
                }.onFailure {
                    CarDeckRepo.log("COVER-AWAKE: direct startActivity failed: ${it.message}")
                }.isSuccess

                if (directOk) {
                    CarDeckRepo.log("COVER-AWAKE: launched hud activity on display=${target.displayId} ($reason)")
                    pulseWakeIfAsleep(target, reason, force = forceWake)
                    // If One UI blocks background startActivity without throwing, retry once via Shizuku.
                    if (!triedShizukuLaunch && ShizukuTools.currentGrant != null) {
                        triedShizukuLaunch = true
                        launch(Dispatchers.IO) {
                            delay(700L)
                            if (!CoverScreenHudActivity.isActive && !dismissedManually && SettingsStore.coverHudEnabled) {
                                val innerNow = dm.getDisplay(0)
                                if (innerNow != null && innerNow.state == Display.STATE_OFF) {
                                    val component = "${service.packageName}/${CoverScreenHudActivity::class.java.name}"
                                    val res = runCatching {
                                        ShizukuTools.exec(
                                            "am start --display ${target.displayId} --activity-single-top -n $component",
                                            3_000,
                                        )
                                    }.getOrNull()
                                    CarDeckRepo.log("COVER-AWAKE: shizuku am start display=${target.displayId} code=${res?.code} out=${res?.out?.take(120)}")
                                    withContext(Dispatchers.Main.immediate) {
                                        delay(500L)
                                        if (!CoverScreenHudActivity.isActive && !dismissedManually && SettingsStore.coverHudEnabled) {
                                            attachFallbackOverlay(target, "activity_not_started")
                                        }
                                    }
                                }
                            }
                        }
                    }
                } else {
                    attachFallbackOverlay(target, "direct_launch_failed")
                    pulseWakeIfAsleep(target, reason, force = forceWake)
                }
            }
            hudView?.refresh()
        }

        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                when (intent?.action) {
                    Intent.ACTION_SCREEN_OFF -> {
                        dismissedManually = false
                        triedShizukuLaunch = false
                        // Give One UI ~300ms to finish lid-fold transition to cover display.
                        android.os.Handler(service.mainLooper).postDelayed(
                            { ensureCoverHud("screen_off", forceWake = true) },
                            300L,
                        )
                    }
                    Intent.ACTION_USER_PRESENT -> {
                        dismissedManually = false
                        dismissAll("user_present")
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
                    dismissAll("disabled_in_settings")
                } else if (inner != null && inner.state != Display.STATE_OFF) {
                    dismissedManually = false
                    dismissAll("unfolded")
                } else if (!dismissedManually) {
                    if (!CoverScreenHudActivity.isActive) {
                        ensureCoverHud("poll_folded")
                    } else {
                        CoverScreenHudActivity.refreshCurrent()
                    }
                }
                delay(1000L)
            }
        }
        CarDeckRepo.log("COVER-AWAKE: armed hud activity for cover display=${cover.displayId}")
        try {
            val inner = dm.getDisplay(0)
            if (inner != null && inner.state == Display.STATE_OFF) ensureCoverHud("initial_folded", forceWake = true)
            awaitCancellation()
        } finally {
            poll.cancel()
            CoverScreenHudActivity.onUserDismissed = null
            runCatching { service.unregisterReceiver(receiver) }
            dismissAll("session_end")
        }
    }
}
