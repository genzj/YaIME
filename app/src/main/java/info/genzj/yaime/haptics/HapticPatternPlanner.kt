package info.genzj.yaime.haptics

import kotlin.math.roundToInt

/**
 * Pure-Kotlin tactile waveform planner translating (theme, strength, classicDuration, event,
 * hardware capabilities) into a hardware-appropriate [HapticWaveformPlan].
 *
 * Key invariants:
 * - Never emits fixed-strength predefined effects that ignore [HapticStrength].
 * - Guarantees unmistakable physical separation between LIGHT, MEDIUM, and STRONG across all
 *   capability tiers (including OEM HALs that quantize primitive scaling, amplitude-controlled
 *   motors without primitives, and basic duration-only motors).
 */
object HapticPatternPlanner {

    private const val API_30 = 30
    private const val API_31 = 31

    fun plan(
        theme: HapticTheme,
        strength: HapticStrength,
        classicDuration: ClassicHapticDuration,
        event: HapticEvent,
        capabilities: HapticCapabilities
    ): HapticWaveformPlan = when (theme) {
        HapticTheme.CRISP -> planCrisp(strength, event, capabilities)
        HapticTheme.MECHANICAL -> planMechanical(strength, event, capabilities)
        HapticTheme.WOOD -> planWood(strength, event, capabilities)
        HapticTheme.CLASSIC -> planClassic(strength, classicDuration, event, capabilities)
    }

    private fun planCrisp(
        strength: HapticStrength,
        event: HapticEvent,
        caps: HapticCapabilities
    ): HapticWaveformPlan {
        if (caps.sdkInt >= API_30 && caps.supportsTickAndClick) {
            val softPrim = if (caps.supportsLowTick) HapticPrimitive.LOW_TICK else HapticPrimitive.TICK
            val steps = when (event) {
                HapticEvent.KEY_TAP -> when (strength) {
                    HapticStrength.LIGHT -> listOf(step(softPrim, 0.26f))
                    HapticStrength.MEDIUM -> listOf(step(HapticPrimitive.TICK, 0.62f))
                    HapticStrength.STRONG -> listOf(step(HapticPrimitive.CLICK, 1.00f))
                }
                HapticEvent.KEY_MODIFIER -> when (strength) {
                    HapticStrength.LIGHT -> listOf(step(softPrim, 0.36f))
                    HapticStrength.MEDIUM -> listOf(step(HapticPrimitive.TICK, 0.78f))
                    HapticStrength.STRONG -> listOf(step(HapticPrimitive.CLICK, 1.00f))
                }
                HapticEvent.FLICK_TRIGGER -> when (strength) {
                    HapticStrength.LIGHT -> listOf(step(softPrim, 0.30f))
                    HapticStrength.MEDIUM -> listOf(step(HapticPrimitive.TICK, 0.70f))
                    HapticStrength.STRONG -> listOf(step(HapticPrimitive.CLICK, 0.94f))
                }
                HapticEvent.LONG_PRESS_OPEN,
                HapticEvent.DELETE_ZONE_ENTER -> when (strength) {
                    HapticStrength.LIGHT -> listOf(step(HapticPrimitive.TICK, 0.34f))
                    HapticStrength.MEDIUM -> listOf(step(HapticPrimitive.CLICK, 0.68f))
                    HapticStrength.STRONG -> listOf(
                        step(HapticPrimitive.CLICK, 1.00f),
                        step(HapticPrimitive.TICK, 0.45f, delayMs = 12)
                    )
                }
                HapticEvent.POPUP_SLIDE_STEP -> when (strength) {
                    HapticStrength.LIGHT -> listOf(step(softPrim, 0.18f))
                    HapticStrength.MEDIUM -> listOf(step(softPrim, 0.48f))
                    HapticStrength.STRONG -> listOf(step(HapticPrimitive.TICK, 0.85f))
                }
                HapticEvent.RESIZE_DETENT -> when (strength) {
                    HapticStrength.LIGHT -> listOf(step(softPrim, 0.24f))
                    HapticStrength.MEDIUM -> listOf(step(HapticPrimitive.TICK, 0.58f))
                    HapticStrength.STRONG -> listOf(step(HapticPrimitive.CLICK, 0.90f))
                }
                HapticEvent.DELETE_CONFIRMED -> when (strength) {
                    HapticStrength.LIGHT -> listOf(
                        step(softPrim, 0.28f),
                        step(HapticPrimitive.TICK, 0.38f, delayMs = 28)
                    )
                    HapticStrength.MEDIUM -> listOf(
                        step(HapticPrimitive.TICK, 0.60f),
                        step(HapticPrimitive.CLICK, 0.74f, delayMs = 28)
                    )
                    HapticStrength.STRONG -> listOf(
                        step(HapticPrimitive.CLICK, 0.88f),
                        step(HapticPrimitive.CLICK, 1.00f, delayMs = 28)
                    )
                }
            }
            return HapticWaveformPlan.Composition(steps)
        }

        if (event == HapticEvent.DELETE_CONFIRMED) {
            return buildDoublePulseFallback(
                hasAmplitudeControl = caps.hasAmplitudeControl,
                firstMs = when (strength) {
                    HapticStrength.LIGHT -> 6L
                    HapticStrength.MEDIUM -> 11L
                    HapticStrength.STRONG -> 17L
                },
                gapMs = 26L,
                secondMs = when (strength) {
                    HapticStrength.LIGHT -> 9L
                    HapticStrength.MEDIUM -> 15L
                    HapticStrength.STRONG -> 23L
                },
                firstAmp = when (strength) {
                    HapticStrength.LIGHT -> 62
                    HapticStrength.MEDIUM -> 148
                    HapticStrength.STRONG -> 230
                },
                secondAmp = when (strength) {
                    HapticStrength.LIGHT -> 82
                    HapticStrength.MEDIUM -> 182
                    HapticStrength.STRONG -> 255
                }
            )
        }

        val (baseMs, baseAmp) = when (strength) {
            HapticStrength.LIGHT -> 7L to 64
            HapticStrength.MEDIUM -> 13L to 156
            HapticStrength.STRONG -> 21L to 255
        }
        val durationMs = scaleDuration(baseMs, eventDurationFactor(event), minMs = 4L)
        val amp = if (caps.hasAmplitudeControl) {
            scaleAmp(baseAmp, eventAmpFactor(event))
        } else {
            HapticWaveformPlan.DEFAULT_AMPLITUDE
        }
        return HapticWaveformPlan.OneShot(durationMs, amp)
    }

