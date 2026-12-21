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
        if (!upstreamRoot.exists()) {
            throw GradleException("Missing rime-data/upstream-rime-ice. Run ./scripts/update_rime_ice.sh first.")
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
        val lockFile = rootProject.file("rime-data/rime-ice.lock")
        val upstreamSha = runCatching {
            if (lockFile.exists()) {
                lockFile.readText().trim().take(12)
            } else {
                val headText = File(upstreamRoot, ".git/HEAD").readText().trim()
                if (headText.startsWith("ref:")) {
                    val refPath = headText.removePrefix("ref:").trim()
                    File(upstreamRoot, ".git/$refPath").readText().trim().take(12)
                } else {
                    headText.take(12)
                }
            }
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
