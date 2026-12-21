package info.genzj.yaime.keyboard.emoji

import android.content.Context
import android.content.SharedPreferences

/**
 * Pure-Kotlin tracker for the Top-N (10) most frequently used emojis.
 * Ranks used emojis by usage count descending, breaking ties by most recent use,
 * and pads with curated universal defaults when fewer than [topCount] distinct emojis have been used.
 */
class EmojiFrequencyTracker(
    private val defaults: List<String> = DEFAULT_FREQUENT_EMOJIS,
    private val topCount: Int = TOP_COUNT
) {
    data class UsageStat(val count: Int, val lastUsedSeq: Long)

    private val stats = LinkedHashMap<String, UsageStat>()
    private var seqCounter: Long = 0L

    fun recordUsage(emoji: String) {
        if (emoji.isBlank()) return
        seqCounter += 1L
        val prev = stats[emoji]
        stats[emoji] = UsageStat(count = (prev?.count ?: 0) + 1, lastUsedSeq = seqCounter)
    }

    fun getTopEmojis(): List<String> {
        val rankedUsed = stats.entries
            .sortedWith(
                compareByDescending<Map.Entry<String, UsageStat>> { it.value.count }
                    .thenByDescending { it.value.lastUsedSeq }
            )
            .map { it.key }

        val result = ArrayList<String>(topCount)
        val seen = HashSet<String>(topCount * 2)
        for (e in rankedUsed) {
            if (result.size >= topCount) break
            if (seen.add(e)) result.add(e)
        }
        for (d in defaults) {
            if (result.size >= topCount) break
            if (seen.add(d)) result.add(d)
        }
        return result
    }

    fun frequencyMap(): Map<String, Int> = stats.mapValues { it.value.count }

    fun serialize(): String {
        val sb = StringBuilder()
        sb.append(seqCounter).append('\n')
        for ((emoji, st) in stats) {
            sb.append(emoji).append('\t').append(st.count).append('\t').append(st.lastUsedSeq).append('\n')
        }
        return sb.toString()
    }

    fun loadSerialized(raw: String?) {
        stats.clear()
        seqCounter = 0L
        if (raw.isNullOrBlank()) return
        val lines = raw.lineSequence().iterator()
        if (!lines.hasNext()) return
        seqCounter = lines.next().trim().toLongOrNull() ?: 0L
        var maxSeq = seqCounter
        while (lines.hasNext()) {
            val line = lines.next()
            if (line.isEmpty()) continue
            val parts = line.split('\t')
            if (parts.size != 3) continue
            val emoji = parts[0]
            val count = parts[1].toIntOrNull() ?: continue
            val seq = parts[2].toLongOrNull() ?: continue
            if (emoji.isNotEmpty() && count > 0) {
                stats[emoji] = UsageStat(count, seq)
                if (seq > maxSeq) maxSeq = seq
            }
        }
        seqCounter = maxSeq
    }

    fun clear() {
        stats.clear()
        seqCounter = 0L
    }

    companion object {
        const val TOP_COUNT = 10
        val DEFAULT_FREQUENT_EMOJIS: List<String> = listOf(
            "😂", "❤️", "👍", "😊", "😭", "🙏", "🔥", "🎉", "😍", "🤔"
        )
    }
}

/**
 * SharedPreferences-backed persistence wrapper for [EmojiFrequencyTracker].
 */
class EmojiFrequencyStore(context: Context) {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val tracker = EmojiFrequencyTracker()

    init {
        reload()
    }

    @Synchronized
    fun reload() {
        tracker.loadSerialized(prefs.getString(KEY_FREQ_DATA, null))
    }

    @Synchronized
    fun recordUsage(emoji: String): List<String> {
        tracker.recordUsage(emoji)
        prefs.edit().putString(KEY_FREQ_DATA, tracker.serialize()).apply()
        return tracker.getTopEmojis()
    }

    @Synchronized
    fun getTopEmojis(): List<String> = tracker.getTopEmojis()

    @Synchronized
    fun frequencyMap(): Map<String, Int> = tracker.frequencyMap()

    @Synchronized
    fun clear() {
        tracker.clear()
        prefs.edit().remove(KEY_FREQ_DATA).apply()
    }

    companion object {
        private const val PREFS_NAME = "yaime_emoji_freq"
        private const val KEY_FREQ_DATA = "freq_v1"
    }
}
