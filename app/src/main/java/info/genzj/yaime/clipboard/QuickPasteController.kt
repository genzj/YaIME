package info.genzj.yaime.clipboard

sealed interface ClipObservationResult {
    data object Ignored : ClipObservationResult
    data object Duplicate : ClipObservationResult
    data class Accepted(val text: String, val clipTimestampMs: Long) : ClipObservationResult
}

/**
 * Pure-Kotlin state machine for Candidate Bar Quick Paste and system-clipboard deduplication.
 *
 * Lifecycle rules:
 * - Completely ignores null, blank, oversized, or sensitive ([ClipboardSystemClip.isSensitive]) clips.
 * - Deduplicates redundant OS callbacks or `onStartInputView` re-reads using `(clipTimestampMs, text)`.
 * - Arms Quick Paste on each newly accepted copy and retains it across IME hide/show cycles
 *   until the user pastes it, taps dismiss (`✕`), inputs any character, or deletes the matching entry.
 */
class QuickPasteController(
    private val rapidDuplicateWindowMs: Long = DEFAULT_RAPID_DUPLICATE_WINDOW_MS
) {
    var currentText: String? = null
        private set

    var lastObservedClipTs: Long = 0L
        private set
    var lastObservedClipText: String? = null
        private set
    private var lastObservedWallMs: Long = 0L

    fun seedObservedSignature(clipTimestampMs: Long, text: String?) {
        lastObservedClipTs = clipTimestampMs
        lastObservedClipText = text
    }

    fun onSystemClipObserved(clip: ClipboardSystemClip?, nowMs: Long): ClipObservationResult {
        if (clip == null || clip.isSensitive) return ClipObservationResult.Ignored
        if (clip.text.isBlank() || clip.text.length > ClipboardStore.MAX_ENTRY_CHARS) {
            return ClipObservationResult.Ignored
        }

        val sameText = clip.text == lastObservedClipText
        if (clip.clipTimestampMs > 0L) {
            if (sameText && clip.clipTimestampMs == lastObservedClipTs) {
                return ClipObservationResult.Duplicate
            }
        } else if (sameText && (nowMs - lastObservedWallMs) in 0L until rapidDuplicateWindowMs) {
            return ClipObservationResult.Duplicate
        }

        lastObservedClipTs = clip.clipTimestampMs
        lastObservedClipText = clip.text
        lastObservedWallMs = nowMs
        currentText = clip.text
        return ClipObservationResult.Accepted(clip.text, clip.clipTimestampMs)
    }

    fun consumeForPaste(): String? {
        val text = currentText ?: return null
        currentText = null
        return text
    }

    fun dismiss() {
        currentText = null
    }

    fun onActiveEntriesRemoved(removedTexts: Collection<String>) {
        val active = currentText ?: return
        if (removedTexts.any { it == active }) {
            currentText = null
        }
    }

    companion object {
        const val DEFAULT_RAPID_DUPLICATE_WINDOW_MS = 300L
    }
}