    private fun planMechanical(
        strength: HapticStrength,
        event: HapticEvent,
        caps: HapticCapabilities
    ): HapticWaveformPlan {
        if (caps.sdkInt >= API_30 && caps.supportsTickAndClick) {
            val softPrim = if (caps.supportsLowTick) HapticPrimitive.LOW_TICK else HapticPrimitive.TICK
            val bottomPrim = if (caps.sdkInt >= API_31 && caps.supportsThud) {
                HapticPrimitive.THUD
            } else {
                HapticPrimitive.CLICK
            }
            val steps = when (event) {
                HapticEvent.KEY_TAP -> when (strength) {
                    HapticStrength.LIGHT -> listOf(
                        step(HapticPrimitive.TICK, 0.30f),
                        step(softPrim, 0.18f, delayMs = 10)
                    )
                    HapticStrength.MEDIUM -> listOf(
                        step(HapticPrimitive.CLICK, 0.65f),
                        step(HapticPrimitive.TICK, 0.42f, delayMs = 11)
                    )
                    HapticStrength.STRONG -> listOf(
                        step(HapticPrimitive.CLICK, 1.00f),
                        step(bottomPrim, 0.85f, delayMs = 12)
                    )
                }
                HapticEvent.KEY_MODIFIER -> when (strength) {
                    HapticStrength.LIGHT -> listOf(
                        step(HapticPrimitive.TICK, 0.38f),
                        step(softPrim, 0.25f, delayMs = 12)
                    )
                    HapticStrength.MEDIUM -> listOf(
                        step(HapticPrimitive.CLICK, 0.76f),
                        step(bottomPrim, 0.56f, delayMs = 13)
                    )
                    HapticStrength.STRONG -> listOf(
                        step(HapticPrimitive.CLICK, 1.00f),
                        step(bottomPrim, 1.00f, delayMs = 14)
                    )
                }
                HapticEvent.FLICK_TRIGGER -> when (strength) {
                    HapticStrength.LIGHT -> listOf(
                        step(HapticPrimitive.TICK, 0.32f),
                        step(softPrim, 0.20f, delayMs = 8)
                    )
                    HapticStrength.MEDIUM -> listOf(
                        step(HapticPrimitive.CLICK, 0.64f),
                        step(HapticPrimitive.TICK, 0.44f, delayMs = 9)
                    )
                    HapticStrength.STRONG -> listOf(
                        step(HapticPrimitive.CLICK, 0.96f),
                        step(HapticPrimitive.CLICK, 0.72f, delayMs = 10)
                    )
                }
                HapticEvent.LONG_PRESS_OPEN,
                HapticEvent.DELETE_ZONE_ENTER -> when (strength) {
                    HapticStrength.LIGHT -> listOf(
                        step(HapticPrimitive.TICK, 0.40f),
                        step(HapticPrimitive.CLICK, 0.32f, delayMs = 14)
                    )
                    HapticStrength.MEDIUM -> listOf(
                        step(HapticPrimitive.CLICK, 0.78f),
                        step(bottomPrim, 0.66f, delayMs = 15)
                    )
                    HapticStrength.STRONG -> listOf(
                        step(HapticPrimitive.CLICK, 1.00f),
                        step(bottomPrim, 1.00f, delayMs = 16)
                    )
                }
                HapticEvent.POPUP_SLIDE_STEP -> when (strength) {
                    HapticStrength.LIGHT -> listOf(step(softPrim, 0.22f))
                    HapticStrength.MEDIUM -> listOf(step(HapticPrimitive.TICK, 0.56f))
                    HapticStrength.STRONG -> listOf(step(HapticPrimitive.CLICK, 0.92f))
                }
                HapticEvent.RESIZE_DETENT -> when (strength) {
                    HapticStrength.LIGHT -> listOf(step(HapticPrimitive.TICK, 0.26f))
                    HapticStrength.MEDIUM -> listOf(step(HapticPrimitive.TICK, 0.62f))
                    HapticStrength.STRONG -> listOf(step(HapticPrimitive.CLICK, 0.94f))
                }
                HapticEvent.DELETE_CONFIRMED -> when (strength) {
                    HapticStrength.LIGHT -> listOf(
                        step(HapticPrimitive.TICK, 0.34f),
                        step(HapticPrimitive.CLICK, 0.42f, delayMs = 26)
                    )
                    HapticStrength.MEDIUM -> listOf(
                        step(HapticPrimitive.CLICK, 0.70f),
                        step(bottomPrim, 0.78f, delayMs = 26)
                    )
                    HapticStrength.STRONG -> listOf(
                        step(HapticPrimitive.CLICK, 0.95f),
                        step(bottomPrim, 1.00f, delayMs = 26)
                    )
                }
            }
            return HapticWaveformPlan.Composition(steps)
        }

        // Crisp ratchet single-tick for rapid micro-steps
        if (event == HapticEvent.POPUP_SLIDE_STEP || event == HapticEvent.RESIZE_DETENT) {
            val (ms, amp) = when (strength) {
                HapticStrength.LIGHT -> 5L to 62
                HapticStrength.MEDIUM -> 9L to 144
                HapticStrength.STRONG -> 14L to 232
            }
            return HapticWaveformPlan.OneShot(
                durationMs = if (event == HapticEvent.RESIZE_DETENT) ms + 1L else ms,
                amplitude = if (caps.hasAmplitudeControl) amp else HapticWaveformPlan.DEFAULT_AMPLITUDE
            )
        }

        // Two-stage mechanical switch envelope: crisp actuation spike + micro-gap + bottom-out snap
        val isHeavy = event == HapticEvent.KEY_MODIFIER ||
            event == HapticEvent.LONG_PRESS_OPEN ||
            event == HapticEvent.DELETE_ZONE_ENTER
        val isDoubleConfirm = event == HapticEvent.DELETE_CONFIRMED

        val attackMs = when (strength) {
            HapticStrength.LIGHT -> if (isHeavy) 7L else 6L
            HapticStrength.MEDIUM -> if (isHeavy) 12L else 10L
            HapticStrength.STRONG -> if (isHeavy) 16L else 14L
        }
        val gapMs = when {
            isDoubleConfirm -> 24L
            strength == HapticStrength.LIGHT -> 8L
            strength == HapticStrength.MEDIUM -> 10L
            else -> 11L
        }
        val bottomMs = when (strength) {
            HapticStrength.LIGHT -> if (isHeavy || isDoubleConfirm) 5L else 4L
            HapticStrength.MEDIUM -> if (isHeavy || isDoubleConfirm) 8L else 6L
            HapticStrength.STRONG -> if (isHeavy || isDoubleConfirm) 12L else 10L
        }
        val attackAmp = when (strength) {
            HapticStrength.LIGHT -> if (isHeavy) 90 else 76
            HapticStrength.MEDIUM -> if (isHeavy) 192 else 172
            HapticStrength.STRONG -> 255
        }
        val bottomAmp = when (strength) {
            HapticStrength.LIGHT -> if (isHeavy || isDoubleConfirm) 54 else 42
            HapticStrength.MEDIUM -> if (isHeavy || isDoubleConfirm) 132 else 106
            HapticStrength.STRONG -> if (isHeavy || isDoubleConfirm) 220 else 192
        }

        return buildDoublePulseFallback(
            hasAmplitudeControl = caps.hasAmplitudeControl,
            firstMs = attackMs,
            gapMs = gapMs,
            secondMs = bottomMs,
            firstAmp = attackAmp,
            secondAmp = bottomAmp
        )
    }

