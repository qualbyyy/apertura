package dev.qualbyy.drdlauncher.ui

import android.annotation.SuppressLint
import android.view.MotionEvent
import android.view.View
import androidx.dynamicanimation.animation.DynamicAnimation
import androidx.dynamicanimation.animation.SpringAnimation
import androidx.dynamicanimation.animation.SpringForce
import androidx.viewpager2.widget.ViewPager2
import kotlin.math.abs

/** Tactile 120Hz spring press feedback for cards and photo frames. */
@SuppressLint("ClickableViewAccessibility")
fun View.attachSpringPress(pressedScale: Float = 0.97f) {
    val springX = SpringAnimation(this, DynamicAnimation.SCALE_X, 1f).apply {
        spring = SpringForce(1f)
            .setStiffness(SpringForce.STIFFNESS_MEDIUM)
            .setDampingRatio(SpringForce.DAMPING_RATIO_NO_BOUNCY)
    }
    val springY = SpringAnimation(this, DynamicAnimation.SCALE_Y, 1f).apply {
        spring = SpringForce(1f)
            .setStiffness(SpringForce.STIFFNESS_MEDIUM)
            .setDampingRatio(SpringForce.DAMPING_RATIO_NO_BOUNCY)
    }
    setOnTouchListener { _, event ->
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                springX.animateToFinalPosition(pressedScale)
                springY.animateToFinalPosition(pressedScale)
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                springX.animateToFinalPosition(1f)
                springY.animateToFinalPosition(1f)
            }
        }
        false
    }
}

/** Editorial press feedback for text rows: subtle opacity dip + optional right nudge. */
@SuppressLint("ClickableViewAccessibility")
fun View.attachTextPress(nudge: Boolean = true) {
    val density = resources.displayMetrics.density
    val nudgePx = if (nudge) 6f * density else 0f
    val slopPx = 12f * density
    var downX = 0f
    var downY = 0f
    val springTx = if (nudge) {
        SpringAnimation(this, DynamicAnimation.TRANSLATION_X, 0f).apply {
            spring = SpringForce(0f)
                .setStiffness(SpringForce.STIFFNESS_MEDIUM)
                .setDampingRatio(SpringForce.DAMPING_RATIO_NO_BOUNCY)
        }
    } else null
    setOnTouchListener { _, event ->
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = event.x
                downY = event.y
                animate().alpha(0.55f).setDuration(80).start()
                springTx?.animateToFinalPosition(nudgePx)
            }
            MotionEvent.ACTION_MOVE -> {
                if (abs(event.x - downX) > slopPx || abs(event.y - downY) > slopPx) {
                    animate().alpha(1f).setDuration(120).start()
                    springTx?.animateToFinalPosition(0f)
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                animate().alpha(1f).setDuration(140).start()
                springTx?.animateToFinalPosition(0f)
            }
        }
        false
    }
}

/** Subtle scale + fade depth transition for fullscreen widget pages. */
class MinimalDepthTransformer : ViewPager2.PageTransformer {
    override fun transformPage(page: View, position: Float) {
        val absPos = abs(position).coerceAtMost(1f)
        val scale = 1f - 0.03f * absPos
        page.scaleX = scale
        page.scaleY = scale
        page.alpha = 1f - 0.25f * absPos
    }
}
