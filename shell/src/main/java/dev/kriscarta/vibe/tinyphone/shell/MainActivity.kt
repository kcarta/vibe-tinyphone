package dev.kriscarta.vibe.tinyphone.shell

import android.app.Activity
import android.app.ActivityManager
import android.app.AlertDialog
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.media.AudioManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.TextView
import android.window.OnBackInvokedDispatcher

/**
 * The single kiosk activity. It owns the lockdown perimeter (immersive mode,
 * lock-task pinning, swallowed Back, two-corner parent exit) and swaps between the
 * launcher grid and one active mini-app inside a [FrameLayout]. Mini-apps never see
 * any of the kiosk plumbing — they are just a View plus a teardown hook.
 *
 * It is also the home of the shell's Android-version branches: the phones this targets
 * run anything from Android 8 up, and the window and Back APIs changed underneath them
 * (API 30 and 33). Each branch keeps the newer API on top and the legacy spelling below.
 */
class MainActivity : Activity() {

    private lateinit var content: FrameLayout
    private lateinit var homeButton: TextView
    private lateinit var launcher: LauncherView
    private var current: MiniApp.Instance? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        // The volume buttons set mini-app sound (media/game audio), not the ringer.
        volumeControlStream = AudioManager.STREAM_MUSIC

        content = FrameLayout(this)
        launcher = LauncherView(this, Registry.APPS) { app -> enterApp(app) }
        homeButton = buildHomeButton()

        val root = FrameLayout(this)
        root.addView(content, matchParent())
        root.addView(homeButton, homeButtonLayout())
        setContentView(root)

