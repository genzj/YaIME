# YaIME Maintainer Release Procedure

This runbook covers one-time cryptographic key provisioning, KeePassXC vault backup, GitHub Actions `release` environment setup, Google Play Store onboarding, per-release execution, and key rotation / incident response for **YaIME (`info.genzj.yaime`)**.

---

## 1. Architecture & Post-Quantum Cryptography Summary

| Channel | Artifact | App Signing Custody | Developer-Held Key | Post-Quantum Cryptography |
|---|---|---|---|---|
| **Google Play Store** | `YaIME-vX.Y.Z-play-upload.aab` (manual upload from CI workflow artifact) | **Google Play App Signing** (HSM/KMS) | `yaime-play-upload.p12` (RSA-4096, resettable via Play Console) | Google-managed **APK Sig v3.2 hybrid (ML-DSA-65 + RSA-4096)** on Android 17+ |
| **GitHub Releases** (Obtainium / IzzyOnDroid) | 4 signed APKs: `arm64-v8a`, `armeabi-v7a`, `x86_64`, `universal` | **Developer-managed** (offline-backed-up in KeePassXC) | `yaime-direct-standalone.p12` + `yaime-direct-hybrid.p12` + v3.2 lineages | **APK Sig v3.2 hybrid (ECDSA P-384 + ML-DSA-65)** on Android 17+, v2/v3 fallback on Android 8–16 |
| **F-Droid (Main Repo)** | 3 per-ABI source-built APKs (`armeabi-v7a`, `arm64-v8a`, `x86_64`) built automatically from stable `vX.Y.Z` tags | **F-Droid-managed** (built from source via `fcitx5-android-prebuilder` `srclib`) | None (F-Droid buildserver signs with F-Droid key) | F-Droid buildserver verification from pinned source commits |
| **Release Manifest & Provenance** | `SHA256SUMS` + `SHA256SUMS.mldsa87.sig` + GitHub SLSA attestation | **Developer-managed** (`docs/release/yaime-release-mldsa87.pub.pem`) | `yaime-manifest-mldsa87.enc.pem` | **OpenSSL 3.5+ ML-DSA-87 (FIPS 204)** detached signature |
| **Git Release Tags (`git tag -s`)** | Signed Git tags (`vX.Y.Z`) | **Personal developer key (strictly local, never in CI)** | SSH `Ed25519` (via KeePassXC SSH Agent) or hardware FIDO2/GPG key | Classical `Ed25519` for GitHub Verified badge + tag/commit SHA co-signed by **ML-DSA-87** in `SHA256SUMS` |
| **Cold Backup** | KeePassXC `.kdbx` + optional `yaime-keys-master.tar.age` | **Maintainer manual custody** | KeePassXC master key + optional `age -pq` identity | **Argon2id + ChaCha20/AES-256** (128-bit PQ symmetric) + **`age` `mlkem768x25519`** (FIPS 203 + X25519) |

---

## 2. One-Time Setup

### Step 2.1 — Generate Production Keys Offline (RAM Disk)

Requirements on your trusted local machine:
- **JDK 24+** (e.g., OpenJDK 25/27)
- **Android SDK Build-Tools 37.0.0+** (`sdkmanager "build-tools;37.0.0"`)
- **OpenSSL 3.5+** (with `ML-DSA-87` support)
- *(Optional)* **`age` v1.3+** (with `age-keygen -pq` support for encrypted cold backup tarball)

Run offline (never in CI):

```bash
./scripts/release/generate_keys_offline.sh
```

The script creates a RAM-only workspace under `/dev/shm/yaime-keys.XXXXXX` (`chmod 700`) containing:
- `yaime-play-upload.p12` + `upload_certificate.pem`
- `yaime-direct-standalone.p12`
- `yaime-direct-hybrid.p12` + `classical-lineage.bin` + `pqc-lineage.bin`
- `yaime-manifest-mldsa87.enc.pem` + `yaime-release-mldsa87.pub.pem`
- `public-fingerprints.txt` & `env.sh`
- *(If `age` v1.3+ installed)* `yaime-keys-master.tar.age` + `yaime-backup-pq.agekey`

### Step 2.2 — Store Master Keys in KeePassXC (Before Deleting `/dev/shm`)

