package info.genzj.yaime.rime

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class RimeAssetManagerTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun pruneRemovesRawDictsAndPreservesRuntimeAssetsWhenBuilt() {
        val shared = tempFolder.newFolder("shared")
        val user = tempFolder.newFolder("user")
        val buildDir = File(user, "build").apply { mkdirs() }
        File(buildDir, "rime_ice.table.bin").writeBytes(byteArrayOf(1, 2, 3))
        File(buildDir, "melt_eng.table.bin").writeBytes(byteArrayOf(4, 5))
        File(buildDir, "yaime_luanxu17.schema.yaml").writeText("schema: {}")
        File(buildDir, "yaime_pinyin26.schema.yaml").writeText("schema: {}")
        File(buildDir, "yaime_pinyin26.prism.bin").writeBytes(byteArrayOf(7, 8, 9))

        val cnDict = File(shared, "cn_dicts/base.dict.yaml").apply { parentFile?.mkdirs(); writeText("x") }
        val enDict = File(shared, "en_dicts/en.dict.yaml").apply { parentFile?.mkdirs(); writeText("y") }
        val cnEnStableDb = File(shared, "en_dicts/cn_en.txt").apply { writeText("T恤\tTxu\n") }
        val rootRimeDict = File(shared, "rime_ice.dict.yaml").apply { writeText("z") }
        val rootExtrasDict = File(shared, "yaime_extras.dict.yaml").apply { writeText("w") }
        val rootMeltDict = File(shared, "melt_eng.dict.yaml").apply { writeText("m") }

        val stamp = File(shared, ".yaime_version").apply { writeText("abc") }
        val schema = File(shared, "yaime_luanxu17.schema.yaml").apply { writeText("s") }
        val customPhrase = File(shared, "custom_phrase.txt").apply { writeText("c") }
        val luaFile = File(shared, "lua/long_word_filter.lua").apply { parentFile?.mkdirs(); writeText("l") }
        val defaultYaml = File(shared, "default.yaml").apply { writeText("d") }
        val symbolsYaml = File(shared, "symbols_v.yaml").apply { writeText("sym") }

        val removed = RimeAssetManager.pruneDeployedDictionarySourcesInternal(shared, user)

        assertTrue(removed)
        assertFalse(cnDict.parentFile!!.exists())
        assertFalse(enDict.exists())
        assertTrue(cnEnStableDb.exists())
        assertFalse(rootRimeDict.exists())
        assertFalse(rootExtrasDict.exists())
        assertFalse(rootMeltDict.exists())

        assertTrue(stamp.exists())
        assertTrue(schema.exists())
        assertTrue(customPhrase.exists())
        assertTrue(luaFile.exists())
        assertTrue(defaultYaml.exists())
        assertTrue(symbolsYaml.exists())

        // Idempotent second call
        assertFalse(RimeAssetManager.pruneDeployedDictionarySourcesInternal(shared, user))
    }

    @Test
    fun pruneDoesNothingWhenBuildArtifactsMissing() {
        val shared = tempFolder.newFolder("shared")
        val user = tempFolder.newFolder("user")
        val cnDict = File(shared, "cn_dicts/base.dict.yaml").apply { parentFile?.mkdirs(); writeText("x") }
        val rootDict = File(shared, "rime_ice.dict.yaml").apply { writeText("z") }

        val removed = RimeAssetManager.pruneDeployedDictionarySourcesInternal(shared, user)

        assertFalse(removed)
        assertTrue(cnDict.exists())
        assertTrue(rootDict.exists())
    }
}
