package com.sojibhuiya.jarves.capture

import android.animation.ObjectAnimator
import android.animation.ValueAnimator
import android.content.Context
import android.content.Intent
import android.graphics.PixelFormat
import android.os.Build
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.WindowManager
import android.widget.ImageView
import com.sojibhuiya.jarves.MainActivity
import com.sojibhuiya.jarves.R
import kotlin.math.abs

/**
 * 0.0.119: floating round golden Jarves logo shown over other apps while
 * Jarves listens to a reel in Sojeeb's own Facebook app. Draggable anywhere
 * on screen; a tap brings Jarves back to front. Needs the one-time
 * "display over other apps" permission — without it, show() is a no-op and
 * capture still works exactly as before.
 */
object FloatingJarvesOverlay {
    private var view: ImageView? = null
    private var animator: ObjectAnimator? = null

    fun canShow(context: Context): Boolean =
        Build.VERSION.SDK_INT < 23 || Settings.canDrawOverlays(context)

    /** One-time permission request; returns true if the settings screen opened. */
    fun requestPermissionOnce(context: Context): Boolean {
        if (canShow(context)) return false
        val prefs = context.getSharedPreferences("jarves_overlay", Context.MODE_PRIVATE)
        if (prefs.getBoolean("asked", false)) return false
        prefs.edit().putBoolean("asked", true).apply()
        val intent = Intent(
            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
            android.net.Uri.parse("package:" + context.packageName)
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return runCatching { context.startActivity(intent) }.isSuccess
    }

    fun show(context: Context) {
        if (view != null || !canShow(context)) return
        val app = context.applicationContext
        val wm = app.getSystemService(WindowManager::class.java) ?: return
        val size = (64 * app.resources.displayMetrics.density).toInt()
        val logo = ImageView(app).apply {
            setImageResource(R.mipmap.ic_launcher)
            scaleType = ImageView.ScaleType.CENTER_CROP
            contentDescription = "Jarves শুনছে — টেনে সরাও, চাপ দিলে Jarves-এ ফিরবে"
            clipToOutline = true
            outlineProvider = object : android.view.ViewOutlineProvider() {
                override fun getOutline(v: android.view.View, outline: android.graphics.Outline) {
                    outline.setOval(0, 0, v.width, v.height)
                }
            }
        }
        val params = WindowManager.LayoutParams(
            size, size,
            if (Build.VERSION.SDK_INT >= 26) WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            else @Suppress("DEPRECATION") WindowManager.LayoutParams.TYPE_PHONE,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = app.resources.displayMetrics.widthPixels - size - 24
            y = app.resources.displayMetrics.heightPixels / 3
        }
        var downX = 0f; var downY = 0f; var startX = 0; var startY = 0
        logo.setOnTouchListener { v, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    downX = event.rawX; downY = event.rawY
                    startX = params.x; startY = params.y; true
                }
                MotionEvent.ACTION_MOVE -> {
                    params.x = startX + (event.rawX - downX).toInt()
                    params.y = startY + (event.rawY - downY).toInt()
                    runCatching { wm.updateViewLayout(v, params) }; true
                }
                MotionEvent.ACTION_UP -> {
                    if (abs(event.rawX - downX) < 24 && abs(event.rawY - downY) < 24) {
                        runCatching {
                            app.startActivity(
                                Intent(app, MainActivity::class.java).addFlags(
                                    Intent.FLAG_ACTIVITY_NEW_TASK or
                                        Intent.FLAG_ACTIVITY_REORDER_TO_FRONT
                                )
                            )
                        }
                    }
                    true
                }
                else -> false
            }
        }
        runCatching { wm.addView(logo, params) }.onSuccess {
            view = logo
            animator = ObjectAnimator.ofFloat(logo, "alpha", 1f, 0.55f).apply {
                duration = 700
                repeatMode = ValueAnimator.REVERSE
                repeatCount = ValueAnimator.INFINITE
                start()
            }
        }
    }

    fun hide(context: Context) {
        val logo = view ?: return
        view = null
        animator?.cancel(); animator = null
        val wm = context.applicationContext.getSystemService(WindowManager::class.java)
        runCatching { wm?.removeView(logo) }
    }
}
