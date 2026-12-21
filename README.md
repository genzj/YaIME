# YaIME (Yet Another IME)

A modern, lightweight, native Android multi-layout input method application powered by **RIME (`librime` + `librime-lua`)** and the **Rime-ICE (`iDvel/rime-ice`)** word library. Ships with **Baidu Luanxu 17 Pinyin (百度乱序17拼音)** as its first Chinese layout alongside English (26-key & 9-key T9), Numpad, and Symbol panels, with a layout-agnostic brand and architecture built to expand to additional layouts.

## Built-In Layouts & Features

- **Chinese Input — Baidu Luanxu 17 Pinyin (`yaime_luanxu17`)**
  - Two selectable grid styles in Settings: **6-Column Uniform Grid** and **Split 3+3 Grid with Center Punctuation Column**.
  - Dual-layer real pinyin hints: toggleable finals hints on keys (e.g. `a ia ua`) and decoded real pinyin in the composing bar (`zhong guo`, `h/p`, `q/~`).
- **English Input**
  - **26-Key QWERTY** (`yaime_en_qwerty`) or **9-Key T9 Predictive** (`yaime_en_t9`), configurable in Settings.
  - Direct-commit bypass for password, URI, and email fields.
- **9-Key Numpad (`123`) & More Punctuation Panel (`符`)**
  - Categorized punctuation/symbol sets (`常用`, `中文`, `英文`, `数学`, `括号`, `特殊`) with smart paired-bracket cursor placement.
- **Gestures & Haptics**
  - Click/tap to input, slide up/down for quick numbers & punctuation, long-press + slide & release for additional letters/symbols, multi-touch rollover, and natural Android `VibrationEffect` haptic feedback.
- **Live Drag-and-Drop Keyboard Height**
  - Adjust portrait/landscape height live with magnetic default detent and a one-tap **Reset** button (both in Settings Preview and inline from the IME toolbar).

## Architecture & Reproducible Upstream Dependencies

Upstream dependencies are kept strictly separate from YaIME's own code and pinned to exact commits so builds are reproducible:

- `rime-data/upstream-rime-ice/` — Immutable upstream `iDvel/rime-ice` tracked as a **Git submodule** (pinned directly in Git).
- `rime-data/yaime-overlay/` — YaIME's own schema overlays (`default.custom.yaml`, `yaime_luanxu17.schema.yaml`, `yaime_en_t9.schema.yaml`, `yaime_en_qwerty.schema.yaml`).
- `third_party/fcitx5-prebuilt/` — Prebuilt Android static `librime` + `librime-lua` + dependencies sparse-fetched via `./scripts/fetch_librime_prebuilt.sh` from the exact commit pinned in `third_party/fcitx5-prebuilt.lock`.

### Building & Testing (Reproducible Setup)

```bash
git submodule update --init --depth 1   # Checkout exact pinned iDvel/rime-ice submodule
./scripts/fetch_librime_prebuilt.sh     # Fetch exact locked prebuilt librime (third_party/fcitx5-prebuilt.lock)
./gradlew testDebugUnitTest             # Run JVM unit tests
./gradlew assembleDebug                 # Build app/build/outputs/apk/debug/app-debug.apk
```

### Explicitly Bumping Upstream Dependencies

```bash
# Bump iDvel/rime-ice submodule to latest upstream and validate YaIME schemas on host:
./scripts/update_rime_ice.sh
git add rime-data/upstream-rime-ice && git commit

# Bump prebuilt librime: update ref= in third_party/fcitx5-prebuilt.lock, then:
./scripts/fetch_librime_prebuilt.sh
./gradlew assembleDebug assembleRelease
```

### AVD Automated E2E & Visual-Loopback Testing

YaIME includes a KVM-accelerated Android 15 (API 35 x86_64) AVD test environment and a project-level agent skill at [.agents/skills/yaime-avd-e2e/SKILL.md](.agents/skills/yaime-avd-e2e/SKILL.md):

```bash
./scripts/avd_setup.sh                                # One-time AVD provisioning (yaime_api35)
./scripts/avd_session.sh start                        # Start headless AVD from clean-base snapshot
python3 tests/e2e/run_e2e.py --scenario all           # Run E2E scenarios & capture PNG checkpoints
./scripts/avd_session.sh stop                         # Stop AVD cleanly
```

## Releases, Verification & License

- **License**: GNU General Public License v3.0 ([LICENSE](LICENSE)) — see [THIRD_PARTY_LICENSES.md](THIRD_PARTY_LICENSES.md) (also viewable inside **YaIME Settings → 开源许可与致谢**) for bundled libraries, wordlists, and color palette credits.
- **Release Procedure (Maintainers)**: [docs/release/RELEASE_PROCEDURE.md](docs/release/RELEASE_PROCEDURE.md)
- **Verifying Official Releases (Post-Quantum ML-DSA & SLSA)**: [docs/release/VERIFYING_RELEASES.md](docs/release/VERIFYING_RELEASES.md)
- **Local Release Testing (Contributors)**: [docs/release/LOCAL_RELEASE_TESTING.md](docs/release/LOCAL_RELEASE_TESTING.md)
