package info.genzj.yaime.ime

import android.text.InputType
import info.genzj.yaime.keyboard.model.EnglishLayoutMode
import info.genzj.yaime.keyboard.model.InputMode

/**
 * Pure-Kotlin editor classification and input-mode routing policy.
 *
 * Keeps editor-specific auto-switching (URI/email/password/numeric) and RIME direct-commit
 * rules decoupled from Android Views so they can be verified deterministically on the JVM.
 */
object EditorInputPolicy {

    enum class EditorKind {
        TEXT,
        NUMERIC,
        PASSWORD,
        EMAIL,
        URI;

        val prefersDirectCommitEnglish: Boolean
            get() = this == PASSWORD || this == EMAIL

        val forceEnglishQwerty: Boolean
            get() = this == PASSWORD || this == EMAIL || this == URI

        val usesWebSymbolTab: Boolean
            get() = this == URI || this == EMAIL
    }

    data class EditorSignature(
        val packageName: String?,
        val fieldId: Int,
        val inputType: Int
    )

    data class EditorModeTransition(
        val kind: EditorKind,
        val directCommitEnglish: Boolean,
        val targetMode: InputMode?,
        val wasAutoSwitchedForEditor: Boolean,
        val isSameRestartingEditor: Boolean
    )

    fun classifyInputType(inputType: Int): EditorKind {
        val inputClass = inputType and InputType.TYPE_MASK_CLASS
        val variation = inputType and InputType.TYPE_MASK_VARIATION

        val isNumeric = inputClass == InputType.TYPE_CLASS_NUMBER ||
            inputClass == InputType.TYPE_CLASS_PHONE ||
            inputClass == InputType.TYPE_CLASS_DATETIME
        if (isNumeric) return EditorKind.NUMERIC

        if (inputClass == InputType.TYPE_CLASS_TEXT) {
            val isPassword = variation == InputType.TYPE_TEXT_VARIATION_PASSWORD ||
                variation == InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD ||
                variation == InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD
            if (isPassword) return EditorKind.PASSWORD

            val isEmail = variation == InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS ||
                variation == InputType.TYPE_TEXT_VARIATION_WEB_EMAIL_ADDRESS
            if (isEmail) return EditorKind.EMAIL

            if (variation == InputType.TYPE_TEXT_VARIATION_URI) return EditorKind.URI
        }

        return EditorKind.TEXT
    }

    fun resolveEditorTransition(
        inputType: Int,
        restarting: Boolean,
        previousSignature: EditorSignature?,
        currentSignature: EditorSignature,
        currentMode: InputMode,
        previousMainMode: InputMode,
        wasAutoSwitchedForEditor: Boolean
    ): EditorModeTransition {
        val kind = classifyInputType(inputType)
        val directCommitEnglish = kind.prefersDirectCommitEnglish
        val isSameRestartingEditor = restarting && previousSignature == currentSignature
        if (isSameRestartingEditor) {
            return EditorModeTransition(
                kind = kind,
                directCommitEnglish = directCommitEnglish,
                targetMode = null,
                wasAutoSwitchedForEditor = wasAutoSwitchedForEditor,
                isSameRestartingEditor = true
            )
        }

        return when (kind) {
            EditorKind.NUMERIC -> EditorModeTransition(
                kind = kind,
                directCommitEnglish = false,
                targetMode = InputMode.NUMPAD_9,
                wasAutoSwitchedForEditor = true,
                isSameRestartingEditor = false
            )
            EditorKind.PASSWORD, EditorKind.EMAIL -> EditorModeTransition(
                kind = kind,
                directCommitEnglish = true,
                targetMode = InputMode.ENGLISH,
                wasAutoSwitchedForEditor = true,
                isSameRestartingEditor = false
            )
            EditorKind.TEXT, EditorKind.URI -> {
                val shouldRestore = wasAutoSwitchedForEditor ||
                    currentMode == InputMode.NUMPAD_9 ||
                    currentMode == InputMode.SYMBOLS ||
                    currentMode == InputMode.CLIPBOARD
                EditorModeTransition(
                    kind = kind,
                    directCommitEnglish = false,
                    targetMode = if (shouldRestore) previousMainMode else null,
                    wasAutoSwitchedForEditor = false,
                    isSameRestartingEditor = false
                )
            }
        }
    }

    /**
     * Direct-commit bypass only applies to English typing in URI/email/password editors.
     * When the user manually switches to Pinyin (e.g. Luanxu 17) in a URL address bar,
     * RIME must remain active so Pinyin keys compose Chinese instead of committing raw ASCII codes.
     */
    fun shouldBypassRimeForKey(
        directCommitEnglish: Boolean,
        currentMode: InputMode,
        isEmojiSearchActive: Boolean
    ): Boolean {
        return directCommitEnglish && !isEmojiSearchActive && currentMode == InputMode.ENGLISH
    }

    fun shouldUseDirectCommitEnglishLayout(
        directCommitEnglish: Boolean,
        isEmojiSearchActive: Boolean
    ): Boolean {
        return directCommitEnglish && !isEmojiSearchActive
    }

    fun shouldUseEnglishT9(
        preferredEnglishMode: EnglishLayoutMode,
        forceEnglishQwerty: Boolean
    ): Boolean {
        return preferredEnglishMode == EnglishLayoutMode.T9_9 && !forceEnglishQwerty
    }
}
