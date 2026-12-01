package eu.kanade.tachiyomi.widget

import android.os.Build
import android.view.View
import android.view.animation.Interpolator
import androidx.compose.animation.core.DecayAnimation
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.splineBasedDecay
import androidx.compose.ui.unit.Density
import androidx.core.view.ViewCompat
import androidx.recyclerview.widget.RecyclerView
import kotlin.math.roundToInt
import kotlin.math.sign

/**
 * Flings a list along the platform's deceleration curve without calling `OverScroller.fling`, which
 * on some high refresh rate devices draws extra frames until the display stops updating for a moment.
 */
class DecayFlingListener(private val recyclerView: RecyclerView) : RecyclerView.OnFlingListener() {

    private val density = Density(recyclerView.context)
    private var fling: Fling? = null

    private val scrollListener = object : RecyclerView.OnScrollListener() {
        override fun onScrollStateChanged(recyclerView: RecyclerView, newState: Int) {
            if (newState != RecyclerView.SCROLL_STATE_SETTLING) endFling()
        }

        override fun onScrolled(recyclerView: RecyclerView, dx: Int, dy: Int) {
            val fling = fling ?: return
            if (fling.canScroll()) return
            // Only the platform fling passes its velocity on to the edge effect
            endFling()
            val velocity = fling.velocity()
            if (fling.vertical) recyclerView.fling(0, velocity) else recyclerView.fling(velocity, 0)
        }
    }

    init {
        recyclerView.addOnScrollListener(scrollListener)
    }

    override fun onFling(velocityX: Int, velocityY: Int): Boolean {
        if ((velocityX == 0) == (velocityY == 0)) return false
        val vertical = velocityY != 0
        val max = recyclerView.maxFlingVelocity
        val velocity = (if (vertical) velocityY else velocityX).coerceIn(-max, max)
        val newFling = Fling(vertical, velocity)
        if (!newFling.canScroll()) return false

        endFling()
        val distance = newFling.distance
        recyclerView.startNestedScroll(
            if (vertical) ViewCompat.SCROLL_AXIS_VERTICAL else ViewCompat.SCROLL_AXIS_HORIZONTAL,
            ViewCompat.TYPE_NON_TOUCH,
        )
        recyclerView.smoothScrollBy(
            if (vertical) 0 else distance,
            if (vertical) distance else 0,
            newFling,
            newFling.durationMillis,
        )
        fling = newFling
        // The velocity RecyclerView reports for the refresh rate is only known for platform flings
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            recyclerView.requestedFrameRate = View.REQUESTED_FRAME_RATE_CATEGORY_HIGH
        }
        return true
    }

    private fun endFling() {
        if (fling == null) return
        fling = null
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            recyclerView.requestedFrameRate = View.REQUESTED_FRAME_RATE_CATEGORY_DEFAULT
        }
    }

    private inner class Fling(val vertical: Boolean, velocity: Int) : Interpolator {
        private val decay =
            DecayAnimation(splineBasedDecay<Float>(density), Float.VectorConverter, 0f, velocity.toFloat())
        private val direction = velocity.sign
        private var fraction = 0f

        val distance = decay.targetValue.roundToInt()
        val durationMillis = (decay.durationNanos / 1_000_000).toInt().coerceAtLeast(1)

        fun canScroll() =
            if (vertical) recyclerView.canScrollVertically(direction) else recyclerView.canScrollHorizontally(direction)

        fun velocity() = decay.getVelocityVectorFromNanos((decay.durationNanos * fraction).toLong()).value.roundToInt()

        override fun getInterpolation(input: Float): Float {
            fraction = input
            return if (input >= 1f) 1f else decay.getValueFromNanos((decay.durationNanos * input.toDouble()).toLong()) / decay.targetValue
        }
    }
}

fun <T : RecyclerView> T.useDecayFling(): T = apply { onFlingListener = DecayFlingListener(this) }
