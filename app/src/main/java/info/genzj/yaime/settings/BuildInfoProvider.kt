package info.genzj.yaime.settings

import android.content.Context
import android.os.Build
import android.os.Process
import info.genzj.yaime.BuildConfig
import info.genzj.yaime.rime.RimeAssetManager
import java.io.File
import java.io.InputStream
import java.security.MessageDigest
import java.util.zip.ZipFile

data class AppBuildInfo(
    val versionName: String,
    val versionCode: Int,
    val isOfficialRelease: Boolean,
    val isDebugBuild: Boolean,
    val yaimeGitSha: String,
    val librimePrebuiltSha: String,
    val rimeIceSha: String,
    val rimeAssetsSha256: String,
    val nativeLibAbi: String,
    val nativeLibSha256: String?
) {
    fun buildBadgeLabel(): String = when {
        isOfficialRelease && !isDebugBuild -> "Release"
        isDebugBuild -> "Debug · 本地构建"
        else -> "本地构建"
    }

    fun headlineVersion(): String = "YaIME $versionName ($versionCode)"

    fun shortDigest(full: String?, length: Int = 12): String {
        if (full.isNullOrBlank() || full == "unknown") return "unknown"
        return if (full.length > length) "${full.take(length)}…" else full
    }

    fun formatSettingsDetails(): String {
        val nativeDigest = nativeLibSha256?.let { shortDigest(it, 16) } ?: "计算中…"
        val assetsDigest = shortDigest(rimeAssetsSha256, 12)
        return buildString {
            append("源码提交 (Git)：").append(yaimeGitSha).append('\n')
            append("RIME 预编译库：").append(librimePrebuiltSha).append('\n')
            append("libyaime_rime.so (").append(nativeLibAbi).append(")：").append(nativeDigest).append('\n')
            append("雾凇词库 (Rime-ICE)：").append(rimeIceSha).append('\n')
            append("RIME 资源摘要：").append(assetsDigest)
        }
    }

    fun formatClipboardReport(): String {
        return buildString {
            append("App: YaIME ").append(versionName).append(" (code ").append(versionCode).append(")\n")
            append("Build Type: ").append(buildBadgeLabel()).append('\n')
            append("YaIME Git SHA: ").append(yaimeGitSha).append('\n')
            append("fcitx5-prebuilt SHA: ").append(librimePrebuiltSha).append('\n')
            append("libyaime_rime.so ABI: ").append(nativeLibAbi).append('\n')
            append("libyaime_rime.so SHA-256: ").append(nativeLibSha256 ?: "unavailable").append('\n')
            append("Rime-ICE SHA: ").append(rimeIceSha).append('\n')
            append("Rime Assets SHA-256: ").append(rimeAssetsSha256)
        }
    }
}

object BuildInfoProvider {

    private const val NATIVE_LIB_FILENAME = "libyaime_rime.so"

    fun createStaticInfo(context: Context): AppBuildInfo {
        val assetManager = RimeAssetManager(context)
        val rimeIceRev = assetManager.readBundledRimeIceRevision().takeIf { it != "unknown" }
            ?: BuildConfig.RIME_ICE_SHA
        val rimeAssetsHash = assetManager.readBundledRimeAssetsHash()
        return AppBuildInfo(
            versionName = BuildConfig.VERSION_NAME,
            versionCode = BuildConfig.VERSION_CODE,
            isOfficialRelease = BuildConfig.IS_OFFICIAL_RELEASE,
            isDebugBuild = BuildConfig.DEBUG,
            yaimeGitSha = BuildConfig.YAIME_GIT_SHA,
            librimePrebuiltSha = BuildConfig.LIBRIME_PREBUILT_SHA,
            rimeIceSha = rimeIceRev,
            rimeAssetsSha256 = rimeAssetsHash,
            nativeLibAbi = preferredProcessAbi(),
            nativeLibSha256 = null
        )
    }

    /**
     * Resolves the SHA-256 digest of the installed native RIME JNI binary (`libyaime_rime.so`).
     * Supports both extracted native libraries and uncompressed APK-mapped libraries
     * (`useLegacyPackaging = false`, including Play App Bundle splits).
     * Must be called off the main thread.
     */
    fun resolveNativeLibInfo(context: Context): Pair<String, String?> {
        val appInfo = context.applicationInfo
        val primaryAbi = preferredProcessAbi()

        // 1. Direct extracted library path (when extractNativeLibs=true or legacy install)
        val extractedLib = appInfo.nativeLibraryDir?.let { File(it, NATIVE_LIB_FILENAME) }
        if (extractedLib != null && extractedLib.isFile && extractedLib.canRead()) {
            val digest = runCatching {
                extractedLib.inputStream().use { computeSha256Hex(it) }
            }.getOrNull()
            if (digest != null) {
                val abiFromDir = inferAbiFromNativeDir(extractedLib.parentFile?.name) ?: primaryAbi
                return abiFromDir to digest
            }
        }

        // 2. Uncompressed native library stored directly inside base.apk or split APKs
        val apkPaths = buildList {
            appInfo.splitSourceDirs?.forEach { add(it) }
            appInfo.sourceDir?.let { add(it) }
        }
        val candidateAbis = buildCandidateAbis(primaryAbi)
        for (apkPath in apkPaths) {
            val found = runCatching {
                ZipFile(apkPath).use { zip ->
                    candidateAbis.firstNotNullOfOrNull { abi ->
                        val entry = zip.getEntry("lib/$abi/$NATIVE_LIB_FILENAME") ?: return@firstNotNullOfOrNull null
                        val sha = zip.getInputStream(entry).use { computeSha256Hex(it) }
                        abi to sha
                    }
                }
            }.getOrNull()
            if (found != null) return found
        }

        return primaryAbi to null
    }

    fun computeSha256Hex(input: InputStream): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(16 * 1024)
        while (true) {
            val read = input.read(buffer)
            if (read <= 0) break
            digest.update(buffer, 0, read)
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    private fun preferredProcessAbi(): String {
        val is64 = Process.is64Bit()
        val abis = if (is64) Build.SUPPORTED_64_BIT_ABIS else Build.SUPPORTED_32_BIT_ABIS
        return abis.firstOrNull()
            ?: Build.SUPPORTED_ABIS.firstOrNull()
            ?: "unknown"
    }

    private fun buildCandidateAbis(primaryAbi: String): List<String> {
        val ordered = LinkedHashSet<String>()
        if (primaryAbi != "unknown") ordered.add(primaryAbi)
        val processAbis = if (Process.is64Bit()) Build.SUPPORTED_64_BIT_ABIS else Build.SUPPORTED_32_BIT_ABIS
        ordered.addAll(processAbis)
        ordered.addAll(Build.SUPPORTED_ABIS)
        return ordered.toList()
    }

    private fun inferAbiFromNativeDir(dirName: String?): String? = when (dirName) {
        "arm64" -> "arm64-v8a"
        "arm" -> "armeabi-v7a"
        "x86_64" -> "x86_64"
        "x86" -> "x86"
        else -> null
    }
}
