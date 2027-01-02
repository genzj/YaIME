import com.android.build.api.variant.FilterConfiguration
import java.security.MessageDigest

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
}

fun resolveGitHeadSha(repoDir: File): String = runCatching {
    val dotGit = File(repoDir, ".git")
    val gitDir = when {
        dotGit.isDirectory -> dotGit
        dotGit.isFile -> {
            val line = dotGit.readText().trim()
            if (!line.startsWith("gitdir:")) error("Invalid .git file")
            val target = line.removePrefix("gitdir:").trim()
            val f = File(target)
            if (f.isAbsolute) f else File(repoDir, target).canonicalFile
        }
        else -> error("Missing .git metadata")
    }
    val headText = File(gitDir, "HEAD").readText().trim()
    val fullSha = if (headText.startsWith("ref:")) {
        val refName = headText.removePrefix("ref:").trim()
        val refFile = File(gitDir, refName)
        if (refFile.isFile) {
            refFile.readText().trim()
        } else {
            File(gitDir, "packed-refs").readLines()
                .map { it.trim() }
                .firstOrNull { !it.startsWith("#") && it.endsWith(" $refName") }
                ?.substringBefore(' ')
                ?: error("Unresolved ref $refName")
        }
    } else {
        headText
    }
    fullSha.take(12)
}.getOrDefault("unknown")

fun isGitWorktreeDirty(repoDir: File): Boolean = runCatching {
    val process = ProcessBuilder("git", "-C", repoDir.absolutePath, "status", "--porcelain", "--untracked-files=no")
        .redirectErrorStream(true)
        .start()
    val output = process.inputStream.bufferedReader().use { it.readText() }.trim()
    process.waitFor() == 0 && output.isNotEmpty()
}.getOrDefault(false)

fun readLockfileRef(lockFile: File): String = runCatching {
    lockFile.readLines()
        .map { it.trim() }
        .firstOrNull { !it.startsWith("#") && it.startsWith("ref=") }
        ?.substringAfter("ref=")
        ?.trim()
        ?.take(12)
        ?: "unknown"
}.getOrDefault("unknown")

fun String.escapeForBuildConfig(): String =
    replace("\\", "\\\\").replace("\"", "\\\"")

val defaultVersionName = "2.0.0"
val defaultVersionCode = 20270102

val abiVersionCodeOffsets = mapOf(
    "universal" to 0,
    "armeabi-v7a" to 1,
    "arm64-v8a" to 2,
    "x86_64" to 3,
)

val baseVersionName = (findProperty("yaimeVersionName") as String?)
    ?.trim()
    ?.takeIf { it.isNotEmpty() }
    ?: defaultVersionName
val baseVersionCode = (findProperty("yaimeVersionCode") as String?)
    ?.trim()
    ?.toIntOrNull()
    ?: defaultVersionCode
val isOfficialRelease = (findProperty("yaimeOfficialRelease") as String?)
    ?.equals("true", ignoreCase = true) == true
val enableAbiSplits = (findProperty("yaimeEnableAbiSplits") as String?)
    ?.equals("true", ignoreCase = true) == true
val targetAbi = (findProperty("yaimeTargetAbi") as String?)
    ?.trim()
    ?.takeIf { it.isNotEmpty() }
if (targetAbi != null && targetAbi !in (abiVersionCodeOffsets.keys - "universal")) {
    throw GradleException("Unsupported yaimeTargetAbi='$targetAbi'. Expected one of: armeabi-v7a, arm64-v8a, x86_64")
}
if (targetAbi != null && enableAbiSplits) {
    throw GradleException("Cannot combine yaimeTargetAbi='$targetAbi' with yaimeEnableAbiSplits=true")
}
val skipFootprintCheck = (findProperty("yaimeSkipFootprintCheck") as String?)
    ?.equals("true", ignoreCase = true) == true
val signReleaseWithDebug = (findProperty("yaimeSignReleaseWithDebug") as String?)
    ?.equals("true", ignoreCase = true) == true

