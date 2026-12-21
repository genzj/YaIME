package info.genzj.yaime.keyboard.emoji

import android.content.Context
import android.graphics.Paint
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Loads, caches, filters (for system font glyph support), and searches the bundled Rime-ICE emoji catalog,
 * paired with persistent Top-10 most frequently used emoji tracking.
 */
class EmojiRepository(context: Context) {

    private val appContext = context.applicationContext
    private val frequencyStore = EmojiFrequencyStore(appContext)

    @Volatile
    private var allEntries: List<EmojiEntry> = emptyList()

    @Volatile
    private var byCategory: Map<EmojiCategory, List<EmojiEntry>> = emptyMap()

    @Volatile
    private var searchEngine: EmojiSearchEngine = EmojiSearchEngine(emptyList())

    @Volatile
    var isLoaded: Boolean = false
        private set

    suspend fun ensureLoaded() {
        if (isLoaded) return
        withContext(Dispatchers.IO) {
            loadSynchronously()
        }
    }

    @Synchronized
    fun loadSynchronously() {
        if (isLoaded) return
        val rawEntries = runCatching {
            appContext.assets.open(ASSET_PATH).use { stream ->
                EmojiCatalogParser.parse(stream)
            }
        }.onFailure { t ->
            Log.e(TAG, "Failed to load bundled Rime-ICE emoji catalog ($ASSET_PATH)", t)
        }.getOrDefault(emptyList())

        val filtered = filterRenderableEntries(rawEntries)
        val grouped = LinkedHashMap<EmojiCategory, MutableList<EmojiEntry>>()
        grouped[EmojiCategory.ALL] = filtered.toMutableList()
        for (cat in EmojiCategory.entries) {
            if (cat != EmojiCategory.ALL) grouped[cat] = ArrayList()
        }
        for (entry in filtered) {
            grouped[entry.category]?.add(entry)
        }

        allEntries = filtered
        byCategory = grouped
        searchEngine = EmojiSearchEngine(filtered)
        isLoaded = true
        Log.i(TAG, "Loaded ${filtered.size} renderable emojis from Rime-ICE (raw=${rawEntries.size})")
    }

    fun reloadFrequencies() {
        frequencyStore.reload()
    }

    fun getTopFrequentEmojis(): List<String> = frequencyStore.getTopEmojis()

    fun recordEmojiUsed(emoji: String): List<String> = frequencyStore.recordUsage(emoji)

    fun getEntriesForCategory(category: EmojiCategory): List<EmojiEntry> {
        if (!isLoaded) loadSynchronously()
        return byCategory[category] ?: emptyList()
    }

    fun search(query: String, liveCandidates: List<String> = emptyList()): List<EmojiEntry> {
        if (!isLoaded) loadSynchronously()
        return searchEngine.search(
            query = query,
            liveCandidates = liveCandidates,
            frequencyCounts = frequencyStore.frequencyMap()
        )
    }

    private fun filterRenderableEntries(entries: List<EmojiEntry>): List<EmojiEntry> {
        if (entries.isEmpty()) return emptyList()
        val paint = Paint()
        val supported = entries.filter { entry ->
            val e = entry.emoji
            paint.hasGlyph(e) || (e.contains('\uFE0F') && paint.hasGlyph(e.replace("\uFE0F", "")))
        }
        return if (supported.isNotEmpty()) supported else entries
    }

    companion object {
        private const val TAG = "YaIME-EmojiRepo"
        private const val ASSET_PATH = "emoji/emoji-map.txt"
    }
}
