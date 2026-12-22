package info.genzj.yaime.clipboard

import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import java.io.File

/**
 * Atomic file-backed persistence wrapper around [ClipboardStore] plus Android [ClipboardManager]
 * extraction with strict sensitive-content filtering.
 */
class ClipboardRepository(context: Context) {

    private val appContext = context.applicationContext
    private val storeFile = File(appContext.filesDir, STORE_FILE_NAME)
    private val store = ClipboardStore()
    private var lastLoadedModMs: Long = -1L
    private var lastLoadedLength: Long = -1L

    init {
        reload()
    }

    @Synchronized
    fun reload() {
        if (storeFile.isFile) {
            val raw = runCatching { storeFile.readText(Charsets.UTF_8) }.getOrNull()
            store.loadSerialized(raw)
            lastLoadedModMs = storeFile.lastModified()
            lastLoadedLength = storeFile.length()
        } else {
            store.clearAll()
            lastLoadedModMs = -1L
            lastLoadedLength = -1L
        }
    }

    @Synchronized
    fun snapshot(): ClipboardSnapshot {
        reloadIfExternallyModifiedLocked()
        return store.snapshot()
    }

    @Synchronized
    fun lastObservedSignature(): Pair<Long, String?> {
        reloadIfExternallyModifiedLocked()
        return store.lastObservedClipTs to store.lastObservedClipText
    }

    @Synchronized
    fun recordCopy(text: String, nowMs: Long, clipTimestampMs: Long = 0L): ClipboardEntry? {
        reloadIfExternallyModifiedLocked()
        val entry = store.addToActive(text, nowMs) ?: return null
        store.setLastObservedSignature(clipTimestampMs, text)
        persistLocked()
        return entry
    }

    @Synchronized
    fun pinActiveItem(id: String, nowMs: Long): ClipboardEntry? {
        reloadIfExternallyModifiedLocked()
        val pinned = store.pinActiveItem(id, nowMs) ?: return null
        persistLocked()
        return pinned
    }

    @Synchronized
    fun unpinItem(id: String, nowMs: Long): ClipboardEntry? {
        reloadIfExternallyModifiedLocked()
        val moved = store.unpinItem(id, nowMs) ?: return null
        persistLocked()
        return moved
    }

    @Synchronized
    fun deleteActiveItem(id: String): ClipboardEntry? {
        reloadIfExternallyModifiedLocked()
        val removed = store.deleteActiveItem(id) ?: return null
        persistLocked()
        return removed
    }

    @Synchronized
    fun clearActive(): List<ClipboardEntry> {
        reloadIfExternallyModifiedLocked()
        val removed = store.clearActive()
        if (removed.isNotEmpty()) {
            persistLocked()
        }
        return removed
    }

    @Synchronized
    fun purgeExpiredActive(ttlDays: Int, nowMs: Long): List<ClipboardEntry> {
        reloadIfExternallyModifiedLocked()
        val removed = store.purgeExpiredActive(ttlDays, nowMs)
        if (removed.isNotEmpty()) {
            persistLocked()
        }
        return removed
    }

    @Synchronized
    fun seedActiveItem(text: String, timestampMs: Long): ClipboardEntry? {
        reloadIfExternallyModifiedLocked()
        val entry = store.addToActive(text, timestampMs) ?: return null
        persistLocked()
        return entry
    }

    @Synchronized
    fun seedPinnedItem(text: String, pinnedAtMs: Long): ClipboardEntry? {
        reloadIfExternallyModifiedLocked()
        val entry = store.addToPinned(text, pinnedAtMs) ?: return null
        persistLocked()
        return entry
    }

    @Synchronized
    fun clearAll() {
        store.clearAll()
        if (storeFile.exists()) {
            runCatching { storeFile.delete() }
        }
        lastLoadedModMs = -1L
        lastLoadedLength = -1L
    }

    /**
     * Reads the current system clipboard entry safely.
     * Returns null if clipboard is empty, inaccessible, or contains only non-text (URI/Intent) data.
     * Marks [ClipboardSystemClip.isSensitive] = true when `EXTRA_IS_SENSITIVE` is set.
     */
    fun readSystemClip(clipboardManager: ClipboardManager?): ClipboardSystemClip? {
        val cm = clipboardManager ?: return null
        val clip = runCatching { cm.primaryClip }.getOrNull() ?: return null
        return extractSystemClip(appContext, clip)
    }

    private fun reloadIfExternallyModifiedLocked() {
        if (!storeFile.isFile) {
            if (lastLoadedModMs != -1L) {
                store.clearAll()
                lastLoadedModMs = -1L
                lastLoadedLength = -1L
            }
            return
        }
        val mod = storeFile.lastModified()
        val len = storeFile.length()
        if (mod != lastLoadedModMs || len != lastLoadedLength) {
            val raw = runCatching { storeFile.readText(Charsets.UTF_8) }.getOrNull()
            store.loadSerialized(raw)
            lastLoadedModMs = mod
            lastLoadedLength = len
        }
    }

    private fun persistLocked() {
        val serialized = store.serialize()
        val tmp = File(storeFile.parentFile, "$STORE_FILE_NAME.tmp")
        runCatching {
            tmp.writeText(serialized, Charsets.UTF_8)
            if (!tmp.renameTo(storeFile)) {
                storeFile.writeText(serialized, Charsets.UTF_8)
                tmp.delete()
            }
            lastLoadedModMs = storeFile.lastModified()
            lastLoadedLength = storeFile.length()
        }
    }

    companion object {
        private const val STORE_FILE_NAME = "yaime_clipboard_v1.dat"
        private const val LEGACY_EXTRA_IS_SENSITIVE = "android.content.extra.IS_SENSITIVE"

        fun isClipSensitive(description: ClipDescription?): Boolean {
            val extras = description?.extras ?: return false
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                if (extras.getBoolean(ClipDescription.EXTRA_IS_SENSITIVE, false)) return true
            }
            return extras.getBoolean(LEGACY_EXTRA_IS_SENSITIVE, false)
        }

        fun extractSystemClip(context: Context, clip: ClipData): ClipboardSystemClip? {
            if (clip.itemCount <= 0) return null
            val description = clip.description
            val sensitive = isClipSensitive(description)
            val timestamp = description?.timestamp ?: 0L
            if (sensitive) {
                return ClipboardSystemClip(text = "", clipTimestampMs = timestamp, isSensitive = true)
            }

            val item = clip.getItemAt(0) ?: return null
            val text = when {
                item.text != null -> item.text.toString()
                item.htmlText != null -> runCatching { item.coerceToText(context)?.toString() }.getOrNull()
                else -> null
            } ?: return null

            return ClipboardSystemClip(
                text = text,
                clipTimestampMs = timestamp,
                isSensitive = false
            )
        }
    }
}
