package info.genzj.yaime.haptics

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager

enum class HapticStrength(val scale: Float, val oneShotMs: Long, val oneShotAmp: Int) {
    LIGHT(0.32f, 6L, 48),
    MEDIUM(0.58f, 10L, 96),
    STRONG(0.88f, 15L, 160)
}

enum class HapticEvent {
    KEY_TAP,
    KEY_MODIFIER,
    FLICK_TRIGGER,
    LONG_PRESS_OPEN,
    POPUP_SLIDE_STEP,
    RESIZE_DETENT,
    DELETE_ZONE_ENTER,
    DELETE_CONFIRMED
}

/**
 * Natural, low-latency haptic feedback controller using modern Android VibrationEffect primitives
 * (PRIMITIVE_LOW_TICK / PRIMITIVE_TICK / PRIMITIVE_CLICK on API 30+) with smooth fallbacks on API 26-29.
 */
class HapticController(context: Context) {

    private val vibrator: Vibrator? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        val manager = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
        manager?.defaultVibrator
    } else {
        @Suppress("DEPRECATION")
        context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
    }

    private val hasAmplitudeControl: Boolean = vibrator?.hasAmplitudeControl() == true

    private val supportsLowTick: Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
        vibrator?.areAllPrimitivesSupported(VibrationEffect.Composition.PRIMITIVE_LOW_TICK) == true

    private val supportsTickAndClick: Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R &&
        vibrator?.areAllPrimitivesSupported(
            VibrationEffect.Composition.PRIMITIVE_TICK,
            VibrationEffect.Composition.PRIMITIVE_CLICK
        ) == true

    var enabled: Boolean = true
    var strength: HapticStrength = HapticStrength.MEDIUM

    fun perform(event: HapticEvent) {
        if (!enabled) return
        val vib = vibrator ?: return
        if (!vib.hasVibrator()) return

        val effect = buildEffect(event) ?: return
        runCatching { vib.vibrate(effect) }
    }

    private fun buildEffect(event: HapticEvent): VibrationEffect? {
        val baseScale = strength.scale

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && supportsTickAndClick) {
            val comp = VibrationEffect.startComposition()
            when (event) {
                HapticEvent.KEY_TAP -> {
                    val prim = if (supportsLowTick) {
                        VibrationEffect.Composition.PRIMITIVE_LOW_TICK
                    } else {
                        VibrationEffect.Composition.PRIMITIVE_TICK
                    }
                    comp.addPrimitive(prim, (baseScale * 0.78f).coerceIn(0.15f, 1f))
                }
                HapticEvent.KEY_MODIFIER -> {
                    comp.addPrimitive(
                        VibrationEffect.Composition.PRIMITIVE_CLICK,
                        (baseScale * 0.92f).coerceIn(0.2f, 1f)
                    )
                }
                HapticEvent.FLICK_TRIGGER -> {
                    comp.addPrimitive(
                        VibrationEffect.Composition.PRIMITIVE_TICK,
                        (baseScale * 0.85f).coerceIn(0.2f, 1f)
                    )
                }
                HapticEvent.LONG_PRESS_OPEN -> {
                    comp.addPrimitive(
                        VibrationEffect.Composition.PRIMITIVE_CLICK,
                        (baseScale * 1.0f).coerceIn(0.25f, 1f)
                    )
                }
                HapticEvent.POPUP_SLIDE_STEP -> {
                    val prim = if (supportsLowTick) {
                        VibrationEffect.Composition.PRIMITIVE_LOW_TICK
                    } else {
                        VibrationEffect.Composition.PRIMITIVE_TICK
                    }
                    comp.addPrimitive(prim, (baseScale * 0.55f).coerceIn(0.12f, 0.8f))
                }
                HapticEvent.RESIZE_DETENT -> {
                    comp.addPrimitive(
                        VibrationEffect.Composition.PRIMITIVE_TICK,
                        (baseScale * 0.75f).coerceIn(0.2f, 0.9f)
                    )
                }
                HapticEvent.DELETE_ZONE_ENTER -> {
                    comp.addPrimitive(
                        VibrationEffect.Composition.PRIMITIVE_CLICK,
                        (baseScale * 0.95f).coerceIn(0.25f, 1f)
                    )
                }
                HapticEvent.DELETE_CONFIRMED -> {
                    comp.addPrimitive(
                        VibrationEffect.Composition.PRIMITIVE_TICK,
                        (baseScale * 0.85f).coerceIn(0.2f, 1f)
                    )
                    comp.addPrimitive(
                        VibrationEffect.Composition.PRIMITIVE_CLICK,
                        (baseScale * 1.0f).coerceIn(0.25f, 1f),
                        32
                    )
                }
            }
            return comp.compose()
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val predefined = when (event) {
                HapticEvent.KEY_MODIFIER,
                HapticEvent.LONG_PRESS_OPEN,
                HapticEvent.DELETE_ZONE_ENTER,
                HapticEvent.DELETE_CONFIRMED -> VibrationEffect.EFFECT_CLICK
                else -> VibrationEffect.EFFECT_TICK
            }
            return VibrationEffect.createPredefined(predefined)
        }

        val duration = when (event) {
            HapticEvent.KEY_MODIFIER,
            HapticEvent.LONG_PRESS_OPEN,
            HapticEvent.DELETE_ZONE_ENTER,
            HapticEvent.DELETE_CONFIRMED -> strength.oneShotMs + 3L
            HapticEvent.POPUP_SLIDE_STEP -> (strength.oneShotMs - 3L).coerceAtLeast(4L)
            else -> strength.oneShotMs
        }
        val amp = if (hasAmplitudeControl) strength.oneShotAmp else VibrationEffect.DEFAULT_AMPLITUDE
        return VibrationEffect.createOneShot(duration, amp)
    }
}
