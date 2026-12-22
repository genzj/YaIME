package info.genzj.yaime.clipboard

/**
 * A single persisted clipboard item stored in either the Active (活动) or Pinned (固定) list.
 *
 * - For Active entries, [timestampMs] records the latest capture, duplicate-bump, or unpin time.
 * - For Pinned entries, [timestampMs] records the time the entry was moved into Pinned.
 */
data class ClipboardEntry(
    val id: String,
    val text: String,
    val timestampMs: Long
)

enum class ClipboardTab {
    ACTIVE,
    PINNED
}

data class ClipboardSnapshot(
    val active: List<ClipboardEntry> = emptyList(),
    val pinned: List<ClipboardEntry> = emptyList()
)

/**
 * Platform-independent representation of a system clipboard snapshot so observation,
 * sensitive-content filtering, and deduplication remain 100% JVM unit-testable.
 */
data class ClipboardSystemClip(
    val text: String,
    val clipTimestampMs: Long,
    val isSensitive: Boolean = false
)