val resolvedVersionCode = baseVersionCode * 10 + (targetAbi?.let { abiVersionCodeOffsets.getValue(it) } ?: 0)
val yaimePrebuiltDir = (findProperty("yaimePrebuiltDir") as String?)
    ?.trim()
    ?.takeIf { it.isNotEmpty() }
    ?: rootProject.file("third_party/fcitx5-prebuilt").absolutePath

val yaimeGitShaShort = resolveGitHeadSha(rootProject.projectDir)
val yaimeGitDirty = !isOfficialRelease && isGitWorktreeDirty(rootProject.projectDir)
val yaimeGitShaDisplay = if (yaimeGitDirty) "${yaimeGitShaShort}-dirty" else yaimeGitShaShort
val computedVersionName = if (isOfficialRelease) {
    baseVersionName
} else {
    val dirtySuffix = if (yaimeGitDirty) ".dirty" else ""
    "${baseVersionName}-local+${yaimeGitShaShort.take(7)}$dirtySuffix"
}

val librimePrebuiltSha = (findProperty("yaimeLibrimeSourceRef") as String?)
    ?.trim()
    ?.takeIf { it.isNotEmpty() }
    ?: readLockfileRef(rootProject.file("third_party/fcitx5-prebuilt.lock"))
val rimeIceSha = resolveGitHeadSha(rootProject.file("rime-data/upstream-rime-ice"))

val rimeAssetsDir = layout.buildDirectory.dir("generated/rime-assets")
val legalAssetsDir = layout.buildDirectory.dir("generated/legal-assets")

val prepareRimeAssets by tasks.registering {
    val upstreamDir = rootProject.layout.projectDirectory.dir("rime-data/upstream-rime-ice")
    val overlayDir = rootProject.layout.projectDirectory.dir("rime-data/yaime-overlay")
    val outDir = rimeAssetsDir

    inputs.dir(upstreamDir)
    inputs.dir(overlayDir)
    outputs.dir(outDir)

    doLast {
        val targetRimeDir = outDir.get().dir("rime").asFile
        targetRimeDir.deleteRecursively()
        targetRimeDir.mkdirs()

        val upstreamRoot = upstreamDir.asFile
        if (!upstreamRoot.exists() || !File(upstreamRoot, "default.yaml").exists()) {
            throw GradleException(
                "Missing rime-data/upstream-rime-ice submodule contents. Run: git submodule update --init --depth 1"
            )
        }

        // Copy only runtime files needed from upstream rime-ice (never modifies upstream)
        val upstreamDirs = listOf("cn_dicts", "en_dicts", "opencc", "lua")
        val upstreamFiles = listOf(
            "default.yaml",
            "rime_ice.dict.yaml",
            "melt_eng.dict.yaml",
            "symbols_v.yaml",
            "custom_phrase.txt"
        )

        upstreamDirs.forEach { rel ->
            val src = File(upstreamRoot, rel)
            if (src.exists()) {
                src.copyRecursively(File(targetRimeDir, rel), overwrite = true)
            }
        }
        // Exclude bulk/optional upstream Chinese dicts and double-pinyin cn_en tables not used by YaIME
        val excludedUpstreamFiles = listOf(
            "cn_dicts/tencent.dict.yaml",
            "cn_dicts/41448.dict.yaml",
            "en_dicts/cn_en_abc.txt",
            "en_dicts/cn_en_double_pinyin.txt",
            "en_dicts/cn_en_flypy.txt",
            "en_dicts/cn_en_jiajia.txt",
            "en_dicts/cn_en_mspy.txt",
            "en_dicts/cn_en_sogou.txt",
            "en_dicts/cn_en_ziguang.txt"
        )
        excludedUpstreamFiles.forEach { rel ->
            File(targetRimeDir, rel).delete()
        }
        upstreamFiles.forEach { rel ->
            val src = File(upstreamRoot, rel)
            if (src.exists()) {
                src.copyTo(File(targetRimeDir, rel), overwrite = true)
            }
        }

        // Apply YaIME overlay on top (zero conflict with upstream files)
        overlayDir.asFile.copyRecursively(targetRimeDir, overwrite = true)

        // Copy upstream Rime-ICE emoji mapping table (read-only) for the Emoji picker & bilingual search
        val targetEmojiDir = outDir.get().dir("emoji").asFile
        targetEmojiDir.deleteRecursively()
        targetEmojiDir.mkdirs()
        val upstreamEmojiMap = File(upstreamRoot, "others/emoji-map.txt")
        if (upstreamEmojiMap.exists()) {
            upstreamEmojiMap.copyTo(File(targetEmojiDir, "emoji-map.txt"), overwrite = true)
        }

        // Generate deterministic SHA-256 manifest + file list for atomic on-device asset extraction
        val files = targetRimeDir.walkTopDown()
            .filter { it.isFile }
            .sortedBy { it.relativeTo(targetRimeDir).invariantSeparatorsPath }
            .toList()

        val digest = MessageDigest.getInstance("SHA-256")
        val manifestLines = mutableListOf<String>()
        files.forEach { file ->
            val relPath = file.relativeTo(targetRimeDir).invariantSeparatorsPath
            val bytes = file.readBytes()
            digest.update(relPath.toByteArray(Charsets.UTF_8))
            digest.update(0)
            digest.update(bytes)
            manifestLines.add(relPath)
        }
        val hash = digest.digest().joinToString("") { "%02x".format(it) }
        val upstreamSha = resolveGitHeadSha(upstreamRoot)

        File(targetRimeDir, "rime_version.txt").writeText("$hash\n$upstreamSha\n")
        File(targetRimeDir, "rime_files.txt").writeText(manifestLines.joinToString("\n") + "\n")
    }
}

