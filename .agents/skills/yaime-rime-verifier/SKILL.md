---
name: yaime-rime-verifier
description: >-
  Run, maintain, lint, and troubleshoot YaIME's host-side Tier 1 RIME schema verifier
  (Meson + Ninja + C++17 + data-driven TOML cases). Use this skill whenever modifying
  rime-data/yaime-overlay/, bumping rime-data/upstream-rime-ice/, adding or updating
  RIME schema/dictionary/ranking/userdb test cases, or changing tests/rime_schema/.
---

# YaIME Host RIME Schema Verifier Skill (Tier 1)

Use this runbook to verify `yaime_luanxu17`, `yaime_en_t9`, and `yaime_en_qwerty` on the host in a few seconds—without building an Android APK or booting an emulator.

---

## 1. Structure

```text
tests/rime_schema/
├── meson.build                  # Meson + Ninja build & `rime-schema-verify` test target
├── .clang-format                # Formatting rules scoped to tests/rime_schema/
├── .clang-tidy                  # Static analysis rules scoped to tests/rime_schema/
├── src/
│   ├── main.cpp                 # CLI (--shared-dir, --user-dir, --cases, --no-full-check, --schema, --filter)
│   ├── case_types.hpp           # Strongly typed structs for the 5 record types
│   ├── case_loader.{hpp,cpp}    # Strict TOML loader (tomlplusplus); rejects unknown keys/fields
│   └── rime_runner.{hpp,cpp}    # RAII librime session wrapper & assertion executors
└── cases/
    ├── luanxu17.toml            # Core Luanxu 17, extras overlay, Issue #27 Option B, order & tie checks
    ├── luanxu17_regressions.toml# Issue #1 odd-length/BackSpace regressions & user_dict_delete lifecycle
    ├── en_t9.toml               # English 9-key T9 checks
    └── en_qwerty.toml           # English 26-key QWERTY checks (with verify_commit = true)
scripts/
├── verify_rime_schemas.py       # Thin Python orchestrator (no embedded C/C++): build -> stage -> deploy -> Pass 1 -> prune -> Pass 2
└── rime_verifier_setup.sh       # Idempotent host dependency checker/installer (--check / --install)
tests/
└── test_rime_schema_cases.py    # Host-only pytest validation of TOML schemas & orchestrator CLI (no librime needed)
```

---

## 2. Host Dependencies

Check prerequisites first:
```bash
./scripts/rime_verifier_setup.sh           # read-only check (default)
./scripts/rime_verifier_setup.sh --install # optional: runs OS package manager
```

Required: `python3`, `rime_deployer`, `meson`, `ninja`, `pkg-config`, a C++17 compiler (`g++` or `clang++`), `librime` (with Lua plugin), and `tomlplusplus`.
Optional (for editing `src/`): `clang-format`, `clang-tidy`.

---

## 3. Running Verification

```bash
# Full Tier 1 run (configures/builds build/rime-verifier automatically via Meson + Ninja):
python3 scripts/verify_rime_schemas.py

# Equivalent Meson test runner once built:
meson test -C build/rime-verifier --verbose

# Fast targeted debugging (no recompilation needed after editing *.toml):
python3 scripts/verify_rime_schemas.py --schema yaime_luanxu17 --filter ztgm
python3 scripts/verify_rime_schemas.py --cases tests/rime_schema/cases/en_qwerty.toml

# Validate TOML case files & orchestrator contract without librime:
uv run pytest tests/test_rime_schema_cases.py
```

`scripts/verify_rime_schemas.py` fails loudly with exit code `2` if `rime_deployer`, `meson`, or `ninja` is missing. Pass `--deploy-only` only when you explicitly want to test `rime_deployer --build` without live query assertions.

---

## 4. Maintaining Data-Driven Cases (`cases/*.toml`)

Add all new RIME mapping, comment, ranking, regression, and user-dict assertions to the matching `.toml` file under `tests/rime_schema/cases/`—never hardcode test cases in `src/*.cpp` and never embed C/C++ in `scripts/verify_rime_schemas.py`.

Supported top-level array-of-tables keys (strictly validated; unknown keys fail with exit code `2`):

1. **`[[candidate]]`** — candidate lookup (with optional comment, rank limit, and commit verification)
   - Required: `schema`, `keys`, `expected_text`
   - Optional: `label`, `expected_comment_substr`, `window` (default `30`), `max_rank` (`0` = must be candidate #0; if `window` is omitted, defaults to `max_rank + 1`), `verify_commit` (default `false`; selects match and checks committed text + empty remaining input), `note`
2. **`[[regression]]`** — odd-length / BackSpace segmentation guard
   - Required: `schema`, `keys`, `allowed_leading_syllables` (non-empty string array), `required_single_char`
   - Optional: `label`, `trailing_backspaces` (default `0`), `expected_top_text`, `window` (default `150`), `note`
3. **`[[order]]`** — relative ranking invariant (`expected_before` must appear before `expected_after`)
   - Required: `schema`, `keys`, `expected_before`, `expected_after`
   - Optional: `label`, `window` (default `60`), `note`
4. **`[[top_co_present]]`** — every text in `expected_texts` must appear at index `<= max_rank`
   - Required: `schema`, `keys`, `expected_texts` (non-empty string array)
   - Optional: `label`, `max_rank` (default `1`), `window` (default `max(10, max_rank + 1)`), `note`
5. **`[[user_dict_delete]]`** — creates a user phrase via sequential selections, verifies retype appearance, calls `delete_candidate()`, and confirms immediate + retype removal
   - Required: `schema`, `keys`, `select_steps` (non-empty string array), `expected_commit`
   - Optional: `label`, `retype_keys` (defaults to `keys`), `window` (default `150`), `note`

After editing any `.toml` file:
1. Run `uv run pytest tests/test_rime_schema_cases.py`.
2. Run `python3 scripts/verify_rime_schemas.py` (or targeted `--cases` / `--filter`).

---

## 5. Maintaining the C++17 Runner (`tests/rime_schema/src/`)

Only edit `src/` when adding a new assertion record type or fixing runner behavior. Whenever you modify `src/*.{hpp,cpp}` or `meson.build`, also run:

```bash
meson compile -C build/rime-verifier
clang-format --dry-run --Werror --style=file tests/rime_schema/src/*.cpp tests/rime_schema/src/*.hpp
clang-tidy -p build/rime-verifier tests/rime_schema/src/*.cpp

# Memory & UB check via ASan/UBSan:
meson setup build/rime-verifier-asan tests/rime_schema --backend=ninja -Db_sanitize=address,undefined -Doptimization=1
meson compile -C build/rime-verifier-asan
python3 scripts/verify_rime_schemas.py --no-build --verifier-bin build/rime-verifier-asan/yaime_rime_verifier
```
