package info.genzj.yaime.haptics

/**
 * User-selectable haptic feedback intensity levels.
 */
enum class HapticStrength(
    val displayName: String,
    val classicAmp: Int,
    val durationFallbackFactor: Float
) {
    LIGHT(displayName = "轻", classicAmp = 68, durationFallbackFactor = 0.65f),
    MEDIUM(displayName = "中", classicAmp = 158, durationFallbackFactor = 1.00f),
    STRONG(displayName = "强", classicAmp = 255, durationFallbackFactor = 1.40f);

    companion object {
        fun fromName(raw: String?): HapticStrength =
            entries.firstOrNull { it.name == raw } ?: MEDIUM
    }
}

/**
 * Tactile simulation themes offering distinct physical feel profiles.
 */
enum class HapticTheme(
    val displayName: String,
    val badgeLabel: String,
    val description: String
) {
    CRISP(
        displayName = "清脆线性",
        badgeLabel = "现代线性",
        description = "轻快干净的短促点按触感，适合高速连续输入"
    ),
    MECHANICAL(
        displayName = "机械键盘",
        badgeLabel = "双段段落",
        description = "模拟机械轴清脆触发与触底回弹的双段敲击手感"
    ),
    WOOD(
        displayName = "模拟木板",
        badgeLabel = "温润木感",
        description = "模拟轻敲实木板与木鱼的醇厚低频敲击，柔和带余韵"
    ),
    CLASSIC(
        displayName = "传统单一",
        badgeLabel = "定长单震",
        description = "经典单次定长脉冲振动，支持自由调节震动长短与强弱"
    );

    val supportsCustomDuration: Boolean
        get() = this == CLASSIC

    companion object {
        val DEFAULT: HapticTheme = CRISP

        fun fromName(raw: String?): HapticTheme =
            entries.firstOrNull { it.name == raw } ?: DEFAULT
    }
}

/**
 * Pulse duration presets for [HapticTheme.CLASSIC] traditional single-pulse vibration.
 */
enum class ClassicHapticDuration(
    val displayName: String,
    val shortLabel: String,
    val baseMs: Long
) {
    SHORT(displayName = "短", shortLabel = "短 · 10ms", baseMs = 10L),
    MEDIUM(displayName = "中", shortLabel = "中 · 22ms", baseMs = 22L),
    LONG(displayName = "长", shortLabel = "长 · 38ms", baseMs = 38L);

    companion object {
        val DEFAULT: ClassicHapticDuration = MEDIUM

        fun fromName(raw: String?): ClassicHapticDuration =
            entries.firstOrNull { it.name == raw } ?: DEFAULT
    }
}

/**
 * Semantic IME interaction events mapped to distinct tactile cues.
 */
enum class HapticEvent(val displayName: String) {
    KEY_TAP("普通按键"),
    KEY_MODIFIER("功能键"),
    FLICK_TRIGGER("滑动快输"),
    LONG_PRESS_OPEN("长按弹出"),
    POPUP_SLIDE_STEP("浮窗滑选"),
    RESIZE_DETENT("高度刻度"),
    DELETE_ZONE_ENTER("进入删词区"),
    DELETE_CONFIRMED("确认删词")
}

/**
 * Device vibrator hardware capabilities queried once by [HapticController] and injected into
 * [HapticPatternPlanner] so planning logic remains pure Kotlin and exhaustively JVM-testable.
 */
data class HapticCapabilities(
    val sdkInt: Int,
    val hasAmplitudeControl: Boolean,
    val supportsTickAndClick: Boolean,
    val supportsLowTick: Boolean,
    val supportsThud: Boolean
)

/**
 * Platform-independent primitive identifiers corresponding to Android
 * `VibrationEffect.Composition.PRIMITIVE_*`.
 */
enum class HapticPrimitive {
    LOW_TICK,
    TICK,
    CLICK,
    THUD
}

data class HapticPrimitiveStep(
    val primitive: HapticPrimitive,
    val scale: Float,
    val delayMs: Int = 0
)

/**
 * Pure-Kotlin tactile waveform plan converted into an Android `VibrationEffect` by [HapticController].
 */
sealed interface HapticWaveformPlan {
    data class Composition(val steps: List<HapticPrimitiveStep>) : HapticWaveformPlan

    data class OneShot(val durationMs: Long, val amplitude: Int) : HapticWaveformPlan

    data class Waveform(
        val timings: LongArray,
        val amplitudes: IntArray?
    ) : HapticWaveformPlan {
        override fun equals(other: Any?): Boolean {
            if (this === other) return true
            if (other !is Waveform) return false
            if (!timings.contentEquals(other.timings)) return false
            if (amplitudes == null && other.amplitudes == null) return true
            if (amplitudes == null || other.amplitudes == null) return false
            return amplitudes.contentEquals(other.amplitudes)
        }

        override fun hashCode(): Int {
            var result = timings.contentHashCode()
            result = 31 * result + (amplitudes?.contentHashCode() ?: 0)
            return result
        }
    }

    companion object {
        const val DEFAULT_AMPLITUDE: Int = -1
    }
}
