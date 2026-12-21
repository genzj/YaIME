import java.security.MessageDigest

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
}

val rimeAssetsDir = layout.buildDirectory.dir("generated/rime-assets")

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
        val upstreamSha = runCatching {
            val dotGit = File(upstreamRoot, ".git")
            val gitDir = when {
                dotGit.isDirectory -> dotGit
                dotGit.isFile -> {
                    val line = dotGit.readText().trim()
                    if (!line.startsWith("gitdir:")) error("Invalid .git file")
                    val target = line.removePrefix("gitdir:").trim()
                    val f = File(target)
                    if (f.isAbsolute) f else File(upstreamRoot, target).canonicalFile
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

        File(targetRimeDir, "rime_version.txt").writeText("$hash\n$upstreamSha\n")
        File(targetRimeDir, "rime_files.txt").writeText(manifestLines.joinToString("\n") + "\n")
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
        versionCode = 1
        versionName = "0.1.0"

        ndk {
            abiFilters += listOf("arm64-v8a", "armeabi-v7a", "x86_64")
        }

        externalNativeBuild {
            cmake {
                cppFlags += listOf("-std=c++17", "-fexceptions", "-frtti")
                arguments += listOf(
                    "-DANDROID_STL=c++_shared",
                    "-DYAIME_PREBUILT_DIR=${rootProject.file("third_party/fcitx5-prebuilt").absolutePath}"
                )
            }
        }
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
            signingConfig = signingConfigs.findByName("release") ?: signingConfigs.getByName("debug")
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
        }
    }

    packaging {
        jniLibs {
            useLegacyPackaging = false
        }
    }
}

tasks.named("preBuild") {
    dependsOn(prepareRimeAssets)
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