    private fun planWood(
        strength: HapticStrength,
        event: HapticEvent,
        caps: HapticCapabilities
    ): HapticWaveformPlan {
        if (caps.sdkInt >= API_31 && caps.supportsThud) {
            val echoPrim = if (caps.supportsLowTick) HapticPrimitive.LOW_TICK else HapticPrimitive.THUD
            val steps = when (event) {
                HapticEvent.KEY_TAP -> when (strength) {
                    HapticStrength.LIGHT -> listOf(step(HapticPrimitive.THUD, 0.28f))
                    HapticStrength.MEDIUM -> listOf(
                        step(HapticPrimitive.THUD, 0.68f),
                        step(echoPrim, 0.30f, delayMs = 13)
                    )
                    HapticStrength.STRONG -> listOf(
                        step(HapticPrimitive.THUD, 1.00f),
                        step(HapticPrimitive.THUD, 0.62f, delayMs = 15)
                    )
                }
                HapticEvent.KEY_MODIFIER -> when (strength) {
                    HapticStrength.LIGHT -> listOf(step(HapticPrimitive.THUD, 0.38f))
                    HapticStrength.MEDIUM -> listOf(
                        step(HapticPrimitive.THUD, 0.78f),
                        step(HapticPrimitive.THUD, 0.36f, delayMs = 15)
                    )
                    HapticStrength.STRONG -> listOf(
                        step(HapticPrimitive.THUD, 1.00f),
                        step(HapticPrimitive.THUD, 0.78f, delayMs = 16)
                    )
                }
                HapticEvent.FLICK_TRIGGER -> when (strength) {
                    HapticStrength.LIGHT -> listOf(step(HapticPrimitive.THUD, 0.32f))
                    HapticStrength.MEDIUM -> listOf(
                        step(HapticPrimitive.THUD, 0.70f),
                        step(echoPrim, 0.34f, delayMs = 11)
                    )
                    HapticStrength.STRONG -> listOf(
                        step(HapticPrimitive.THUD, 0.96f),
                        step(HapticPrimitive.THUD, 0.56f, delayMs = 13)
                    )
                }
                HapticEvent.LONG_PRESS_OPEN,
                HapticEvent.DELETE_ZONE_ENTER -> when (strength) {
                    HapticStrength.LIGHT -> listOf(
                        step(HapticPrimitive.THUD, 0.34f),
                        step(echoPrim, 0.24f, delayMs = 15)
                    )
                    HapticStrength.MEDIUM -> listOf(
                        step(HapticPrimitive.THUD, 0.80f),
                        step(HapticPrimitive.THUD, 0.44f, delayMs = 16)
                    )
                    HapticStrength.STRONG -> listOf(
                        step(HapticPrimitive.THUD, 1.00f),
                        step(HapticPrimitive.THUD, 0.82f, delayMs = 18)
                    )
                }
                HapticEvent.POPUP_SLIDE_STEP -> when (strength) {
                    HapticStrength.LIGHT -> listOf(step(HapticPrimitive.THUD, 0.20f))
                    HapticStrength.MEDIUM -> listOf(step(HapticPrimitive.THUD, 0.50f))
                    HapticStrength.STRONG -> listOf(step(HapticPrimitive.THUD, 0.84f))
                }
                HapticEvent.RESIZE_DETENT -> when (strength) {
                    HapticStrength.LIGHT -> listOf(step(HapticPrimitive.THUD, 0.24f))
                    HapticStrength.MEDIUM -> listOf(step(HapticPrimitive.THUD, 0.56f))
                    HapticStrength.STRONG -> listOf(step(HapticPrimitive.THUD, 0.88f))
                }
                HapticEvent.DELETE_CONFIRMED -> when (strength) {
                    HapticStrength.LIGHT -> listOf(
                        step(HapticPrimitive.THUD, 0.30f),
                        step(HapticPrimitive.THUD, 0.42f, delayMs = 30)
                    )
                    HapticStrength.MEDIUM -> listOf(
                        step(HapticPrimitive.THUD, 0.68f),
                        step(HapticPrimitive.THUD, 0.82f, delayMs = 30)
                    )
                    HapticStrength.STRONG -> listOf(
                        step(HapticPrimitive.THUD, 0.94f),
                        step(HapticPrimitive.THUD, 1.00f, delayMs = 30)
                    )
                }
            }
            return HapticWaveformPlan.Composition(steps)
        }

        // Warm sculpted wooden-board percussion envelope: soft rise -> warm body -> damped decay
        if (caps.hasAmplitudeControl) {
            if (event == HapticEvent.DELETE_CONFIRMED) {
                return when (strength) {
                    HapticStrength.LIGHT -> HapticWaveformPlan.Waveform(
                        timings = longArrayOf(4L, 8L, 5L, 26L, 5L, 10L, 6L),
                        amplitudes = intArrayOf(36, 70, 28, 0, 44, 86, 34)
                    )
                    HapticStrength.MEDIUM -> HapticWaveformPlan.Waveform(
                        timings = longArrayOf(6L, 12L, 7L, 26L, 7L, 15L, 9L),
                        amplitudes = intArrayOf(86, 158, 62, 0, 108, 194, 78)
                    )
                    HapticStrength.STRONG -> HapticWaveformPlan.Waveform(
                        timings = longArrayOf(8L, 16L, 10L, 26L, 9L, 20L, 12L),
                        amplitudes = intArrayOf(148, 232, 102, 0, 178, 255, 132)
                    )
                }
            }

            val isMicro = event == HapticEvent.POPUP_SLIDE_STEP || event == HapticEvent.RESIZE_DETENT
            val isHeavy = event == HapticEvent.KEY_MODIFIER ||
                event == HapticEvent.LONG_PRESS_OPEN ||
                event == HapticEvent.DELETE_ZONE_ENTER

            val (riseMs, bodyMs, tailMs) = when (strength) {
                HapticStrength.LIGHT -> when {
                    isMicro -> Triple(4L, 7L, 4L)
                    isHeavy -> Triple(6L, 11L, 7L)
                    else -> Triple(5L, 9L, 6L)
                }
                HapticStrength.MEDIUM -> when {
                    isMicro -> Triple(5L, 10L, 6L)
                    isHeavy -> Triple(8L, 16L, 10L)
                    else -> Triple(7L, 14L, 8L)
                }
                HapticStrength.STRONG -> when {
                    isMicro -> Triple(6L, 13L, 8L)
                    isHeavy -> Triple(10L, 22L, 14L)
                    else -> Triple(9L, 19L, 12L)
                }
            }
            val (riseAmp, bodyAmp, tailAmp) = when (strength) {
                HapticStrength.LIGHT -> when {
                    isMicro -> Triple(34, 62, 24)
                    isHeavy -> Triple(52, 98, 40)
                    else -> Triple(44, 82, 32)
                }
                HapticStrength.MEDIUM -> when {
                    isMicro -> Triple(76, 138, 52)
                    isHeavy -> Triple(116, 204, 84)
                    else -> Triple(98, 178, 70)
                }
                HapticStrength.STRONG -> when {
                    isMicro -> Triple(122, 212, 86)
                    isHeavy -> Triple(180, 255, 138)
                    else -> Triple(158, 255, 118)
                }
            }

            return HapticWaveformPlan.Waveform(
                timings = longArrayOf(riseMs, bodyMs, tailMs),
                amplitudes = intArrayOf(riseAmp, bodyAmp, tailAmp)
            )
        }

        // Duration-only fallback: warm low-frequency longer knocks distinct from CRISP/MECHANICAL
        val baseMs = when (strength) {
            HapticStrength.LIGHT -> 10L
            HapticStrength.MEDIUM -> 19L
            HapticStrength.STRONG -> 30L
        }
        if (event == HapticEvent.DELETE_CONFIRMED) {
            return HapticWaveformPlan.Waveform(
                timings = longArrayOf(0L, baseMs, 28L, baseMs + 4L),
                amplitudes = null
            )
        }
        return HapticWaveformPlan.OneShot(
            durationMs = scaleDuration(baseMs, eventDurationFactor(event), minMs = 6L),
            amplitude = HapticWaveformPlan.DEFAULT_AMPLITUDE
        )
    }