Configure your KeePassXC database with:
- **Format**: `KDBX 4.1`
- **Encryption**: `ChaCha20 (256-bit)` or `AES-256`
- **KDF**: `Argon2id` (≥ 64 MiB memory, ≥ 4 parallelism, ~1 second unlock)

Create a group **`YaIME / Release Signing`** with these entries:

1. **`YaIME - Direct APK Signing Keyset (v3.2 Hybrid PQC)`**
   - Attachments: `yaime-direct-standalone.p12`, `yaime-direct-hybrid.p12`, `classical-lineage.bin`, `pqc-lineage.bin`
   - Custom fields: `YAIME_DIRECT_STANDALONE_PASS`, `YAIME_DIRECT_HYBRID_PASS`, aliases (`direct-standalone`, `direct-hybrid-classical`, `direct-hybrid-pqc`), and SHA-256 fingerprints from `public-fingerprints.txt`.
2. **`YaIME - Google Play Upload Key`**
   - Attachments: `yaime-play-upload.p12`, `upload_certificate.pem`
   - Password: `YAIME_PLAY_UPLOAD_PASS`, alias `play-upload`, SHA-256 fingerprint.
3. **`YaIME - Release Manifest ML-DSA-87 Key`**
   - Attachments: `yaime-manifest-mldsa87.enc.pem`, `yaime-release-mldsa87.pub.pem`
   - Password: `YAIME_MANIFEST_MLDSA87_PASS`, public key SHA-256.
4. *(If created)* **`YaIME - Backup age-pq Identity`**
   - Store `AGE-SECRET-KEY-PQ-1...` from `yaime-backup-pq.agekey` (store the encrypted `yaime-keys-master.tar.age` on separate offline media).

**Verification drill before wiping RAM disk:**
1. Save KeePassXC and copy the `.kdbx` database to at least **two independent backup locations**.
2. Export `yaime-direct-hybrid.p12` from KeePassXC to a fresh `/dev/shm` temp file and run `keytool -list -keystore ...` with the password copied from KeePassXC to confirm zero corruption.

### Step 2.3 — Commit Public Verification Key & Fingerprints

Copy the non-secret public key into the repository and record the official certificate fingerprints in `docs/release/VERIFYING_RELEASES.md`:

```bash
cp /dev/shm/yaime-keys.XXXXXX/yaime-release-mldsa87.pub.pem docs/release/yaime-release-mldsa87.pub.pem
git add docs/release/yaime-release-mldsa87.pub.pem docs/release/VERIFYING_RELEASES.md
git commit -m "chore(release): add official ML-DSA-87 public key and signing fingerprints"
```

### Step 2.4 — Configure Protected GitHub Environment (`release`)

In GitHub Repository **Settings → Environments → New environment → `release`**:
1. Enable **Required reviewers** and add yourself.
2. Under **Deployment branches and tags**, choose **Selected branches and tags** and add tag rule **`v*.*.*`** (ensures PRs and non-tag commits can never access signing secrets).
3. Add these **10 Environment Secrets** (base64 values produced with `base64 -w 0 <file>`):

| Environment Secret Name | Source Value |
|---|---|
| `YAIME_PLAY_UPLOAD_KS_B64` | `base64 -w 0 yaime-play-upload.p12` |
| `YAIME_PLAY_UPLOAD_PASS` | Password from `env.sh` |
| `YAIME_DIRECT_STANDALONE_KS_B64` | `base64 -w 0 yaime-direct-standalone.p12` |
| `YAIME_DIRECT_STANDALONE_PASS` | Password from `env.sh` |
| `YAIME_DIRECT_HYBRID_KS_B64` | `base64 -w 0 yaime-direct-hybrid.p12` |
| `YAIME_DIRECT_HYBRID_PASS` | Password from `env.sh` |
| `YAIME_DIRECT_CLASSICAL_LINEAGE_B64` | `base64 -w 0 classical-lineage.bin` |
| `YAIME_DIRECT_PQC_LINEAGE_B64` | `base64 -w 0 pqc-lineage.bin` |
| `YAIME_MANIFEST_MLDSA87_KEY_B64` | `base64 -w 0 yaime-manifest-mldsa87.enc.pem` |
| `YAIME_MANIFEST_MLDSA87_PASS` | Password from `env.sh` |

4. Wipe the RAM disk directory:
   ```bash
   rm -rf /dev/shm/yaime-keys.XXXXXX
   ```

### Step 2.5 — Google Play Console Initial Onboarding

