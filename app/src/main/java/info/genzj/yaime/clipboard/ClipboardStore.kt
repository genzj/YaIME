package info.genzj.yaime.clipboard

/**
 * Pure-Kotlin clipboard manager state machine & lossless versioned serializer.
 *
 * Invariants:
 * - Active clipboard holds at most [MAX_ACTIVE_ITEMS] (30) entries, ordered newest-first.
 * - Inserting into Active (from copy/cut or unpin) deduplicates by exact content match,
 *   bumping the matching item to the top with the new timestamp; if already at capacity and
 *   content is new, the oldest item is evicted.
 * - Pinned clipboard has no upper cap and is ordered by pinned timestamp descending.
 * - Moving a Pinned item back to Active treats it as brand new (using the unpin timestamp)
 *   regardless of its original capture or pin timestamp.
 * - TTL cleanup purges Active entries strictly older than `ttlDays * DAY_MS` and never touches Pinned.
 */
class ClipboardStore(
    private val maxActiveItems: Int = MAX_ACTIVE_ITEMS
) {
    private val active = ArrayList<ClipboardEntry>()
    private val pinned = ArrayList<ClipboardEntry>()
    private var nextIdSeq: Long = 1L

    var lastObservedClipTs: Long = 0L
        private set
    var lastObservedClipText: String? = null
        private set

    fun snapshot(): ClipboardSnapshot = ClipboardSnapshot(
        active = active.toList(),
        pinned = pinned.toList()
    )

    fun setLastObservedSignature(clipTimestampMs: Long, text: String?) {
        lastObservedClipTs = clipTimestampMs
        lastObservedClipText = text
    }

    /**
     * Adds or promotes [text] in the Active clipboard using [nowMs].
     * Returns the inserted/promoted entry, or null if [text] is blank or exceeds [MAX_ENTRY_CHARS].
     */
    fun addToActive(text: String, nowMs: Long): ClipboardEntry? {
        if (text.isBlank() || text.length > MAX_ENTRY_CHARS) return null

        val existingIdx = active.indexOfFirst { it.text == text }
        val entryId = if (existingIdx >= 0) {
            active.removeAt(existingIdx).id
        } else {
            allocateId()
        }

        val entry = ClipboardEntry(id = entryId, text = text, timestampMs = nowMs)
        active.add(0, entry)
        active.sortByDescending { it.timestampMs }
        while (active.size > maxActiveItems) {
            active.removeAt(active.lastIndex)
        }
        return entry
    }

    /**
     * Moves an Active entry identified by [id] into Pinned with pinned timestamp [nowMs].
     * Deduplicates exact content already in Pinned so duplicates do not accumulate.
     */
    fun pinActiveItem(id: String, nowMs: Long): ClipboardEntry? {
        val idx = active.indexOfFirst { it.id == id }
        if (idx < 0) return null
        val removed = active.removeAt(idx)

        val existingPinnedIdx = pinned.indexOfFirst { it.text == removed.text }
        val pinnedId = if (existingPinnedIdx >= 0) {
            pinned.removeAt(existingPinnedIdx).id
        } else {
            removed.id
        }

        val entry = ClipboardEntry(id = pinnedId, text = removed.text, timestampMs = nowMs)
        pinned.add(0, entry)
        pinned.sortByDescending { it.timestampMs }
        return entry
    }

    /**
     * Directly inserts an entry into Pinned (used for deterministic testing/seeding).
     */
    fun addToPinned(text: String, pinnedAtMs: Long): ClipboardEntry? {
        if (text.isBlank() || text.length > MAX_ENTRY_CHARS) return null
        val existingIdx = pinned.indexOfFirst { it.text == text }
        val id = if (existingIdx >= 0) {
            pinned.removeAt(existingIdx).id
        } else {
            allocateId()
        }
        val entry = ClipboardEntry(id = id, text = text, timestampMs = pinnedAtMs)
        pinned.add(0, entry)
        pinned.sortByDescending { it.timestampMs }
        return entry
    }

    /**
     * Moves a Pinned entry identified by [id] back to Active, stamped with [nowMs] as newest
     * regardless of its original capture or pin time.
     */
    fun unpinItem(id: String, nowMs: Long): ClipboardEntry? {
        val idx = pinned.indexOfFirst { it.id == id }
        if (idx < 0) return null
        val removed = pinned.removeAt(idx)
        return addToActive(removed.text, nowMs)
    }

    /**
     * Deletes an Active entry by [id]. Returns the deleted entry or null if not found.
     */
    fun deleteActiveItem(id: String): ClipboardEntry? {
        val idx = active.indexOfFirst { it.id == id }
        if (idx < 0) return null
        return active.removeAt(idx)
    }

    /**
     * Clears all Active clipboard entries without touching Pinned entries or the last-observed
     * system clipboard signature (so the cleared clip is not immediately re-imported).
     */
    fun clearActive(): List<ClipboardEntry> {
        if (active.isEmpty()) return emptyList()
        val removed = active.toList()
        active.clear()
        return removed
    }

    /**
     * Purges Active entries strictly older than [ttlDays] days (`nowMs - timestampMs > ttlDays * DAY_MS`).
     * Pinned entries are never touched. Returns the list of removed entries.
     */
    fun purgeExpiredActive(ttlDays: Int, nowMs: Long): List<ClipboardEntry> {
        val safeDays = ttlDays.coerceAtLeast(1)
        val cutoffMs = nowMs - safeDays.toLong() * DAY_MS
        val removed = ArrayList<ClipboardEntry>()
        val iter = active.iterator()
        while (iter.hasNext()) {
            val item = iter.next()
            if (item.timestampMs < cutoffMs) {
                removed.add(item)
                iter.remove()
            }
        }
        return removed
    }

    fun clearAll() {
        active.clear()
        pinned.clear()
        nextIdSeq = 1L
        lastObservedClipTs = 0L
        lastObservedClipText = null
    }

    /**
     * Lossless length-prefixed UTF-16 text encoding so multi-line text, tabs, quotes,
     * backslashes, CJK, and surrogate-pair emojis round-trip identically without Android org.json stubs.
     */
    fun serialize(): String {
        val sb = StringBuilder(512)
        sb.append(FORMAT_HEADER).append('\n')
        sb.append("N\t").append(nextIdSeq).append('\n')
        val lastText = lastObservedClipText
        if (lastText != null) {
            sb.append("L\t").append(lastObservedClipTs).append('\t').append(lastText.length).append('\n')
            sb.append(lastText).append('\n')
        }
        for (item in active) {
            sb.append("A\t").append(item.id).append('\t').append(item.timestampMs).append('\t')
                .append(item.text.length).append('\n')
            sb.append(item.text).append('\n')
        }
        for (item in pinned) {
            sb.append("P\t").append(item.id).append('\t').append(item.timestampMs).append('\t')
                .append(item.text.length).append('\n')
            sb.append(item.text).append('\n')
        }
        return sb.toString()
    }

    fun loadSerialized(raw: String?) {
        clearAll()
        if (raw.isNullOrEmpty()) return

        var pos = 0
        val len = raw.length

        fun readLine(): String? {
            if (pos >= len) return null
            val nl = raw.indexOf('\n', pos)
            return if (nl < 0) {
                val s = raw.substring(pos)
                pos = len
                s
            } else {
                val s = raw.substring(pos, nl)
                pos = nl + 1
                s
            }
        }

        val header = readLine() ?: return
        if (header != FORMAT_HEADER) return

        var maxSeenId = 0L
        while (pos < len) {
            val line = readLine() ?: break
            if (line.isEmpty()) continue
            val parts = line.split('\t')
            when (parts.firstOrNull()) {
                "N" -> {
                    val seq = parts.getOrNull(1)?.toLongOrNull()
                    if (seq != null && seq > nextIdSeq) nextIdSeq = seq
                }
                "L" -> {
                    if (parts.size != 3) break
                    val ts = parts[1].toLongOrNull() ?: break
                    val charLen = parts[2].toIntOrNull() ?: break
                    if (charLen < 0 || pos + charLen > len) break
                    val text = raw.substring(pos, pos + charLen)
                    pos += charLen
                    if (pos < len && raw[pos] == '\n') pos += 1
                    lastObservedClipTs = ts
                    lastObservedClipText = text
                }
                "A", "P" -> {
                    if (parts.size != 4) break
                    val kind = parts[0]
                    val id = parts[1]
                    val ts = parts[2].toLongOrNull() ?: break
                    val charLen = parts[3].toIntOrNull() ?: break
                    if (charLen < 0 || pos + charLen > len) break
                    val text = raw.substring(pos, pos + charLen)
                    pos += charLen
                    if (pos < len && raw[pos] == '\n') pos += 1
                    if (id.isNotEmpty() && text.isNotBlank() && text.length <= MAX_ENTRY_CHARS) {
                        val numericId = id.removePrefix("c").toLongOrNull()
                        if (numericId != null && numericId > maxSeenId) maxSeenId = numericId
                        val entry = ClipboardEntry(id = id, text = text, timestampMs = ts)
                        if (kind == "A") active.add(entry) else pinned.add(entry)
                    }
                }
                else -> break
            }
        }

        active.sortByDescending { it.timestampMs }
        while (active.size > maxActiveItems) {
            active.removeAt(active.lastIndex)
        }
        pinned.sortByDescending { it.timestampMs }
        if (nextIdSeq <= maxSeenId) {
            nextIdSeq = maxSeenId + 1L
        }
    }

    private fun allocateId(): String {
        val id = "c${nextIdSeq}"
        nextIdSeq += 1L
        return id
    }

    companion object {
        const val MAX_ACTIVE_ITEMS = 30
        const val MAX_ENTRY_CHARS = 65_536
        const val DAY_MS = 86_400_000L
        private const val FORMAT_HEADER = "YAIME_CLIP_V1"

        /**
         * Collapses whitespace/newlines for clean single-line display in the Quick Paste bar.
         */
        fun formatQuickPastePreview(text: String): String {
            return text.trim().replace(Regex("[\\r\\n\\t]+"), " ").replace(Regex(" {2,}"), " ")
        }

        /**
         * Formats entry text for compact 2-line preview cards in the Clipboard panel.
         */
        fun formatCardPreview(text: String): String {
            return text.trim().replace("\r\n", "\n").replace('\r', '\n')
        }
    }
}