    private fun planClassic(
        strength: HapticStrength,
        classicDuration: ClassicHapticDuration,
        event: HapticEvent,
        caps: HapticCapabilities
    ): HapticWaveformPlan {
        val baseMs = classicDuration.baseMs
        val eventFactor = eventDurationFactor(event)
        val durationMs = if (caps.hasAmplitudeControl) {
            scaleDuration(baseMs, eventFactor, minMs = 5L)
        } else {
            // Without amplitude control, combine duration preset and strength factor so both remain distinct
            scaleDuration(baseMs, eventFactor * strength.durationFallbackFactor, minMs = 5L)
        }

        if (event == HapticEvent.DELETE_CONFIRMED) {
            val amp = if (caps.hasAmplitudeControl) {
                strength.classicAmp
            } else {
                HapticWaveformPlan.DEFAULT_AMPLITUDE
            }
            val secondAmp = if (caps.hasAmplitudeControl) {
                (strength.classicAmp * 1.15f).roundToInt().coerceIn(24, 255)
            } else {
                HapticWaveformPlan.DEFAULT_AMPLITUDE
            }
            return buildDoublePulseFallback(
                hasAmplitudeControl = caps.hasAmplitudeControl,
                firstMs = durationMs,
                gapMs = 28L,
                secondMs = (durationMs * 1.2f).roundToInt().toLong().coerceAtLeast(durationMs + 2L),
                firstAmp = amp,
                secondAmp = secondAmp
            )
        }

        val amp = if (caps.hasAmplitudeControl) {
            scaleAmp(strength.classicAmp, eventAmpFactor(event))
        } else {
            HapticWaveformPlan.DEFAULT_AMPLITUDE
        }
        return HapticWaveformPlan.OneShot(durationMs = durationMs, amplitude = amp)
    }