1. Create app `info.genzj.yaime` in Google Play Console.
2. Under **Test and release → Setup → App signing**:
   - Choose **Let Google manage and protect your app signing key** (Google automatically manages classical + **quantum-ready hybrid ML-DSA-65 + RSA-4096** keys for Android 17+).
   - Register `upload_certificate.pem` (from `yaime-play-upload.p12`) as your **Upload key**.
3. Complete **App content**:
   - **Data safety**: YaIME requests zero network permissions (no `INTERNET` permission); declare **No user data collected / No data shared**.
   - **Privacy Policy**: Publish a static privacy policy page (e.g., GitHub Pages or repo doc) confirming 100% offline on-device processing.

### Step 2.6 — Configure Local Git Tag Signing (KeePassXC SSH Agent)

None of the CI signing keys from `generate_keys_offline.sh` is used for `git tag -s`. Keep a **separate personal Git signing key strictly local** (never upload it to GitHub Actions secrets) so a compromised CI runner can never forge a signed release tag as you:

1. Generate a dedicated SSH `Ed25519` signing key in RAM:
   ```bash
   ssh-keygen -t ed25519 -C "yaime-git-tag-signing" -f /dev/shm/yaime_git_signing
   ```
2. Import `/dev/shm/yaime_git_signing` as an attachment in a new KeePassXC entry (`YaIME / Git Tag Signing Key`), enable **KeePassXC → Settings → SSH Agent → Enable SSH Agent integration**, and on that entry's **SSH Agent** tab select the attached private key (check *Add key to agent when database is opened/unlocked* and *Remove key when database is locked*).
3. Keep only the public key locally and wipe the temporary private key from RAM:
   ```bash
   install -m 644 /dev/shm/yaime_git_signing.pub ~/.ssh/yaime_git_signing.pub
   rm -f /dev/shm/yaime_git_signing /dev/shm/yaime_git_signing.pub
   ```
