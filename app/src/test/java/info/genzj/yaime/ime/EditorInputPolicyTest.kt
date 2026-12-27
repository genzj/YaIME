package info.genzj.yaime.ime

import android.text.InputType
import info.genzj.yaime.keyboard.model.EnglishLayoutMode
import info.genzj.yaime.keyboard.model.InputMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EditorInputPolicyTest {

    @Test
    fun urlAddressBarStaysInMainModeWithoutDirectCommitEnglish() {
        val uriType = InputType.TYPE_CLASS_TEXT or
            InputType.TYPE_TEXT_VARIATION_URI or
            InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
        val sig = EditorInputPolicy.EditorSignature("com.android.chrome", 101, uriType)

        val transition = EditorInputPolicy.resolveEditorTransition(
            inputType = uriType,
            restarting = false,
            previousSignature = null,
            currentSignature = sig,
            currentMode = InputMode.LUANXU_17,
            previousMainMode = InputMode.LUANXU_17,
            wasAutoSwitchedForEditor = false
        )

        assertEquals(EditorInputPolicy.EditorKind.URI, transition.kind)
        assertFalse(transition.directCommitEnglish)
        assertTrue(transition.kind.forceEnglishQwerty)
        assertTrue(transition.kind.usesWebSymbolTab)
        assertNull(transition.targetMode)
        assertFalse(transition.wasAutoSwitchedForEditor)
        assertFalse(transition.isSameRestartingEditor)
    }

    @Test
    fun emailFieldStillAutoSwitchesToDirectCommitEnglish() {
        val emailType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS
        val sig = EditorInputPolicy.EditorSignature("com.example.mail", 10, emailType)

        val transition = EditorInputPolicy.resolveEditorTransition(
            inputType = emailType,
            restarting = false,
            previousSignature = null,
            currentSignature = sig,
            currentMode = InputMode.LUANXU_17,
            previousMainMode = InputMode.LUANXU_17,
            wasAutoSwitchedForEditor = false
        )

        assertEquals(EditorInputPolicy.EditorKind.EMAIL, transition.kind)
        assertTrue(transition.directCommitEnglish)
        assertTrue(transition.kind.forceEnglishQwerty)
        assertTrue(transition.kind.usesWebSymbolTab)
        assertEquals(InputMode.ENGLISH, transition.targetMode)
        assertTrue(transition.wasAutoSwitchedForEditor)
    }

    @Test
    fun manualSwitchToPinyinInUrlBarDoesNotBypassRime() {
        // In a URI/email/password editor, directCommitEnglish is true,
        // yet switching to Luanxu 17 MUST route keys through RIME rather than committing raw ASCII.
        assertFalse(
            EditorInputPolicy.shouldBypassRimeForKey(
                directCommitEnglish = true,
                currentMode = InputMode.LUANXU_17,
                isEmojiSearchActive = false
            )
        )
        // English mode in the same URI/email/password editor still direct-commits.
        assertTrue(
            EditorInputPolicy.shouldBypassRimeForKey(
                directCommitEnglish = true,
                currentMode = InputMode.ENGLISH,
                isEmojiSearchActive = false
            )
        )
        // Emoji search never bypasses RIME even in English mode.
        assertFalse(
            EditorInputPolicy.shouldBypassRimeForKey(
                directCommitEnglish = true,
                currentMode = InputMode.ENGLISH,
                isEmojiSearchActive = true
            )
        )
    }

    @Test
    fun restartingSameUrlBarPreservesCurrentModeAndUriKind() {
        val uriType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
        val sig = EditorInputPolicy.EditorSignature("com.android.chrome", 101, uriType)

        val transition = EditorInputPolicy.resolveEditorTransition(
            inputType = uriType,
            restarting = true,
            previousSignature = sig,
            currentSignature = sig,
            currentMode = InputMode.LUANXU_17,
            previousMainMode = InputMode.LUANXU_17,
            wasAutoSwitchedForEditor = false
        )

        assertTrue(transition.isSameRestartingEditor)
        assertEquals(EditorInputPolicy.EditorKind.URI, transition.kind)
        assertFalse(transition.directCommitEnglish)
        assertNull(transition.targetMode)
        assertFalse(transition.wasAutoSwitchedForEditor)
    }

    @Test
    fun restartingWithChangedInputTypeToEmailStillAutoSwitches() {
        val textType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
        val emailType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS
        val prevSig = EditorInputPolicy.EditorSignature("info.genzj.yaime", 1, textType)
        val newSig = EditorInputPolicy.EditorSignature("info.genzj.yaime", 1, emailType)

        val transition = EditorInputPolicy.resolveEditorTransition(
            inputType = emailType,
            restarting = true,
            previousSignature = prevSig,
            currentSignature = newSig,
            currentMode = InputMode.LUANXU_17,
            previousMainMode = InputMode.LUANXU_17,
            wasAutoSwitchedForEditor = false
        )

        assertFalse(transition.isSameRestartingEditor)
        assertTrue(transition.directCommitEnglish)
        assertEquals(InputMode.ENGLISH, transition.targetMode)
        assertTrue(transition.wasAutoSwitchedForEditor)
    }

    @Test
    fun enteringUrlBarFromAutoSwitchedEditorRestoresPreviousMainMode() {
        val passwordType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
        val uriType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
        val prevSig = EditorInputPolicy.EditorSignature("com.example.login", 10, passwordType)
        val newSig = EditorInputPolicy.EditorSignature("com.android.chrome", 101, uriType)

        val transition = EditorInputPolicy.resolveEditorTransition(
            inputType = uriType,
            restarting = false,
            previousSignature = prevSig,
            currentSignature = newSig,
            currentMode = InputMode.ENGLISH,
            previousMainMode = InputMode.LUANXU_17,
            wasAutoSwitchedForEditor = true
        )

        assertEquals(EditorInputPolicy.EditorKind.URI, transition.kind)
        assertFalse(transition.directCommitEnglish)
        assertEquals(InputMode.LUANXU_17, transition.targetMode)
        assertFalse(transition.wasAutoSwitchedForEditor)
    }

    @Test
    fun leavingAutoSwitchedEmailBarRestoresPreviousMainMode() {
        val emailType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS
        val textType = InputType.TYPE_CLASS_TEXT
        val prevSig = EditorInputPolicy.EditorSignature("com.example.mail", 101, emailType)
        val newSig = EditorInputPolicy.EditorSignature("com.example.notes", 202, textType)

        val transition = EditorInputPolicy.resolveEditorTransition(
            inputType = textType,
            restarting = false,
            previousSignature = prevSig,
            currentSignature = newSig,
            currentMode = InputMode.ENGLISH,
            previousMainMode = InputMode.LUANXU_17,
            wasAutoSwitchedForEditor = true
        )

        assertEquals(EditorInputPolicy.EditorKind.TEXT, transition.kind)
        assertFalse(transition.directCommitEnglish)
        assertEquals(InputMode.LUANXU_17, transition.targetMode)
        assertFalse(transition.wasAutoSwitchedForEditor)
    }

    @Test
    fun forceEnglishQwertyOverridesT9PreferenceForUriEmailAndPassword() {
        assertFalse(EditorInputPolicy.shouldUseEnglishT9(EnglishLayoutMode.T9_9, forceEnglishQwerty = true))
        assertTrue(EditorInputPolicy.shouldUseEnglishT9(EnglishLayoutMode.T9_9, forceEnglishQwerty = false))
        assertFalse(EditorInputPolicy.shouldUseEnglishT9(EnglishLayoutMode.QWERTY_26, forceEnglishQwerty = false))

        assertTrue(EditorInputPolicy.EditorKind.URI.forceEnglishQwerty)
        assertTrue(EditorInputPolicy.EditorKind.EMAIL.forceEnglishQwerty)
        assertTrue(EditorInputPolicy.EditorKind.PASSWORD.forceEnglishQwerty)
        assertFalse(EditorInputPolicy.EditorKind.TEXT.forceEnglishQwerty)
        assertFalse(EditorInputPolicy.EditorKind.NUMERIC.forceEnglishQwerty)

        assertTrue(EditorInputPolicy.shouldUseDirectCommitEnglishLayout(directCommitEnglish = true, isEmojiSearchActive = false))
        assertFalse(EditorInputPolicy.shouldUseDirectCommitEnglishLayout(directCommitEnglish = true, isEmojiSearchActive = true))
        assertFalse(EditorInputPolicy.shouldUseDirectCommitEnglishLayout(directCommitEnglish = false, isEmojiSearchActive = false))
    }

    @Test
    fun classifiesPasswordEmailUriAndNumericInputTypes() {
        assertEquals(
            EditorInputPolicy.EditorKind.PASSWORD,
            EditorInputPolicy.classifyInputType(InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD)
        )
        assertEquals(
            EditorInputPolicy.EditorKind.PASSWORD,
            EditorInputPolicy.classifyInputType(InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD)
        )
        assertEquals(
            EditorInputPolicy.EditorKind.PASSWORD,
            EditorInputPolicy.classifyInputType(InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD)
        )
        assertEquals(
            EditorInputPolicy.EditorKind.EMAIL,
            EditorInputPolicy.classifyInputType(InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS)
        )
        assertEquals(
            EditorInputPolicy.EditorKind.EMAIL,
            EditorInputPolicy.classifyInputType(InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_WEB_EMAIL_ADDRESS)
        )
        assertEquals(
            EditorInputPolicy.EditorKind.URI,
            EditorInputPolicy.classifyInputType(InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI)
        )
        assertEquals(
            EditorInputPolicy.EditorKind.NUMERIC,
            EditorInputPolicy.classifyInputType(InputType.TYPE_CLASS_NUMBER)
        )
        assertEquals(
            EditorInputPolicy.EditorKind.NUMERIC,
            EditorInputPolicy.classifyInputType(InputType.TYPE_CLASS_PHONE)
        )
        assertEquals(
            EditorInputPolicy.EditorKind.TEXT,
            EditorInputPolicy.classifyInputType(InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE)
        )
    }
}
