package info.genzj.yaime.haptics

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HapticPatternPlannerTest {

    private val flagshipApi35 = HapticCapabilities(
        sdkInt = 35,
        hasAmplitudeControl = true,
        supportsTickAndClick = true,
        supportsLowTick = true,
        supportsThud = true
    )

    private val api30NoThudNoLowTick = HapticCapabilities(
        sdkInt = 30,
        hasAmplitudeControl = true,
        supportsTickAndClick = true,
        supportsLowTick = false,
        supportsThud = false
    )

    private val api34AmplitudeOnlyNoPrimitives = HapticCapabilities(
        sdkInt = 34,
        hasAmplitudeControl = true,
        supportsTickAndClick = false,
        supportsLowTick = false,
        supportsThud = false
    )

    private val api28DurationOnly = HapticCapabilities(
        sdkInt = 28,
        hasAmplitudeControl = false,
        supportsTickAndClick = false,
        supportsLowTick = false,
        supportsThud = false
    )

    private val allHardwareProfiles = listOf(
        flagshipApi35,
        api30NoThudNoLowTick,
        api34AmplitudeOnlyNoPrimitives,
        api28DurationOnly
    )

    @Test
    fun allThreeStrengthsAreDistinctAndStrictlyAscendingAcrossEveryThemeEventAndDevice() {
        for (caps in allHardwareProfiles) {
            for (theme in HapticTheme.entries) {
                for (dur in ClassicHapticDuration.entries) {
                    for (event in HapticEvent.entries) {
                        val light = HapticPatternPlanner.plan(theme, HapticStrength.LIGHT, dur, event, caps)
                        val medium = HapticPatternPlanner.plan(theme, HapticStrength.MEDIUM, dur, event, caps)
                        val strong = HapticPatternPlanner.plan(theme, HapticStrength.STRONG, dur, event, caps)

                        val context = "theme=$theme dur=$dur event=$event caps=$caps"
                        assertNotEquals("LIGHT must differ from MEDIUM ($context)", light, medium)
                        assertNotEquals("MEDIUM must differ from STRONG ($context)", medium, strong)
                        assertNotEquals("LIGHT must differ from STRONG ($context)", light, strong)

                        val lightEnergy = energyScore(light)
                        val mediumEnergy = energyScore(medium)
                        val strongEnergy = energyScore(strong)

                        assertTrue(
                            "Expected LIGHT ($lightEnergy) < MEDIUM ($mediumEnergy) for $context",
                            lightEnergy < mediumEnergy
                        )
                        assertTrue(
                            "Expected MEDIUM ($mediumEnergy) < STRONG ($strongEnergy) for $context",
                            mediumEnergy < strongEnergy
                        )
                    }
                }
            }
        }
    }

    @Test
    fun classicThemeProducesSinglePulseWithStrictlyAscendingDurations() {
        for (caps in allHardwareProfiles) {
            for (strength in HapticStrength.entries) {
                val shortPlan = HapticPatternPlanner.plan(
                    HapticTheme.CLASSIC, strength, ClassicHapticDuration.SHORT, HapticEvent.KEY_TAP, caps
                ) as HapticWaveformPlan.OneShot
                val medPlan = HapticPatternPlanner.plan(
                    HapticTheme.CLASSIC, strength, ClassicHapticDuration.MEDIUM, HapticEvent.KEY_TAP, caps
                ) as HapticWaveformPlan.OneShot
                val longPlan = HapticPatternPlanner.plan(
                    HapticTheme.CLASSIC, strength, ClassicHapticDuration.LONG, HapticEvent.KEY_TAP, caps
                ) as HapticWaveformPlan.OneShot

                assertTrue(
                    "SHORT (${shortPlan.durationMs}) < MEDIUM (${medPlan.durationMs}) for strength=$strength caps=$caps",
                    shortPlan.durationMs < medPlan.durationMs
                )
                assertTrue(
                    "MEDIUM (${medPlan.durationMs}) < LONG (${longPlan.durationMs}) for strength=$strength caps=$caps",
                    medPlan.durationMs < longPlan.durationMs
                )
            }
        }
    }

    @Test
    fun themesProduceDistinctTactileSignaturesOnKeyTap() {
        for (caps in listOf(flagshipApi35, api34AmplitudeOnlyNoPrimitives)) {
            val crisp = HapticPatternPlanner.plan(
                HapticTheme.CRISP, HapticStrength.MEDIUM, ClassicHapticDuration.MEDIUM, HapticEvent.KEY_TAP, caps
            )
            val mechanical = HapticPatternPlanner.plan(
                HapticTheme.MECHANICAL, HapticStrength.MEDIUM, ClassicHapticDuration.MEDIUM, HapticEvent.KEY_TAP, caps
            )
            val wood = HapticPatternPlanner.plan(
                HapticTheme.WOOD, HapticStrength.MEDIUM, ClassicHapticDuration.MEDIUM, HapticEvent.KEY_TAP, caps
            )
            val classic = HapticPatternPlanner.plan(
                HapticTheme.CLASSIC, HapticStrength.MEDIUM, ClassicHapticDuration.MEDIUM, HapticEvent.KEY_TAP, caps
            )

            assertNotEquals("CRISP vs MECHANICAL ($caps)", crisp, mechanical)
            assertNotEquals("MECHANICAL vs WOOD ($caps)", mechanical, wood)
            assertNotEquals("WOOD vs CLASSIC ($caps)", wood, classic)
            assertNotEquals("CRISP vs WOOD ($caps)", crisp, wood)
            assertNotEquals("MECHANICAL vs CLASSIC ($caps)", mechanical, classic)
        }
    }

    @Test
    fun mechanicalUsesTwoStageImpulseAndWoodUsesWarmEnvelopeOrThud() {
        // Flagship with primitives
        val mechFlagship = HapticPatternPlanner.plan(
            HapticTheme.MECHANICAL, HapticStrength.MEDIUM, ClassicHapticDuration.MEDIUM, HapticEvent.KEY_TAP, flagshipApi35
        ) as HapticWaveformPlan.Composition
        assertEquals(2, mechFlagship.steps.size)
        assertTrue(mechFlagship.steps[1].delayMs > 0)

        val woodFlagship = HapticPatternPlanner.plan(
            HapticTheme.WOOD, HapticStrength.MEDIUM, ClassicHapticDuration.MEDIUM, HapticEvent.KEY_TAP, flagshipApi35
        ) as HapticWaveformPlan.Composition
        assertEquals(HapticPrimitive.THUD, woodFlagship.steps[0].primitive)

        // Amplitude-only device without primitives
        val mechAmp = HapticPatternPlanner.plan(
            HapticTheme.MECHANICAL, HapticStrength.MEDIUM, ClassicHapticDuration.MEDIUM, HapticEvent.KEY_TAP, api34AmplitudeOnlyNoPrimitives
        ) as HapticWaveformPlan.Waveform
        assertEquals(3, mechAmp.timings.size)
        assertEquals(0, mechAmp.amplitudes!![1]) // crisp micro-gap between actuation and bottom-out

        val woodAmp = HapticPatternPlanner.plan(
            HapticTheme.WOOD, HapticStrength.MEDIUM, ClassicHapticDuration.MEDIUM, HapticEvent.KEY_TAP, api34AmplitudeOnlyNoPrimitives
        ) as HapticWaveformPlan.Waveform
        assertEquals(3, woodAmp.timings.size)
        assertTrue("Wood envelope peaks in middle segment", woodAmp.amplitudes!![1] > woodAmp.amplitudes!![0])
        assertTrue("Wood envelope decays cleanly", woodAmp.amplitudes!![1] > woodAmp.amplitudes!![2])
        assertTrue("Wood envelope has continuous warm body", woodAmp.amplitudes!![0] > 0 && woodAmp.amplitudes!![2] > 0)
    }

    @Test
    fun allPlannedValuesStayWithinValidAndroidBounds() {
        for (caps in allHardwareProfiles) {
            for (theme in HapticTheme.entries) {
                for (strength in HapticStrength.entries) {
                    for (dur in ClassicHapticDuration.entries) {
                        for (event in HapticEvent.entries) {
                            val plan = HapticPatternPlanner.plan(theme, strength, dur, event, caps)
                            when (plan) {
                                is HapticWaveformPlan.Composition -> {
                                    assertTrue(plan.steps.isNotEmpty())
                                    plan.steps.forEach { step ->
                                        assertTrue(step.scale in 0.05f..1.0f)
                                        assertTrue(step.delayMs >= 0)
                                    }
                                }
                                is HapticWaveformPlan.OneShot -> {
                                    assertTrue(plan.durationMs > 0L)
                                    assertTrue(
                                        plan.amplitude == HapticWaveformPlan.DEFAULT_AMPLITUDE ||
                                            plan.amplitude in 1..255
                                    )
                                }
                                is HapticWaveformPlan.Waveform -> {
                                    assertTrue(plan.timings.isNotEmpty())
                                    val amps = plan.amplitudes
                                    if (amps != null) {
                                        assertEquals(plan.timings.size, amps.size)
                                        plan.timings.forEach { assertTrue(it > 0L) }
                                        amps.forEach { assertTrue(it in 0..255) }
                                        assertTrue(amps.any { it > 0 })
                                    } else {
                                        assertEquals(0L, plan.timings[0])
                                        for (i in 1 until plan.timings.size) {
                                            assertTrue(plan.timings[i] > 0L)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    private fun energyScore(plan: HapticWaveformPlan): Double = when (plan) {
        is HapticWaveformPlan.Composition -> plan.steps.sumOf { step ->
            val primWeight = when (step.primitive) {
                HapticPrimitive.LOW_TICK -> 1.0
                HapticPrimitive.TICK -> 1.55
                HapticPrimitive.CLICK -> 2.30
                HapticPrimitive.THUD -> 2.50
            }
            primWeight * step.scale.toDouble()
        }
        is HapticWaveformPlan.OneShot -> {
            val amp = if (plan.amplitude == HapticWaveformPlan.DEFAULT_AMPLITUDE) 128 else plan.amplitude
            plan.durationMs.toDouble() * amp.toDouble()
        }
        is HapticWaveformPlan.Waveform -> {
            val amps = plan.amplitudes
            if (amps != null) {
                plan.timings.indices.sumOf { i -> plan.timings[i].toDouble() * amps[i].toDouble() }
            } else {
                var sum = 0.0
                for (i in 1 until plan.timings.size step 2) {
                    sum += plan.timings[i].toDouble() * 128.0
                }
                sum
            }
        }
    }
}
