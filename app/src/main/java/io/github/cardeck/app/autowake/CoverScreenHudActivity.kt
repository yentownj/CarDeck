package io.github.cardeck.app.autowake

import android.app.Activity
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.WindowManager
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import io.github.cardeck.app.session.CarDeckRepo
import java.lang.ref.WeakReference

/**
 * Dedicated lockscreen-capable Activity launched onto Galaxy Z Flip7's cover display (displayId=1).
 * Android 12+ / One UI 9.0 forces TYPE_APPLICATION_OVERLAY below Keyguard, so an Activity with
 * showWhenLocked + turnScreenOn is required for the pure-black navigation HUD to appear while folded.
 */
class CoverScreenHudActivity : Activity() {
    private val mainHandler = Handler(Looper.getMainLooper())
    private var hudView: CoverScreenHudView? = null
    private val refreshTick = object : Runnable {
        override fun run() {
            hudView?.refresh()
            mainHandler.postDelayed(this, 500L)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= 27) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON,
            )
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        window.attributes = window.attributes.apply {
            screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
            if (Build.VERSION.SDK_INT >= 28) {
                layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }

        val view = CoverScreenHudView(
            context = this,
            onToggleDim = { dimmed ->
                window.attributes = window.attributes.apply {
                    screenBrightness = if (dimmed) 0.004f
                        else WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
                }
                CarDeckRepo.log("COVER-AWAKE: hud activity dim=$dimmed")
            },
            onHide = {
                onUserDismissed?.invoke()
                finish()
            },
        )
        hudView = view
        setContentView(view)

        WindowInsetsControllerCompat(window, view).apply {
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            hide(WindowInsetsCompat.Type.systemBars())
        }

        currentRef = WeakReference(this)
        val displayId = if (Build.VERSION.SDK_INT >= 30) display?.displayId else windowManager.defaultDisplay?.displayId
        CarDeckRepo.log("COVER-AWAKE: hud activity created on display=$displayId")
    }

    override fun onNewIntent(intent: android.content.Intent?) {
        super.onNewIntent(intent)
        hudView?.refresh()
    }

    override fun onResume() {
        super.onResume()
        currentRef = WeakReference(this)
        mainHandler.removeCallbacks(refreshTick)
        mainHandler.post(refreshTick)
    }

    override fun onPause() {
        mainHandler.removeCallbacks(refreshTick)
        super.onPause()
    }

    override fun onDestroy() {
        mainHandler.removeCallbacks(refreshTick)
        if (currentRef?.get() === this) {
            currentRef = null
        }
        hudView = null
        CarDeckRepo.log("COVER-AWAKE: hud activity destroyed")
        super.onDestroy()
    }

    companion object {
        @Volatile private var currentRef: WeakReference<CoverScreenHudActivity>? = null
        @Volatile var onUserDismissed: (() -> Unit)? = null

        val isActive: Boolean
            get() {
                val a = currentRef?.get() ?: return false
                return !a.isFinishing && !a.isDestroyed
            }

        fun refreshCurrent() {
            currentRef?.get()?.let { act ->
                act.runOnUiThread { act.hudView?.refresh() }
            }
        }

        fun finishCurrent() {
            currentRef?.get()?.let { act ->
                act.runOnUiThread {
                    if (!act.isFinishing && !act.isDestroyed) {
                        act.finish()
                    }
                }
            }
            currentRef = null
        }
    }
}
