package info.genzj.yaime.haptics

import android.content.Context
import android.media.AudioAttributes
import android.os.Build
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.annotation.RequiresApi
import info.genzj.yaime.prefs.ImeSettings

/**
 * Low-latency Android haptic feedback executor backed by [HapticPatternPlanner].
 *
 * Uses modern `VibrationEffect.Composition` primitives on API 30+ hardware that supports them,
 * amplitude-shaped waveforms/one-shots on all other devices (never fixed-strength predefined
 * effects that drop strength), and `VibrationAttributes.USAGE_TOUCH` on API 33+.
 */
class HapticController(context: Context) {

    private val vibrator: Vibrator? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        val manager = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
        manager?.defaultVibrator
    } else {
        @Suppress("DEPRECATION")
        context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
    }

    val capabilities: HapticCapabilities = queryCapabilities(vibrator)

    val hasVibrator: Boolean
        get() = vibrator?.hasVibrator() == true

    private val touchVibrationAttributes: VibrationAttributes? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            VibrationAttributes.Builder()
                .setUsage(VibrationAttributes.USAGE_TOUCH)
                .build()
        } else {
            null
        }

    @Suppress("DEPRECATION")
    private val touchAudioAttributes: AudioAttributes = AudioAttributes.Builder()
        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
        .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
        .build()

    var enabled: Boolean = true
    var theme: HapticTheme = HapticTheme.DEFAULT
    var strength: HapticStrength = HapticStrength.MEDIUM
    var classicDuration: ClassicHapticDuration = ClassicHapticDuration.DEFAULT

    fun applySettings(settings: ImeSettings) {
        enabled = settings.hapticEnabled
        theme = settings.hapticTheme
        strength = settings.hapticStrength
        classicDuration = settings.hapticClassicDuration
    }

    fun perform(event: HapticEvent) {
        if (!enabled) return
        dispatch(
            event = event,
            theme = theme,
            strength = strength,
            classicDuration = classicDuration
        )
    }

    /**
     * Immediately triggers a haptic preview using the current (or overridden) profile.
     * Respects [enabled] unless [force] is true.
     */
    fun performPreview(
        event: HapticEvent = HapticEvent.KEY_TAP,
        themeOverride: HapticTheme = theme,
        strengthOverride: HapticStrength = strength,
        classicDurationOverride: ClassicHapticDuration = classicDuration,
        force: Boolean = false
    ): Boolean {
        if (!force && !enabled) return false
        return dispatch(
            event = event,
            theme = themeOverride,
            strength = strengthOverride,
            classicDuration = classicDurationOverride
        )
    }

    private fun dispatch(
        event: HapticEvent,
        theme: HapticTheme,
        strength: HapticStrength,
        classicDuration: ClassicHapticDuration
    ): Boolean {
        val vib = vibrator ?: return false
        if (!vib.hasVibrator()) return false

        val plan = HapticPatternPlanner.plan(
            theme = theme,
            strength = strength,
            classicDuration = classicDuration,
            event = event,
            capabilities = capabilities
        )
        val effect = toVibrationEffect(plan) ?: return false
        return runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && touchVibrationAttributes != null) {
                vib.vibrate(effect, touchVibrationAttributes)
            } else {
                @Suppress("DEPRECATION")
                vib.vibrate(effect, touchAudioAttributes)
            }
            true
        }.getOrDefault(false)
    }

    private fun toVibrationEffect(plan: HapticWaveformPlan): VibrationEffect? = when (plan) {
        is HapticWaveformPlan.Composition -> {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R || plan.steps.isEmpty()) {
                null
            } else {
                val comp = VibrationEffect.startComposition()
                plan.steps.forEach { step ->
                    val primitiveId = toAndroidPrimitive(step.primitive)
                    if (step.delayMs > 0) {
                        comp.addPrimitive(primitiveId, step.scale, step.delayMs)
                    } else {
                        comp.addPrimitive(primitiveId, step.scale)
                    }
                }
                comp.compose()
            }
        }
        is HapticWaveformPlan.OneShot -> {
            val amp = if (plan.amplitude == HapticWaveformPlan.DEFAULT_AMPLITUDE) {
                VibrationEffect.DEFAULT_AMPLITUDE
            } else {
                plan.amplitude.coerceIn(1, 255)
            }
            VibrationEffect.createOneShot(plan.durationMs.coerceAtLeast(1L), amp)
        }
        is HapticWaveformPlan.Waveform -> {
            if (plan.amplitudes != null) {
                VibrationEffect.createWaveform(plan.timings, plan.amplitudes, -1)
            } else {
                VibrationEffect.createWaveform(plan.timings, -1)
            }
        }
    }

    @RequiresApi(Build.VERSION_CODES.R)
    private fun toAndroidPrimitive(primitive: HapticPrimitive): Int = when (primitive) {
        HapticPrimitive.LOW_TICK -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            VibrationEffect.Composition.PRIMITIVE_LOW_TICK
        } else {
            VibrationEffect.Composition.PRIMITIVE_TICK
        }
        HapticPrimitive.TICK -> VibrationEffect.Composition.PRIMITIVE_TICK
        HapticPrimitive.CLICK -> VibrationEffect.Composition.PRIMITIVE_CLICK
        HapticPrimitive.THUD -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            VibrationEffect.Composition.PRIMITIVE_THUD
        } else {
            VibrationEffect.Composition.PRIMITIVE_CLICK
        }
    }

    companion object {
        private fun queryCapabilities(vibrator: Vibrator?): HapticCapabilities {
            val hasAmp = vibrator?.hasAmplitudeControl() == true
            val supportsTickAndClick = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R &&
                vibrator?.areAllPrimitivesSupported(
                    VibrationEffect.Composition.PRIMITIVE_TICK,
                    VibrationEffect.Composition.PRIMITIVE_CLICK
                ) == true
            val supportsLowTick = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                vibrator?.areAllPrimitivesSupported(
                    VibrationEffect.Composition.PRIMITIVE_LOW_TICK
                ) == true
            val supportsThud = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                vibrator?.areAllPrimitivesSupported(
                    VibrationEffect.Composition.PRIMITIVE_THUD
                ) == true
            return HapticCapabilities(
                sdkInt = Build.VERSION.SDK_INT,
                hasAmplitudeControl = hasAmp,
                supportsTickAndClick = supportsTickAndClick,
                supportsLowTick = supportsLowTick,
                supportsThud = supportsThud
            )
        }
    }
}