4. Register `~/.ssh/yaime_git_signing.pub` in **GitHub Settings → SSH and GPG keys → New SSH key → Key type: `Signing Key`** (enables GitHub's **Verified** badge on signed tags and commits).
5. Configure Git locally:
   ```bash
   git config --global gpg.format ssh
   git config --global user.signingkey ~/.ssh/yaime_git_signing.pub
   git config --global tag.gpgSign true
   ```
   *(Hardware security keys such as FIDO2 `sk-ssh-ed25519@openssh.com` or personal GPG `ed25519` keys work equally well. Post-quantum coverage of the tag & commit SHA is provided by `SHA256SUMS.mldsa87.sig` generated during release.)*

---

## 3. Standard Release Checklist (Every Release)

1. **Pre-release testing (Tiers 1, 2, 3, release build & flash footprint)**:
   ```bash
   ./scripts/rime_verifier_setup.sh          # ensure Tier 1 Meson/Ninja + librime + tomlplusplus deps
   python3 scripts/verify_rime_schemas.py
   ./gradlew testDebugUnitTest lintRelease
   uv run pytest tests/e2e/unit tests/test_avd_ctl.py tests/test_check_footprint.py tests/test_rime_schema_cases.py
   # Run AVD E2E + visual loopback suite (yaime-avd-e2e skill; requires `uv sync`)
   python3 scripts/avd_ctl.py start
   uv run yaime-e2e --scenario all
   python3 scripts/avd_ctl.py stop
   # Always build the release APK after E2E passes (enforces >= 5 MiB build-size gate
   # and leaves app-release.apk ready for physical device verification)
   ./gradlew assembleRelease -PyaimeSignReleaseWithDebug=true
   # Verify post-deploy flash disk usage locally (enforces > 10 MiB flash gate)
   python3 scripts/release/check_footprint.py --mode flash
   ```
   > You can also run the GitHub Actions flash verification on any single commit (such as `main` HEAD) before tagging via **Actions → Release → Run workflow** (`mode: flash_usage_only`, `ref: main` or `<commit-sha>`), or via CLI:
   > ```bash
   > gh workflow run release.yml -f mode=flash_usage_only -f ref=main
   > ```
2. **Bump version & Fastlane changelogs in `app/build.gradle.kts` & `fastlane/`**:
   - Increment `defaultVersionCode` strictly monotonically (e.g., `20261229` → `20261231`). YaIME automatically derives deterministic per-ABI `versionCode`s (`defaultVersionCode * 10 + offset`: `0`=universal/AAB, `1`=`armeabi-v7a`, `2`=`arm64-v8a`, `3`=`x86_64`).
   - Set `defaultVersionName` to the target release version (e.g., `"2.0.0"`).
   - Write concise (`<= 500` chars) release notes in `fastlane/metadata/android/en-US/changelogs/<defaultVersionCode>0.txt` and `fastlane/metadata/android/zh-CN/changelogs/<defaultVersionCode>0.txt`, then run:
     ```bash
     python3 scripts/release/sync_fastlane_changelogs.py
     ```
     to create the per-ABI changelog symlinks (`*1.txt`, `*2.txt`, `*3.txt`).
   - **Sign the commit** (`git commit -S`) and push to `main` (via PR; wait for `CI` workflow — including `fdroid-check` — to pass). When working with an agent, the agent should stage the changes and ask the human author to sign and commit.
3. **Mandatory RC Prerelease Tag for Human QA (required once published on F-Droid)**:
   - Every release **always begins with an RC tag** on that `main` commit (e.g., `git tag -s v2.0.0-rc1 -m "Release v2.0.0-rc1" && git push origin v2.0.0-rc1`). `release.yml` validates the tag's base SemVer (`2.0.0`) against `defaultVersionName` and embeds the full prerelease version (`2.0.0-rc1`) into the built RC APK/AAB via `-PyaimeVersionName`.
   - Because F-Droid's `checkupdates` bot polls **stable** Git tags (`^v[0-9]+\.[0-9]+\.[0-9]+$`), it strictly ignores `-rc*` tags while GitHub Actions builds the Draft Prerelease artifacts for offline human QA.
   - **If bugs are identified during QA**: fix them on `main`, cut a **new** RC tag (`v2.0.0-rc2`, etc.), and never release or reuse the old RC tag on a different commit.
4. **Create and push the final signed release tag**:
   - Once RC QA signs off, tag the exact same verified `main` commit with the final release tag and push:
     ```bash
     git tag -s v2.0.0 -m "Release v2.0.0"
     git push origin v2.0.0
     ```
   - This single signed tag on `main` triggers **both** GitHub Actions (`release.yml`) and F-Droid's automatic update bot (`UpdateCheckMode: Tags ^v[0-9]+\.[0-9]+\.[0-9]+$`).
   - **If the F-Droid release process encounters a problem after tagging**: fix the issue via a new RC tag (`v1.2.0-rc.N`), verify it, and move (force-tag) the `v1.2.0` release tag to the verified RC commit (`git tag -s -f v1.2.0 ... && git push -f origin v1.2.0`) to keep the same version number.
   - *(Only open a `fdroiddata` MR if you bumped `prebuilder_ref` in `third_party/fcitx5-prebuilt.lock` or changed Android NDK/build requirements; normal app releases are picked up by F-Droid automatically.)*
5. **Approve the GitHub Actions `release` Environment gate**:
   - Job 1 (`verify`) validates tag == `defaultVersionName` and runs **Tier 1** (host RIME schema verifier) + **Tier 2** (Python unit tests, JVM unit tests, release compile, and lint).
   - Job 2 (`verify-flash-usage`) builds the universal release APK (enforcing the `>= 5 MiB` build-size gate) and simulates post-deploy RIME flash usage against `scripts/release/footprint-baseline.json` (aborting if total flash usage grows by **`> 10 MiB`**, with a component and file delta breakdown in the logs and Job Summary).
   - Job 3 (`verify-e2e`, triggered after `verify` on tagged releases only) provisions a KVM-accelerated Android 15 AVD and runs the full **Tier 3** AVD E2E suite (`uv run yaime-e2e --scenario all`), publishing the report to the Job Summary and uploading `yaime-tier3-e2e-<tag>` (report, `logcat`, emulator log, and screenshots) as a workflow artifact.
   - All three jobs (`verify`, `verify-flash-usage`, and `verify-e2e`) **must pass** before GitHub notifies required reviewers to approve Job 4 (`build-sign-publish`).
   - If either size or flash guardrail aborts, **do not bypass it**: inspect the component delta table, confirm whether the increase is expected, and raise a new commit on `main` either fixing the regression or updating `scripts/release/footprint-baseline.json` (`python3 scripts/release/check_footprint.py --update-baseline ...`).
   - Review the `verify`, `verify-flash-usage`, and `verify-e2e` outputs (and optional E2E screenshots), then click **Approve and deploy** on Job 4 (`build-sign-publish`).
6. **Review & Publish Draft GitHub Release**:
   - Inspect the generated Draft Release on GitHub:
     - `YaIME-v0.2.0-arm64-v8a.apk`
     - `YaIME-v0.2.0-armeabi-v7a.apk`
     - `YaIME-v0.2.0-x86_64.apk`
     - `YaIME-v0.2.0-universal.apk`
     - `SHA256SUMS` & `SHA256SUMS.mldsa87.sig`
     - `LICENSE` & `THIRD_PARTY_LICENSES.md`
   - Refine release notes and click **Publish release**.
7. **Upload to Google Play Console (Semi-Automated)**:
   - Download the private workflow artifact `yaime-play-store-v0.2.0` from the GitHub Actions run summary.
   - Verify the `.aab` SHA-256 matches `# Play-Upload-AAB-SHA256` inside the signed `SHA256SUMS`.
   - Upload `YaIME-v0.2.0-play-upload.aab` to **Internal testing** → verify on a test device → promote to **Closed testing / Production**.
   - Upload `YaIME-v0.2.0-mapping.txt` if Play Console prompts for deobfuscation mapping (native symbol tables are already embedded in the `.aab`).

---

## 4. Key Compromise & Rotation Runbook

- **Google Play Upload Key compromised or lost**:
  1. Generate a fresh RSA-4096 upload keystore offline in `/dev/shm`, back up to KeePassXC.
  2. Request **Upload key reset** in Google Play Console (**App signing → Request upload key reset**) with the new `upload_certificate.pem`.
  3. Update `YAIME_PLAY_UPLOAD_KS_B64` and `YAIME_PLAY_UPLOAD_PASS` in GitHub Environment `release`. Zero impact to Play users.
- **Release Manifest ML-DSA-87 key compromised**:
  1. Generate a new `ML-DSA-87` key pair offline, back up to KeePassXC.
  2. Replace `docs/release/yaime-release-mldsa87.pub.pem` in a signed commit noting key rotation, and update GitHub Environment `release` secrets.
- **Direct APK Signing key compromised**:
  1. Use `apksigner rotate` to extend `classical-lineage.bin` and `pqc-lineage.bin` from the uncompromised ancestor/leaf to fresh hybrid keys (with `--set-rollback false`), back up to KeePassXC, and update GitHub Environment `release` secrets.
- **Personal Git Tag Signing key compromised**:
  1. Revoke/delete the compromised SSH/GPG Signing Key in **GitHub Settings → SSH and GPG keys**.
  2. Generate a fresh SSH `Ed25519` signing key in KeePassXC, upload the new public key to GitHub, and update `user.signingkey` locally. Existing signed tags remain verifiable via `SHA256SUMS.mldsa87.sig` and GitHub SLSA attestations.

---

## 5. Backlog: Future App Stores

Deferred from Stage 1 (architecture already compatible):
- **Huawei AppGallery**: Enable AppGallery Connect App Signing (store-managed key) and provision a dedicated `yaime-appgallery-upload.p12` upload key.
- **Amazon Appstore**: Store-managed re-signing (upload unsigned/direct APK per Amazon portal rules).
- **Samsung Galaxy Store / Xiaomi GetApps / OPPO / vivo**: Upload `YaIME-vX.Y.Z-universal.apk` (Channel B Direct-signed). Verify portal ingestion accepts APK Signature Scheme v3.2 block ID `0x70e1c89f`; use `sign_apk_v32.sh --classical-only` only if a legacy store parser rejects unknown block IDs.

---

## 6. F-Droid Submission & Maintenance

- Reference recipe: `docs/release/fdroid/info.genzj.yaime.yml` (copied to `metadata/info.genzj.yaime.yml` in a fork of `https://gitlab.com/fdroid/fdroiddata`).
- Local verification before opening/updating a `fdroiddata` Merge Request:
  ```bash
  ./scripts/fdroid_verify.sh --check   # Verify podman/docker/fdroid availability (or --install)
  ./scripts/fdroid_verify.sh --lint    # Run fdroid readmeta + lint + source scanner
  ./scripts/fdroid_verify.sh --build   # Run full source build via fcitx5-android-prebuilder
  ```
