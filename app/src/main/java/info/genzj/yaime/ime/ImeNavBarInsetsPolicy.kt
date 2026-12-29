package info.genzj.yaime.ime

/**
 * Pure policy for computing navigation-bar padding for the IME root column without transient
 * height drops (e.g. 981 -> 855 -> 981) during Android 15 IME show animations (issue #47).
 */
object ImeNavBarInsetsPolicy {

    data class Padding(
        val left: Int = 0,
        val right: Int = 0,
        val bottom: Int = 0
    ) {
        companion object {
            val ZERO = Padding()
        }
    }

    /**
     * Masks raw display-level navigation bar insets against the IME window's fit-inset flags
     * so sides already fitted by WindowManager (e.g. LEFT/RIGHT in landscape) are not double-padded.
     */
    fun maskByFitInsets(
        left: Int,
        right: Int,
        bottom: Int,
        fitsNavBar: Boolean,
        fitLeft: Boolean,
        fitRight: Boolean,
        fitBottom: Boolean
    ): Padding {
        if (!fitsNavBar) {
            return Padding(
                left = left.coerceAtLeast(0),
                right = right.coerceAtLeast(0),
                bottom = bottom.coerceAtLeast(0)
            )
        }
        return Padding(
            left = if (fitLeft) 0 else left.coerceAtLeast(0),
            right = if (fitRight) 0 else right.coerceAtLeast(0),
            bottom = if (fitBottom) 0 else bottom.coerceAtLeast(0)
        )
    }

    /**
     * Resolves the padding to apply when `onApplyWindowInsets` fires.
     *
     * Before WindowManager delivers the initial InsetsState to a newly attached IME window,
     * Android 15 can dispatch a transient all-zero `navigationBars()` inset while the view is
     * not yet laid out. Dropping pre-seeded WindowMetrics padding to 0 triggers an initial
     * shrink-then-grow resize that races with `InsetsAnimationControlImpl` and strands the
     * `insets_animation` leash at the smaller height.
     */
    fun resolveAppliedPadding(
        dispatchedLeft: Int,
        dispatchedRight: Int,
        dispatchedBottom: Int,
        isLaidOut: Boolean,
        fallbackMetricsPadding: Padding
    ): Padding {
        val dispatched = Padding(
            left = dispatchedLeft.coerceAtLeast(0),
            right = dispatchedRight.coerceAtLeast(0),
            bottom = dispatchedBottom.coerceAtLeast(0)
        )
        if (dispatched == Padding.ZERO && !isLaidOut && fallbackMetricsPadding != Padding.ZERO) {
            return fallbackMetricsPadding
        }
        return dispatched
    }
}
