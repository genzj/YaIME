# Verifying YaIME Releases

Every official YaIME GitHub Release ships:
- 4 ABI-targeted APKs (`arm64-v8a`, `armeabi-v7a`, `x86_64`, `universal`) signed with **APK Signature Scheme v2, v3, and v3.2 (Hybrid Classical + Post-Quantum ML-DSA-65)**
- `SHA256SUMS` (covers all APKs + signed header with Git commit, `Rime-ICE` commit, `fcitx5-prebuilt` commit, and Google Play `.aab` SHA-256)
- `SHA256SUMS.mldsa87.sig` — a **Post-Quantum FIPS 204 ML-DSA-87** detached signature
- **GitHub SLSA Build Provenance Attestations**

---

## 1. Verify Checksums & Post-Quantum ML-DSA-87 Signature (OpenSSL 3.5+)

Download your APK(s), `SHA256SUMS`, `SHA256SUMS.mldsa87.sig`, and the committed public key `docs/release/yaime-release-mldsa87.pub.pem`, then run:

```bash
# 1. Verify the ML-DSA-87 detached signature over SHA256SUMS
openssl pkeyutl -verify \
  -pubin \
  -inkey docs/release/yaime-release-mldsa87.pub.pem \
  -rawin \
  -in SHA256SUMS \
  -sigfile SHA256SUMS.mldsa87.sig

# 2. Verify downloaded APK SHA-256 digest(s)
sha256sum --ignore-missing -c SHA256SUMS
```

Expected output from step 1: `Signature Verified Successfully`.

---

## 2. Verify GitHub Actions SLSA Build Provenance

Using the GitHub CLI (`gh`):

```bash
gh attestation verify YaIME-vX.Y.Z-arm64-v8a.apk --repo genzj/YaIME
```

---

## 3. Verify Android APK Signature Scheme v3.2 (Hybrid ML-DSA-65)

Using Android SDK Build-Tools `37.0.0+` and JDK 24+:

```bash
apksigner verify -v --print-certs YaIME-vX.Y.Z-arm64-v8a.apk
```

Confirm:
- `Verified using v2 scheme (APK Signature Scheme v2): true`
- `Verified using v3 scheme (APK Signature Scheme v3): true`
- `Verified using v3.2 scheme (APK Signature Scheme v3.2): true`
- Signing certificate SHA-256 fingerprints match the official fingerprints recorded below.

> **Official Certificate Fingerprints:** *(Populate from `public-fingerprints.txt` immediately after offline production key generation in `RELEASE_PROCEDURE.md` Step 2.3.)*
> - Direct Standalone (Android 8–16): `TBD`
> - Direct Hybrid Classical (Android 17+): `TBD`
> - Direct Hybrid ML-DSA-65 (Android 17+): `TBD`
> - Google Play App Signing (Play Store installs): `TBD`
> - `docs/release/yaime-release-mldsa87.pub.pem` SHA-256: `TBD`

---

## 4. Verify Installed Binary Provenance On-Device

Open **YaIME Settings → 关于与开源许可** to inspect:
- Exact version & release/local badge (`Release` vs `本地构建`)
- YaIME Git commit SHA
- `fcitx5-prebuilt` locked commit SHA
- Runtime SHA-256 of the installed `libyaime_rime.so` binary & active ABI
- Bundled `Rime-ICE` commit SHA and deterministic `rime-assets` SHA-256 digest
