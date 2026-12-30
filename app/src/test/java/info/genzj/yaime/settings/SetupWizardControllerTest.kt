package info.genzj.yaime.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SetupWizardControllerTest {

    @Test
    fun autoLaunchRunsOnlyWhenIncompleteAndImeNotYetActive() {
        assertTrue(SetupWizardController.shouldAutoLaunchWizard(false, ImeSetupState.NOT_ENABLED))
        assertTrue(SetupWizardController.shouldAutoLaunchWizard(false, ImeSetupState.ENABLED_NOT_SELECTED))
        assertFalse(SetupWizardController.shouldAutoLaunchWizard(false, ImeSetupState.ACTIVE))
        assertFalse(SetupWizardController.shouldAutoLaunchWizard(true, ImeSetupState.NOT_ENABLED))
    }

    @Test
    fun wizardStepsAdvanceAndRewindAcrossAllFourStages() {
        assertEquals(4, SetupWizardStep.TOTAL_STEPS)
        assertNull(SetupWizardController.previousStep(SetupWizardStep.CHOOSE_LAYOUT))
        assertEquals(SetupWizardStep.CHOOSE_THEME, SetupWizardController.nextStep(SetupWizardStep.CHOOSE_LAYOUT))
        assertEquals(SetupWizardStep.ENABLE_IME, SetupWizardController.nextStep(SetupWizardStep.CHOOSE_THEME))
        assertEquals(SetupWizardStep.READY, SetupWizardController.nextStep(SetupWizardStep.ENABLE_IME))
        assertNull(SetupWizardController.nextStep(SetupWizardStep.READY))
        assertEquals(SetupWizardStep.ENABLE_IME, SetupWizardController.previousStep(SetupWizardStep.READY))
    }
}
