# Local Release Build & Signing Guide (Contributors)

Production release keys are never stored in this repository. Contributors have two clean ways to test minified release builds locally without risking accidental key commits (all local key files under `.local-signing/` and `*.p12`/`*.jks`/`*.keystore` are gitignored).

---

## Option 1: Fast Minified Release Test (No Key Setup)

To test R8/ProGuard shrinking and release runtime behavior immediately using the standard Android debug keystore:

```bash
./gradlew assembleRelease -PyaimeSignReleaseWithDebug=true
```

> By default, `./gradlew assembleRelease` produces an **unsigned** APK (`signingConfig = null`) so CI can never accidentally ship a debug-signed release. Passing `-PyaimeSignReleaseWithDebug=true` is an explicit local opt-in.

---

## Option 2: Self-Signed Local Release Keys (Full Signing & v3.2 PQC Test)

Generate throwaway self-signed dev keys into the gitignored `.local-signing/` directory:

```bash
./scripts/release/generate_keys_offline.sh --dev
```

This creates `.local-signing/env.sh` (`chmod 600`) with both Gradle and post-build `apksigner` environment variables.

### A. Gradle Inline Release Signing
```bash
source .local-signing/env.sh
./gradlew assembleRelease
```

### B. Full Post-Build APK Signature Scheme v3.2 (Hybrid ML-DSA-65) & AAB Signing
Requires JDK 24+ (for `apksigner` ML-DSA-65), Android Build-Tools `37.0.0+`, and OpenSSL 3.5+:

```bash
# Build unsigned 4-ABI split APKs + multi-ABI AAB
./gradlew bundleRelease
./gradlew assembleRelease -PyaimeEnableAbiSplits=true

# Sign and verify with your local dev keyset
source .local-signing/env.sh
./scripts/release/sign_apk_v32.sh \
  app/build/outputs/apk/release/app-universal-release-unsigned.apk \
  /tmp/yaime-dev-universal.apk

./scripts/release/sign_aab_upload.sh \
  app/build/outputs/bundle/release/app-release.aab \
  /tmp/yaime-dev-upload.aab

./scripts/release/verify_release_artifacts.sh \
  --apk /tmp/yaime-dev-universal.apk \
  --aab /tmp/yaime-dev-upload.aab
```

> **Note on Local Build Version Format:** Local builds automatically stamp `versionName` as `<version>-local+<gitSha>[.dirty]` (e.g., `0.1.0-local+cabbd9d`) and display a **本地构建** badge in **YaIME Settings → 关于与开源许可**, keeping local test builds visually distinct from official CI releases (`-PyaimeOfficialRelease=true`).

---

## Release Size & Flash Footprint Guardrails

Both `./gradlew assembleRelease` and `./gradlew bundleRelease` automatically run `scripts/release/check_footprint.py --mode build` against `scripts/release/footprint-baseline.json`:

- **Release build size gate (`>= 5.00 MiB`)**: If any built release APK or AAB grows by `>= 5.00 MiB` over baseline, Gradle prints a component + top-file delta breakdown and **aborts the build**. Confirm whether the growth is intentional before either fixing the regression or updating the baseline.
- **Flash disk usage gate (`> 10.00 MiB`)**: Verify post-deploy flash footprint locally (requires host `rime_deployer`):
  ```bash
  python3 scripts/release/check_footprint.py --mode flash
  ```
- **Updating the baseline (only after confirmation)**:
  ```bash
  ./gradlew bundleRelease -PyaimeOfficialRelease=true
  ./gradlew assembleRelease -PyaimeOfficialRelease=true -PyaimeEnableAbiSplits=true
  python3 scripts/release/check_footprint.py --update-baseline \
    --apk-dir app/build/outputs/apk/release \
    --aab app/build/outputs/bundle/release/app-release.aab
  ```
  Commit the updated `scripts/release/footprint-baseline.json`.
