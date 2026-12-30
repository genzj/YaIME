package info.genzj.yaime.rime

import android.content.Context
import java.io.File

data class RimeDirectories(
    val sharedDir: File,
    val userDir: File,
    val logDir: File,
    val assetsUpdated: Boolean,
    val rimeIceRevision: String
)

/**
 * Extracts bundled Rime-ICE + YaIME overlay assets into app-internal storage.
 * Uses a SHA-256 stamp (rime_version.txt) generated at build time so assets are
 * only re-extracted and re-deployed when upstream rime-ice or overlays change,
 * preserving user frequency databases in [userDir].
 */
class RimeAssetManager(private val context: Context) {

    fun ensureExtracted(forceExtract: Boolean = false): RimeDirectories {
        val baseDir = File(context.filesDir, "rime")
        val sharedDir = File(baseDir, "shared")
        val userDir = File(baseDir, "user")
        val logDir = File(baseDir, "logs")

        sharedDir.mkdirs()
        userDir.mkdirs()
        logDir.mkdirs()

        val assetVersionRaw = readAssetText("rime/rime_version.txt") ?: "dev\nunknown"
        val versionLines = assetVersionRaw.lines().filter { it.isNotBlank() }
        val expectedHash = versionLines.getOrElse(0) { "dev" }
        val upstreamRev = versionLines.getOrElse(1) { "unknown" }

        val installedStamp = File(sharedDir, ".yaime_version")
        val allBuilt = REQUIRED_BUILD_ARTIFACTS.all { File(userDir, it).isFile }
        val needsExtract = forceExtract ||
            !installedStamp.exists() ||
            installedStamp.readText().trim() != expectedHash ||
            !allBuilt

        if (needsExtract) {
            // Clear stale shared data cleanly while keeping user/ userdb intact
            sharedDir.deleteRecursively()
            sharedDir.mkdirs()

            val fileListText = readAssetText("rime/rime_files.txt").orEmpty()
            val files = fileListText.lines().map { it.trim() }.filter { it.isNotEmpty() }
            for (relPath in files) {
                copyAssetFile("rime/$relPath", File(sharedDir, relPath))
            }

            // Ensure default.custom.yaml also resides in userDir so Rime deployer picks up YaIME's schema_list
            val overlayDefault = File(sharedDir, "default.custom.yaml")
            if (overlayDefault.exists()) {
                overlayDefault.copyTo(File(userDir, "default.custom.yaml"), overwrite = true)
            }

            installedStamp.writeText(expectedHash)
        }

        return RimeDirectories(
            sharedDir = sharedDir,
            userDir = userDir,
            logDir = logDir,
            assetsUpdated = needsExtract,
            rimeIceRevision = upstreamRev
        )
    }

    /**
     * Deletes raw dictionary source files from [sharedDir] once RIME has compiled them into
     * `user/build/`. Runtime lookup uses the compiled `.bin` tables exclusively; if a redeploy
     * is ever requested, [ensureExtracted] re-extracts the raw sources from APK assets.
     */
    fun pruneDeployedDictionarySources(sharedDir: File, userDir: File): Boolean =
        pruneDeployedDictionarySourcesInternal(sharedDir, userDir)

    fun readBundledRimeIceRevision(): String {
        val assetVersionRaw = readAssetText("rime/rime_version.txt") ?: return "unknown"
        return assetVersionRaw.lines().filter { it.isNotBlank() }.getOrElse(1) { "unknown" }
    }

    fun readBundledRimeAssetsHash(): String {
        val assetVersionRaw = readAssetText("rime/rime_version.txt") ?: return "unknown"
        return assetVersionRaw.lines().filter { it.isNotBlank() }.getOrElse(0) { "unknown" }
    }

    private fun readAssetText(assetPath: String): String? {
        return runCatching {
            context.assets.open(assetPath).bufferedReader(Charsets.UTF_8).use { it.readText() }
        }.getOrNull()
    }

    private fun copyAssetFile(assetPath: String, destFile: File) {
        destFile.parentFile?.mkdirs()
        context.assets.open(assetPath).use { input ->
            destFile.outputStream().use { output ->
                input.copyTo(output)
            }
        }
    }

    companion object {
        private val REQUIRED_BUILD_ARTIFACTS = listOf(
            "build/rime_ice.table.bin",
            "build/melt_eng.table.bin",
            "build/yaime_luanxu17.schema.yaml",
            "build/yaime_pinyin26.schema.yaml",
            "build/yaime_pinyin26.prism.bin"
        )

        internal fun pruneDeployedDictionarySourcesInternal(sharedDir: File, userDir: File): Boolean {
            if (!sharedDir.isDirectory) return false
            val allBuilt = REQUIRED_BUILD_ARTIFACTS.all { rel ->
                val f = File(userDir, rel)
                f.isFile && f.length() > 0L
            }
            if (!allBuilt) return false

            var removedAny = false
            val cnDir = File(sharedDir, "cn_dicts")
            if (cnDir.exists() && cnDir.deleteRecursively()) {
                removedAny = true
            }
            // Preserve runtime en_dicts/cn_en.txt (stabledb for yaime_pinyin26) while removing raw dict sources
            val enDir = File(sharedDir, "en_dicts")
            if (enDir.isDirectory) {
                enDir.listFiles()
                    ?.filter { it.isFile && (it.name.endsWith(".dict.yaml") || it.name != "cn_en.txt") }
                    ?.forEach { file ->
                        if (file.delete()) {
                            removedAny = true
                        }
                    }
                if (enDir.listFiles()?.isEmpty() == true) {
                    enDir.delete()
                }
            }
            sharedDir.listFiles()
                ?.filter { it.isFile && it.name.endsWith(".dict.yaml") }
                ?.forEach { file ->
                    if (file.delete()) {
                        removedAny = true
                    }
                }
            return removedAny
        }
    }
}
