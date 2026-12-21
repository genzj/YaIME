package info.genzj.yaime.settings

data class LicenseCreditItem(
    val id: String,
    val name: String,
    val author: String,
    val license: String,
    val url: String,
    val description: String,
    val themeId: String? = null
)

/**
 * Structured single source of truth for in-app Open-Source Licenses & Credits UI.
 * Verbatim license texts are also bundled from root `LICENSE` and `THIRD_PARTY_LICENSES.md`.
 */
object LicensesCatalog {

    val APP_LICENSE = LicenseCreditItem(
        id = "yaime",
        name = "YaIME (Yet Another IME)",
        author = "YaIME Contributors",
        license = "GPL-3.0",
        url = "https://github.com/genzj/YaIME",
        description = "本应用源代码及随附词库组合分发遵循 GNU 通用公共许可证第 3 版（GPL-3.0）。"
    )

    val LIBRARIES_AND_DATA: List<LicenseCreditItem> = listOf(
        LicenseCreditItem(
            id = "librime",
            name = "RIME (librime & librime-lua)",
            author = "RIME Community & hchunweiler",
            license = "BSD-3-Clause",
            url = "https://github.com/rime/librime",
            description = "核心输入法引擎与 Lua 脚本扩展运行时"
        ),
        LicenseCreditItem(
            id = "rime_ice",
            name = "Rime-ICE (雾凇拼音)",
            author = "iDvel",
            license = "GPL-3.0",
            url = "https://github.com/iDvel/rime-ice",
            description = "内置中英文词库、OpenCC 配置、Lua 滤镜及 Emoji 映射表"
        ),
        LicenseCreditItem(
            id = "fcitx5_prebuilt",
            name = "fcitx5-android/prebuilt",
            author = "fcitx5-android Contributors",
            license = "Apache-2.0 / BSD / MIT / BSL-1.0",
            url = "https://github.com/fcitx5-android/prebuilt",
            description = "Android 静态预编译依赖：OpenCC、marisa-trie、yaml-cpp、LevelDB、glog、Boost、Lua"
        ),
        LicenseCreditItem(
            id = "androidx_material",
            name = "AndroidX & Material Components",
            author = "Google / Android Open Source Project",
            license = "Apache-2.0",
            url = "https://developer.android.com/jetpack/androidx",
            description = "Android 原生基础库与 Material 3 组件"
        ),
        LicenseCreditItem(
            id = "kotlin",
            name = "Kotlin & kotlinx.coroutines",
            author = "JetBrains",
            license = "Apache-2.0",
            url = "https://github.com/JetBrains/kotlin",
            description = "Kotlin 标准库与异步协程运行时"
        )
    )

    val PALETTE_THEMES: List<LicenseCreditItem> = listOf(
        LicenseCreditItem(
            id = "theme_solarized",
            name = "Solarized",
            author = "Ethan Schoonover",
            license = "MIT",
            url = "https://github.com/altercation/solarized",
            description = "Light / Dark 经典护眼配色方案",
            themeId = "solarized"
        ),
        LicenseCreditItem(
            id = "theme_selenized",
            name = "Selenized",
            author = "Jan Warchoł",
            license = "MIT",
            url = "https://github.com/jan-warchol/selenized",
            description = "Light / Dark 感知均衡配色方案",
            themeId = "selenized"
        ),
        LicenseCreditItem(
            id = "theme_gruvbox",
            name = "Gruvbox",
            author = "Pavel Pertsev (morhetz)",
            license = "MIT",
            url = "https://github.com/morhetz/gruvbox",
            description = "Light / Dark 复古暖棕终端配色方案",
            themeId = "gruvbox"
        ),
        LicenseCreditItem(
            id = "theme_nord",
            name = "Nord",
            author = "Arctic Ice Studio",
            license = "MIT",
            url = "https://github.com/nordtheme/nord",
            description = "Snow Storm / Polar Night 极地配色方案",
            themeId = "nord"
        ),
        LicenseCreditItem(
            id = "theme_catppuccin",
            name = "Catppuccin",
            author = "Catppuccin Org",
            license = "MIT",
            url = "https://github.com/catppuccin/catppuccin",
            description = "Latte / Mocha 柔和粉彩配色方案",
            themeId = "catppuccin"
        ),
        LicenseCreditItem(
            id = "theme_tokyo_night",
            name = "Tokyo Night",
            author = "Enkia & Folke Lemaitre",
            license = "MIT",
            url = "https://github.com/enkia/tokyo-night-vscode-theme",
            description = "Day / Night 东京霓虹配色方案",
            themeId = "tokyo_night"
        ),
        LicenseCreditItem(
            id = "theme_rose_pine",
            name = "Rosé Pine",
            author = "Rosé Pine Org",
            license = "MIT",
            url = "https://github.com/rose-pine/rose-pine-theme",
            description = "Dawn / Main 玫瑰松木配色方案",
            themeId = "rose_pine"
        )
    )
}