        showLauncher()
        applyImmersive()
        swallowBack()
    }

    override fun onResume() {
        super.onResume()
        applyImmersive()
        pinIfNeeded()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) applyImmersive()
    }

    override fun onDestroy() {
        super.onDestroy()
        exitHandler.removeCallbacks(exitRunnable)
        quitDialog?.dismiss()
        quitDialog = null
        current?.let { runCatching { it.stop() } }
        current = null
    }

    // ---- Launcher / mini-app switching ----

    private fun enterApp(app: MiniApp) {
        if (current != null) return
        val inst = runCatching { app.start(this) }.getOrNull() ?: return
        current = inst
        content.removeAllViews()
        content.addView(inst.view, matchParent())
        (inst as? BackNavigator)?.observeBackState { updateCorner() }
        homeButton.visibility = View.VISIBLE
        updateCorner()
        applyImmersive()
    }

    private fun leaveApp() {
        val inst = current ?: return
        current = null
        content.removeAllViews() // detaches the mini-app view before its teardown runs
        runCatching { inst.stop() }
        showLauncher()
    }

    private fun showLauncher() {
        content.removeAllViews()
        content.addView(launcher, matchParent())
        homeButton.visibility = View.GONE
    }

    // ---- Corner button (child-facing) ----
    //
    // One floating button, top-left, visible only inside a mini-app. It is 🏠 (leaves the
    // app to the launcher) at a mini-app's root, and ◀ (pops one in-app level) whenever the
    // active mini-app reports it can go back. Repeated taps always walk back out to the
    // launcher — that's a feature, not a leak.

    private fun buildHomeButton(): TextView = TextView(this).apply {
        text = "🏠"
        textSize = 24f
        gravity = Gravity.CENTER
        // The ◀ back glyph is plain text (unlike the color 🏠 emoji): without an explicit
        // white it draws in the theme's dark default and vanishes over dark content. And the
        // font's asymmetric top padding pushes the glyph off-center in the circle.
        setTextColor(Color.WHITE)
        includeFontPadding = false
        background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(0x66000000)
        }
        isClickable = true
        visibility = View.GONE
        setOnClickListener { onCorner() }
    }

    private fun onCorner() {
        val nav = current as? BackNavigator
        if (nav?.canGoBack == true) nav.goBack() else leaveApp()
    }

    /** Reflect the active mini-app's back state in the corner button's glyph. */
    private fun updateCorner() {
        val back = (current as? BackNavigator)?.canGoBack == true
        homeButton.text = if (back) "◀" else "🏠"
        homeButton.contentDescription = if (back) "Back" else "Home"
    }

    private fun homeButtonLayout(): FrameLayout.LayoutParams {
        val size = dp(HOME_BUTTON_DP).toInt()
        val margin = dp(HOME_BUTTON_MARGIN_DP).toInt()
        return FrameLayout.LayoutParams(size, size).apply {
            gravity = Gravity.TOP or Gravity.START
            leftMargin = margin
            topMargin = margin
        }
    }

    private fun dp(v: Float) = v * resources.displayMetrics.density

    private fun matchParent() = FrameLayout.LayoutParams(
        FrameLayout.LayoutParams.MATCH_PARENT,
        FrameLayout.LayoutParams.MATCH_PARENT,
    )

    // ---- Kiosk plumbing ----

    /** Hide both system bars; an edge swipe reveals them briefly, then they hide again. */
    private fun applyImmersive() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            // Deprecated at API 35 only because 35+ is always edge-to-edge; 30–34 need it.
            @Suppress("DEPRECATION")
            window.setDecorFitsSystemWindows(false)
            window.insetsController?.let { c ->
                c.hide(WindowInsets.Type.systemBars())
                c.systemBarsBehavior = WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            }
        } else {
            applyLegacyImmersive()
        }
    }

    /** Android 8–10 spelling of [applyImmersive]: "sticky" is the old name for transient. */
    @Suppress("DEPRECATION")
    private fun applyLegacyImmersive() {
        window.decorView.systemUiVisibility = (
            View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                or View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                or View.SYSTEM_UI_FLAG_FULLSCREEN
            )
    }

    /**
     * Swallow Back so it can't exit the shell (matters in the screen-pinning fallback;
     * lock task blocks it anyway). Android 13+ delivers Back to this callback (the manifest
     * opts in); older phones call [onBackPressed] instead, which does nothing.
     */
    private fun swallowBack() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            onBackInvokedDispatcher.registerOnBackInvokedCallback(
                OnBackInvokedDispatcher.PRIORITY_DEFAULT
            ) { }
        }
    }

    @Deprecated("Android 12 and older only; see swallowBack()")
    override fun onBackPressed() {
        // Intentionally empty: no super call, so Back never finishes the activity.
    }

    private fun pinIfNeeded() {
        val am = getSystemService(ActivityManager::class.java) ?: return
        if (am.lockTaskModeState == ActivityManager.LOCK_TASK_MODE_NONE) {
            try {
                startLockTask()
            } catch (_: Exception) {
                // Pinning unavailable (disabled in Settings, or already in lock task) — silently ignore.
            }
        }
    }

    // ---- Parent exit gesture: hold two opposite corners for 3 seconds ----
    //
    // Holding a diagonal pair of corners (top-left + bottom-right, or top-right +
    // bottom-left) for 3 seconds shows a confirmation; OK quits the shell entirely. There
    // is no unlock-and-keep-using flow — to change a system setting, quit, adjust, and
    // reopen. The detector observes touches without consuming them, so it coexists with
    // the launcher, any mini-app View, and the home button.

    private val exitHandler = Handler(Looper.getMainLooper())
    private var exitScheduled = false
    private var quitDialog: AlertDialog? = null
    private val exitRunnable = Runnable {
        exitScheduled = false
        showQuitDialog()
    }

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        val held = diagonalCornersHeld(ev)
        if (held && !exitScheduled && quitDialog == null) {
            exitScheduled = true
            exitHandler.postDelayed(exitRunnable, EXIT_HOLD_MS)
        } else if (!held && exitScheduled) {
            exitScheduled = false
            exitHandler.removeCallbacks(exitRunnable)
        }
        return super.dispatchTouchEvent(ev)
    }

    // Reusable pointer buffers for the exit detector (grown on demand, never per-event).
    private var exitXs = FloatArray(10)
    private var exitYs = FloatArray(10)

    /** True while a diagonally-opposite pair of corners is held (geometry in [ExitGesture]). */
    private fun diagonalCornersHeld(ev: MotionEvent): Boolean {
        val w = window.decorView.width
        val h = window.decorView.height
        if (w == 0 || h == 0) return false
        // A pointer going up (or the whole gesture cancelling) no longer counts.
        val liftedIndex = when (ev.actionMasked) {
            MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP -> ev.actionIndex
            MotionEvent.ACTION_CANCEL -> return false
            else -> -1
        }
        if (ev.pointerCount > exitXs.size) {
            exitXs = FloatArray(ev.pointerCount)
            exitYs = FloatArray(ev.pointerCount)
        }
        var n = 0
        for (i in 0 until ev.pointerCount) {
            if (i == liftedIndex) continue
            exitXs[n] = ev.getX(i)
            exitYs[n] = ev.getY(i)
            n++
        }
        return ExitGesture.diagonalCornersHeld(
            w.toFloat(), h.toFloat(), dp(EXIT_CORNER_DP), exitXs, exitYs, n,
        )
    }

    private fun showQuitDialog() {
        if (quitDialog != null) return
        quitDialog = AlertDialog.Builder(this)
            .setTitle("Close Tinyphone?")
            .setMessage("This quits the app. Reopen it from the home screen.")
            .setPositiveButton("OK") { _, _ -> quit() }
            .setNegativeButton("Cancel", null)
            .setOnDismissListener {
                quitDialog = null
                applyImmersive()
            }
            .show()
    }

    private fun quit() {
        // Release the pin first — while pinned the task can't finish — then close.
        try {
            stopLockTask()
        } catch (_: Exception) {
        }
        finishAndRemoveTask()
    }

    private companion object {
        // Parent exit: how long the diagonal pair must be held, and each corner box's side.
        // The box is smaller than Tinypad's 120dp — a phone is ~400dp wide, and a hand
        // gripping a phone covers far more of it than one resting on a tablet.
        const val EXIT_HOLD_MS = 3000L
        const val EXIT_CORNER_DP = 96f

        // Corner button: diameter and inset from the top-left screen corner.
        const val HOME_BUTTON_DP = 56f
        const val HOME_BUTTON_MARGIN_DP = 16f
    }
}
