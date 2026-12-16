package com.limelight.ui.miuix

import android.app.Activity
import android.app.Dialog
import android.graphics.Color
import androidx.core.graphics.drawable.toDrawable
import android.view.Gravity
import android.view.View
import android.view.WindowManager.LayoutParams
import androidx.core.view.WindowCompat
import com.limelight.R

// The video is a SurfaceView. The compositor can blur it through a translucent window.
internal class StreamMenuBlurWindow(private val activity: Activity) {
    private var dialog: Dialog? = null
    private var width = 0
    private var radius = 0

    fun show() {
        if (activity.isFinishing || activity.isDestroyed) return
        dialog = Dialog(activity, R.style.StreamMenuBlurWindow).apply {
            setContentView(View(context).apply { importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS })
            window?.apply {
                WindowCompat.setDecorFitsSystemWindows(this, false)
                setBackgroundDrawable(Color.TRANSPARENT.toDrawable())
                setWindowAnimations(0)
                addFlags(LayoutParams.FLAG_NOT_FOCUSABLE or LayoutParams.FLAG_NOT_TOUCHABLE)
                setGravity(Gravity.TOP or Gravity.RIGHT)
                attributes = attributes.apply {
                    layoutInDisplayCutoutMode = LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
                }
                setLayout(1, LayoutParams.MATCH_PARENT)
            }
            show()
        }
    }

    fun update(sidebarWidth: Int, blurRadius: Int, onLeft: Boolean) {
        val window = dialog?.window ?: return
        val gravity = Gravity.TOP or (if (onLeft) Gravity.LEFT else Gravity.RIGHT)
        if (window.attributes.gravity != gravity) window.setGravity(gravity)
        if (blurRadius != radius) {
            radius = blurRadius
            window.setBackgroundBlurRadius(radius)
        }
        val visibleWidth = if (radius > 0) sidebarWidth else 1
        if (visibleWidth != width && visibleWidth > 0) {
            width = visibleWidth
            window.setLayout(width, LayoutParams.MATCH_PARENT)
        }
    }

    fun dismiss() {
        dialog?.dismiss()
        dialog = null
    }
}
