# 验证 YaIME 官方发行版 / Verifying YaIME Releases

[**简体中文**](#简体中文) · [**English**](#english)

---

<a id="简体中文"></a>

## 简体中文

每个官方 YaIME GitHub Release 均随附以下可验证发行物：
- 4 个对应架构的 APK 安装包（`arm64-v8a`、`armeabi-v7a`、`x86_64`、`universal`），均使用 **APK Signature Scheme v2、v3 与 v3.2（经典 + 后量子 ML-DSA-65 混合签名）** 签名
- `SHA256SUMS` 校验清单（包含所有 APK 的 SHA-256 摘要，以及已签名的构建头信息：Git 提交、`Rime-ICE` 提交与 `fcitx5-prebuilt` 提交）
- `SHA256SUMS.mldsa87.sig` — 针对 `SHA256SUMS` 的 **后量子 FIPS 204 ML-DSA-87** 分离签名
- **GitHub Actions SLSA 构建溯源证明（Build Provenance Attestations）**

---

### 1. 校验 SHA-256 与后量子 ML-DSA-87 签名（需 OpenSSL 3.5+）

下载对应的 APK、`SHA256SUMS`、`SHA256SUMS.mldsa87.sig` 以及本仓库提交的公钥 [`docs/release/yaime-release-mldsa87.pub.pem`](yaime-release-mldsa87.pub.pem)，执行：

```bash
# 1. 验证 SHA256SUMS 的 ML-DSA-87 分离签名
openssl pkeyutl -verify \
  -pubin \
  -inkey docs/release/yaime-release-mldsa87.pub.pem \
  -rawin \
  -in SHA256SUMS \
  -sigfile SHA256SUMS.mldsa87.sig

# 2. 校验已下载 APK 的 SHA-256 摘要
sha256sum --ignore-missing -c SHA256SUMS
```

第一步预期输出：`Signature Verified Successfully`。

---

### 2. 验证 GitHub Actions SLSA 构建溯源证明

使用 GitHub CLI（`gh`）：

```bash
gh attestation verify YaIME-vX.Y.Z-arm64-v8a.apk --repo genzj/YaIME
```

---

### 3. 验证 Android APK Signature Scheme v3.2（混合 ML-DSA-65 签名）

使用 Android SDK Build-Tools `37.0.0+` 与 JDK `24+`：

```bash
apksigner verify -v --print-certs YaIME-vX.Y.Z-arm64-v8a.apk
```

确认输出满足以下全部条件：
- `Verified using v2 scheme (APK Signature Scheme v2): true`
- `Verified using v3 scheme (APK Signature Scheme v3): true`
- `Verified using v3.2 scheme (APK Signature Scheme v3.2): true`
- 签名证书 SHA-256 指纹与下表记录的官方指纹完全一致。

#### 官方签名证书与公钥指纹

| 密钥用途 | 证书主体（DN） / 文件 | 算法 | SHA-256 指纹 |
|---|---|---|---|
| **Direct Standalone**（Android 8–16） | `CN=YaIME Release - Direct Standalone, O=YaIME` | RSA-4096 | `4e1ef77acf999a1491d3a98ba03ebef5e04bc8d0946384d59f23cf212d2f4c7c` |
| **Direct Hybrid Classical**（Android 17+） | `CN=YaIME Release - Direct Hybrid Classical, O=YaIME` | EC P-384 | `ed9447fac2da6cb34a0a21d3a8c0214f05bc0184bc160f4916d8a231bf54dee8` |
| **Direct Hybrid ML-DSA-65**（Android 17+） | `CN=YaIME Release - Direct Hybrid ML-DSA-65, O=YaIME` | ML-DSA-65 | `b0b318141d112ebc2ca1297bd0e75a33afb64afc24ac2de48a631fb74c0e8c5a` |
| **发行清单校验公钥** | `docs/release/yaime-release-mldsa87.pub.pem` | ML-DSA-87 | `7fcaff6b8b70e9fde1bfa16ce7b218de69af2d0e42812622cd4f8f0aa56396ec` |

---

### 4. 在设备上核验已安装应用的二进制溯源

打开 **YaIME 设置 → 关于与开源许可**，可直接查看并一键复制以下信息：
- 精确版本号与发行标识（`Release` 对比 `本地构建`）
- YaIME Git 源码提交哈希
- `fcitx5-prebuilt` 锁定的预编译依赖提交哈希
- 当前设备已安装 `libyaime_rime.so` 原生库的实时 SHA-256 摘要与运行架构（ABI）
- 内置 `Rime-ICE` 词库提交哈希与确定性 `rime-assets` 资源 SHA-256 摘要

---

<a id="english"></a>

## English

Every official YaIME GitHub Release ships:
- 4 ABI-targeted APKs (`arm64-v8a`, `armeabi-v7a`, `x86_64`, `universal`) signed with **APK Signature Scheme v2, v3, and v3.2 (Hybrid Classical + Post-Quantum ML-DSA-65)**
- `SHA256SUMS` (covers all APKs plus a signed header with the YaIME Git commit, `Rime-ICE` commit, and `fcitx5-prebuilt` commit)
- `SHA256SUMS.mldsa87.sig` — a **Post-Quantum FIPS 204 ML-DSA-87** detached signature
- **GitHub Actions SLSA Build Provenance Attestations**

---

### 1. Verify Checksums & Post-Quantum ML-DSA-87 Signature (OpenSSL 3.5+)

Download your APK(s), `SHA256SUMS`, `SHA256SUMS.mldsa87.sig`, and the committed public key [`docs/release/yaime-release-mldsa87.pub.pem`](yaime-release-mldsa87.pub.pem), then run:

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

### 2. Verify GitHub Actions SLSA Build Provenance

Using the GitHub CLI (`gh`):

```bash
gh attestation verify YaIME-vX.Y.Z-arm64-v8a.apk --repo genzj/YaIME
```

---

### 3. Verify Android APK Signature Scheme v3.2 (Hybrid ML-DSA-65)

Using Android SDK Build-Tools `37.0.0+` and JDK `24+`:

```bash
apksigner verify -v --print-certs YaIME-vX.Y.Z-arm64-v8a.apk
```

Confirm all of the following:
- `Verified using v2 scheme (APK Signature Scheme v2): true`
- `Verified using v3 scheme (APK Signature Scheme v3): true`
- `Verified using v3.2 scheme (APK Signature Scheme v3.2): true`
- Signing certificate SHA-256 digests match the official fingerprints recorded below.

#### Official Certificate & Public Key Fingerprints

| Key Role | Certificate DN / File | Algorithm | SHA-256 Digest |
|---|---|---|---|
| **Direct Standalone** (Android 8–16) | `CN=YaIME Release - Direct Standalone, O=YaIME` | RSA-4096 | `4e1ef77acf999a1491d3a98ba03ebef5e04bc8d0946384d59f23cf212d2f4c7c` |
| **Direct Hybrid Classical** (Android 17+) | `CN=YaIME Release - Direct Hybrid Classical, O=YaIME` | EC P-384 | `ed9447fac2da6cb34a0a21d3a8c0214f05bc0184bc160f4916d8a231bf54dee8` |
| **Direct Hybrid ML-DSA-65** (Android 17+) | `CN=YaIME Release - Direct Hybrid ML-DSA-65, O=YaIME` | ML-DSA-65 | `b0b318141d112ebc2ca1297bd0e75a33afb64afc24ac2de48a631fb74c0e8c5a` |
| **Release Manifest Public Key** | `docs/release/yaime-release-mldsa87.pub.pem` | ML-DSA-87 | `7fcaff6b8b70e9fde1bfa16ce7b218de69af2d0e42812622cd4f8f0aa56396ec` |

---

### 4. Verify Installed Binary Provenance On-Device

Open **YaIME Settings → 关于与开源许可 (About & Open-Source Licenses)** to inspect:
- Exact version & release/local badge (`Release` vs `本地构建`)
- YaIME Git commit SHA
- `fcitx5-prebuilt` locked commit SHA
- Runtime SHA-256 of the installed `libyaime_rime.so` binary & active ABI
- Bundled `Rime-ICE` commit SHA and deterministic `rime-assets` SHA-256 digest