val prepareLegalAssets by tasks.registering {
    val rootLicense = rootProject.layout.projectDirectory.file("LICENSE")
    val thirdPartyLicenses = rootProject.layout.projectDirectory.file("THIRD_PARTY_LICENSES.md")
    val outDir = legalAssetsDir

    inputs.file(rootLicense)
    inputs.file(thirdPartyLicenses)
    outputs.dir(outDir)

    doLast {
        val targetLegalDir = outDir.get().dir("legal").asFile
        targetLegalDir.deleteRecursively()
        targetLegalDir.mkdirs()

        rootLicense.asFile.copyTo(File(targetLegalDir, "LICENSE"), overwrite = true)
        thirdPartyLicenses.asFile.copyTo(File(targetLegalDir, "THIRD_PARTY_LICENSES.md"), overwrite = true)
    }
}

android {
    namespace = "info.genzj.yaime"
    compileSdk = 36
    ndkVersion = "28.0.13004108"

    defaultConfig {
        applicationId = "info.genzj.yaime"
        minSdk = 26
        targetSdk = 35
        versionCode = resolvedVersionCode
        versionName = computedVersionName

        buildConfigField("boolean", "IS_OFFICIAL_RELEASE", isOfficialRelease.toString())
        buildConfigField("String", "BASE_VERSION_NAME", "\"${baseVersionName.escapeForBuildConfig()}\"")
        buildConfigField("String", "YAIME_GIT_SHA", "\"${yaimeGitShaDisplay.escapeForBuildConfig()}\"")
        buildConfigField("String", "LIBRIME_PREBUILT_SHA", "\"${librimePrebuiltSha.escapeForBuildConfig()}\"")
        buildConfigField("String", "RIME_ICE_SHA", "\"${rimeIceSha.escapeForBuildConfig()}\"")

        if (!enableAbiSplits) {
            ndk {
                if (targetAbi != null) {
                    abiFilters += listOf(targetAbi)
                } else {
                    abiFilters += listOf("arm64-v8a", "armeabi-v7a", "x86_64")
                }
            }
        }

        externalNativeBuild {
            cmake {
                cppFlags += listOf("-std=c++17", "-fexceptions", "-frtti")
                arguments += listOf(
                    "-DANDROID_STL=c++_shared",
                    "-DYAIME_PREBUILT_DIR=$yaimePrebuiltDir",
                    "-DYAIME_DISTRIBUTION_VERSION=$computedVersionName"
                )
            }
        }
    }

    if (enableAbiSplits) {
        splits {
            abi {
                isEnable = true
                reset()
                include("arm64-v8a", "armeabi-v7a", "x86_64")
                isUniversalApk = true
            }
        }
    }

    buildFeatures {
        buildConfig = true
    }

    dependenciesInfo {
        includeInApk = false
        includeInBundle = false
    }

    signingConfigs {
        val keystorePath = System.getenv("YAIME_KEYSTORE_FILE")
        if (!keystorePath.isNullOrBlank() && file(keystorePath).exists()) {
            create("release") {
                storeFile = file(keystorePath)
                storePassword = System.getenv("YAIME_KEYSTORE_PASSWORD") ?: ""
                keyAlias = System.getenv("YAIME_KEY_ALIAS") ?: ""
                keyPassword = System.getenv("YAIME_KEY_PASSWORD") ?: ""
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            val releaseSigningConfig = signingConfigs.findByName("release")
                ?: if (signReleaseWithDebug) signingConfigs.getByName("debug") else null
            signingConfig = releaseSigningConfig
            ndk {
                debugSymbolLevel = "SYMBOL_TABLE"
            }
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    externalNativeBuild {
        cmake {
            path = file("src/main/cpp/CMakeLists.txt")
            version = "3.22.1"
        }
    }

    sourceSets {
        getByName("main") {
            assets.srcDir(rimeAssetsDir)
            assets.srcDir(legalAssetsDir)
        }
    }

    packaging {
        jniLibs {
            useLegacyPackaging = false
        }
    }
}

androidComponents {
    onVariants { variant ->
        if (enableAbiSplits) {
            variant.outputs.forEach { output ->
                val abiFilter = output.filters.find {
                    it.filterType == FilterConfiguration.FilterType.ABI
                }?.identifier
                val offset = abiVersionCodeOffsets[abiFilter ?: "universal"] ?: 0
                output.versionCode.set(baseVersionCode * 10 + offset)
            }
        }
    }
}

tasks.named("preBuild") {
    dependsOn(prepareRimeAssets, prepareLegalAssets)
}

val verifyReleaseApkSize by tasks.registering(Exec::class) {
    group = "verification"
    description = "Verify release APK size delta against scripts/release/footprint-baseline.json (aborts if >= 5 MiB)."
    val scriptFile = rootProject.file("scripts/release/check_footprint.py")
    val baselineFile = rootProject.file("scripts/release/footprint-baseline.json")
    val apkOutDir = layout.buildDirectory.dir("outputs/apk/release")

    onlyIf {
        !skipFootprintCheck && tasks.findByName("assembleRelease")?.state?.failure == null
    }

    workingDir = rootProject.projectDir
    doFirst {
        commandLine(
            "python3",
            scriptFile.absolutePath,
            "--mode", "build",
            "--baseline", baselineFile.absolutePath,
            "--apk-dir", apkOutDir.get().asFile.absolutePath
        )
    }
}

val verifyReleaseBundleSize by tasks.registering(Exec::class) {
    group = "verification"
    description = "Verify release AAB size delta against scripts/release/footprint-baseline.json (aborts if >= 5 MiB)."
    val scriptFile = rootProject.file("scripts/release/check_footprint.py")
    val baselineFile = rootProject.file("scripts/release/footprint-baseline.json")
    val aabFile = layout.buildDirectory.file("outputs/bundle/release/app-release.aab")

    onlyIf {
        !skipFootprintCheck && tasks.findByName("bundleRelease")?.state?.failure == null
    }

    workingDir = rootProject.projectDir
    doFirst {
        commandLine(
            "python3",
            scriptFile.absolutePath,
            "--mode", "build",
            "--baseline", baselineFile.absolutePath,
            "--aab", aabFile.get().asFile.absolutePath
        )
    }
}

tasks.matching { it.name == "assembleRelease" }.configureEach {
    finalizedBy(verifyReleaseApkSize)
}

tasks.matching { it.name == "bundleRelease" }.configureEach {
    finalizedBy(verifyReleaseBundleSize)
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.appcompat)
    implementation(libs.google.material)
    implementation(libs.androidx.recyclerview)
    implementation(libs.kotlinx.coroutines.android)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
}
