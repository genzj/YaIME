# Third-Party Licenses & Credits

YaIME (Yet Another IME) is licensed under the **GNU General Public License v3.0 (GPL-3.0)** (see `LICENSE`).
It incorporates, links against, or derives color palettes from the following open-source projects:

## 1. Input Engine, Wordlists & Native Libraries

1. **RIME (`librime`) & `librime-lua`** — BSD-3-Clause License
   - Upstream: https://github.com/rime/librime, https://github.com/hchunweiler/librime-lua
2. **Rime-ICE (`iDvel/rime-ice`)** — GNU General Public License v3.0 (GPL-3.0)
   - Upstream: https://github.com/iDvel/rime-ice
   - Bundled dictionaries, OpenCC configurations, Lua filters/translators, and emoji mappings.
3. **`fcitx5-android/prebuilt` Native Dependencies**
   - Upstream: https://github.com/fcitx5-android/prebuilt
   - Includes static Android builds of:
     - **OpenCC** — Apache License 2.0 (https://github.com/BYVoid/OpenCC)
     - **marisa-trie** — BSD-2-Clause / LGPL-2.1 (https://github.com/s-yata/marisa-trie)
     - **yaml-cpp** — MIT License (https://github.com/jbeder/yaml-cpp)
     - **LevelDB** — BSD-3-Clause License (https://github.com/google/leveldb)
     - **glog** — BSD-3-Clause License (https://github.com/google/glog)
     - **Boost** — Boost Software License 1.0 (https://www.boost.org/)
     - **Lua** — MIT License (https://www.lua.org/)

## 2. Android & Kotlin Runtime Libraries

4. **AndroidX Libraries** (`core-ktx`, `appcompat`, `recyclerview`) — Apache License 2.0
   - Upstream: https://developer.android.com/jetpack/androidx
5. **Material Components for Android** — Apache License 2.0
   - Upstream: https://github.com/material-components/material-components-android
6. **Kotlin Standard Library & `kotlinx.coroutines`** — Apache License 2.0
   - Upstream: https://github.com/JetBrains/kotlin, https://github.com/Kotlin/kotlinx.coroutines

## 3. Color Palette Themes

YaIME adapts the following community color palettes for its keyboard and settings themes:

7. **Solarized** — Ethan Schoonover — MIT License
   - Upstream: https://github.com/altercation/solarized
8. **Selenized** — Jan Warchoł — MIT License
   - Upstream: https://github.com/jan-warchol/selenized
9. **Gruvbox** — Pavel Pertsev (`morhetz`) — MIT License
   - Upstream: https://github.com/morhetz/gruvbox
10. **Nord** — Arctic Ice Studio — MIT License
    - Upstream: https://github.com/nordtheme/nord
11. **Catppuccin** (Latte & Mocha) — Catppuccin Org — MIT License
    - Upstream: https://github.com/catppuccin/catppuccin
12. **Tokyo Night** (Day & Night) — Enkia / Folke Lemaitre — MIT License
    - Upstream: https://github.com/enkia/tokyo-night-vscode-theme, https://github.com/folke/tokyonight.nvim
13. **Rosé Pine** (Dawn & Main) — Rosé Pine Org — MIT License
    - Upstream: https://github.com/rose-pine/rose-pine-theme
