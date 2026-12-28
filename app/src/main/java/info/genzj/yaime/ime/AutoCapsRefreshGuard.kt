package info.genzj.yaime.ime

/**
 * Coordinates auto-capitalization and non-mode-switching keyboard layout refreshes while a key
 * is actively pressed on the main keyboard.
 *
 * Without this guard, holding Backspace or Space across a sentence boundary (e.g., `. `, `! `,
 * `\n`, or start-of-field) triggers `refreshAutoCapsIfNeeded()` -> `refreshKeyboardLayout()` ->
 * `KeyboardView.setKeyboardLayout()`, which cancels active touches and aborts hold-to-repeat.
 */
class AutoCapsRefreshGuard {
    var isKeyPressed: Boolean = false
        private set
    var hasPendingAutoCapsRefresh: Boolean = false
        private set
    var hasPendingLayoutRefresh: Boolean = false
        private set

    fun onKeyPressedStateChanged(
        pressed: Boolean,
        onFlushAutoCaps: () -> Unit,
        onFlushLayout: () -> Unit
    ) {
        if (isKeyPressed == pressed) return
        isKeyPressed = pressed
        if (!pressed) {
            val needAutoCaps = hasPendingAutoCapsRefresh
            val needLayout = hasPendingLayoutRefresh
            hasPendingAutoCapsRefresh = false
            hasPendingLayoutRefresh = false
            if (needAutoCaps) {
                onFlushAutoCaps()
            }
            if (needLayout) {
                onFlushLayout()
            }
        }
    }

    /**
     * Returns true when auto-caps refresh may run immediately; otherwise defers it until
     * all pressed keys are released.
     */
    fun tryRunAutoCapsRefresh(): Boolean {
        if (isKeyPressed) {
            hasPendingAutoCapsRefresh = true
            return false
        }
        return true
    }

    /**
     * Returns true when a shift-driven layout rebuild (e.g. consuming single-shift during an
     * active hold-to-repeat Space) may run immediately; otherwise defers it until key release.
     */
    fun tryRunDeferredLayoutRefresh(): Boolean {
        if (isKeyPressed) {
            hasPendingLayoutRefresh = true
            return false
        }
        return true
    }

    fun reset() {
        isKeyPressed = false
        hasPendingAutoCapsRefresh = false
        hasPendingLayoutRefresh = false
    }
}