    private fun buildDoublePulseFallback(
        hasAmplitudeControl: Boolean,
        firstMs: Long,
        gapMs: Long,
        secondMs: Long,
        firstAmp: Int,
        secondAmp: Int
    ): HapticWaveformPlan.Waveform = if (hasAmplitudeControl) {
        HapticWaveformPlan.Waveform(
            timings = longArrayOf(firstMs, gapMs, secondMs),
            amplitudes = intArrayOf(
                firstAmp.coerceIn(1, 255),
                0,
                secondAmp.coerceIn(1, 255)
            )
        )
    } else {
        HapticWaveformPlan.Waveform(
            timings = longArrayOf(0L, firstMs, gapMs, secondMs),
            amplitudes = null
        )
    }

    private fun step(primitive: HapticPrimitive, scale: Float, delayMs: Int = 0): HapticPrimitiveStep =
        HapticPrimitiveStep(
            primitive = primitive,
            scale = scale.coerceIn(0.05f, 1.0f),
            delayMs = delayMs.coerceAtLeast(0)
        )

    private fun eventDurationFactor(event: HapticEvent): Float = when (event) {
        HapticEvent.POPUP_SLIDE_STEP -> 0.65f
        HapticEvent.RESIZE_DETENT -> 0.78f
        HapticEvent.KEY_TAP -> 1.00f
        HapticEvent.FLICK_TRIGGER -> 1.08f
        HapticEvent.KEY_MODIFIER -> 1.20f
        HapticEvent.LONG_PRESS_OPEN,
        HapticEvent.DELETE_ZONE_ENTER,
        HapticEvent.DELETE_CONFIRMED -> 1.28f
    }

    private fun eventAmpFactor(event: HapticEvent): Float = when (event) {
        HapticEvent.POPUP_SLIDE_STEP -> 0.78f
        HapticEvent.RESIZE_DETENT -> 0.86f
        HapticEvent.KEY_TAP -> 1.00f
        HapticEvent.FLICK_TRIGGER -> 1.04f
        HapticEvent.KEY_MODIFIER -> 1.08f
        HapticEvent.LONG_PRESS_OPEN,
        HapticEvent.DELETE_ZONE_ENTER,
        HapticEvent.DELETE_CONFIRMED -> 1.12f
    }

    private fun scaleDuration(baseMs: Long, factor: Float, minMs: Long): Long =
        (baseMs * factor).roundToInt().toLong().coerceAtLeast(minMs)

    private fun scaleAmp(baseAmp: Int, factor: Float): Int =
        (baseAmp * factor).roundToInt().coerceIn(20, 255)
}
