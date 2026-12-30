<div align="center">

# YaIME (Yet Another IME)

**轻量、纯原生、完全离线的 Android 多布局输入法，由 RIME（`librime` + `librime-lua`）与雾凇拼音（Rime-ICE）强力驱动。**  
**A lightweight, offline-first native Android multi-layout IME powered by RIME and Rime-ICE.**

[![Latest Release](https://img.shields.io/github/v/release/genzj/YaIME?style=flat-square&logo=github&label=Release)](https://github.com/genzj/YaIME/releases/latest)
[![License: GPL v3](https://img.shields.io/badge/License-GPLv3-blue.svg?style=flat-square)](LICENSE)
[![Android](https://img.shields.io/badge/Android-8.0%2B%20(API%2026%2B)-3DDC84?style=flat-square&logo=android&logoColor=white)](https://github.com/genzj/YaIME/releases/latest)
[![Offline First](https://img.shields.io/badge/Network-Zero%20Permissions-success?style=flat-square)](#隐私保护与后量子签名验证)
[![Engine](https://img.shields.io/badge/Engine-RIME%20%2B%20Rime--ICE-orange?style=flat-square)](#致谢与开源来源)

[**简体中文**](#简体中文) · [**English**](#english) · [**界面预览 / Screenshots**](#界面预览--screenshots) · [**符号与手势速查表 / CheatSheet**](docs/CHEATSHEET.md) · [**下载安装 / Download**](https://github.com/genzj/YaIME/releases/latest)

</div>

---

## 界面预览 / Screenshots

### 键盘布局、输入与面板 · Layouts, Input & Panels

<table>
  <tr>
    <td align="center" width="50%">
      <img src="docs/images/luanxu17-composing-light.png" alt="乱序 17 六列均匀布局（默认浅色）" width="100%" /><br />
      <sub><b>乱序 17 六列均匀布局 · 实时双层真实拼音提示（默认浅色）</b><br />Luanxu 17 Uniform 6-Col · Default Light</sub>
    </td>
    <td align="center" width="50%">
      <img src="docs/images/luanxu17-split-catppuccin-dark.png" alt="乱序 17 分列 3+3 居中标点布局（Catppuccin Mocha 深色）" width="100%" /><br />
      <sub><b>乱序 17 分列 3+3 居中标点布局（Catppuccin Mocha 深色）</b><br />Luanxu 17 Split 3+3 · Catppuccin Mocha Dark</sub>
    </td>
  </tr>
  <tr>
    <td align="center" width="50%">
      <img src="docs/images/cross-popup-luanxu17-light.png" alt="二维四向十字长按浮窗 · 磨砂聚焦、英文符号 EN 标记与原键实时预览（Catppuccin Latte 浅色）" width="100%" /><br />
      <sub><b>二维四向十字长按浮窗 · 磨砂背景聚焦 + 原键实时预览（乱序 17 浅色）</b><br />2D 4-Way Cross Long-Press · Frosted Backdrop &amp; Live Key Preview (Light)</sub>
    </td>
    <td align="center" width="50%">
      <img src="docs/images/cross-popup-en-dark.png" alt="英文二维四向长按浮窗 · 反向大小写、拉丁变音符号与实时预览（Catppuccin Mocha 深色）" width="100%" /><br />
      <sub><b>英文四向长按浮窗 · 反向大小写、变音符号与实时预览（Catppuccin Mocha 深色）</b><br />English 4-Way Cross · Opposite Case, Diacritics &amp; Live Preview (Dark)</sub>
    </td>
  </tr>
  <tr>
    <td align="center" width="50%">
      <img src="docs/images/en-qwerty-nord-light.png" alt="英文 26 键全键盘（Nord 浅色）" width="100%" /><br />
      <sub><b>英文 26 键全键盘预测与原词保留（Nord 浅色）</b><br />English 26-Key QWERTY · Nord Light</sub>
    </td>
    <td align="center" width="50%">
      <img src="docs/images/en-t9-tokyo-night.png" alt="英文九宫格 T9 智能预测（Tokyo Night 深色）" width="100%" /><br />
      <sub><b>英文九宫格 T9 智能预测候选（Tokyo Night 深色）</b><br />English 9-Key T9 · Tokyo Night Dark</sub>
    </td>
  </tr>
  <tr>
    <td align="center" width="50%">
      <img src="docs/images/emoji-gruvbox-dark.png" alt="表情面板与中英双语离线搜索（Gruvbox 深色）" width="100%" /><br />
      <sub><b>表情面板、高频置顶与中英双语离线搜索（Gruvbox 深色）</b><br />Emoji Picker &amp; Bilingual Search · Gruvbox Dark</sub>
    </td>
    <td align="center" width="50%">
      <img src="docs/images/clipboard-rose-pine-light.png" alt="隐私感知离线剪贴板（Rosé Pine 浅色）" width="100%" /><br />
      <sub><b>隐私感知离线剪贴板、固定与过期清理（Rosé Pine 浅色）</b><br />Offline Clipboard Manager · Rosé Pine Dawn Light</sub>
    </td>
  </tr>
</table>

### 多级设置、主题预览、触感体验与隐私溯源 · Settings, Theme Preview, Haptics & Privacy

<table>
  <tr>
    <td align="center" width="50%">
      <img src="docs/images/theme-studio-dark.png" alt="外观主题实时预览（Catppuccin Mocha 强制深色）" width="78%" /><br />
      <sub><b>外观主题实时预览 · 8 款配色 × 跟随系统/强制深色 × 3 场景预览</b><br />Live Theme Preview · 8 Palettes × 3 Preview Scenes</sub>
    </td>
    <td align="center" width="50%">
      <img src="docs/images/haptic-studio-light.png" alt="触感反馈与即刻试震体验（Solarized 浅色）" width="78%" /><br />
      <sub><b>触感反馈体验 · 4 种拟真触感主题与即刻连击试震</b><br />Tactile Haptics · 4 Physical Profiles &amp; Live Try-Out Pad</sub>
    </td>
  </tr>
</table>
<table>
  <tr>
    <td align="center" width="33%">
      <img src="docs/images/settings-hub-light.png" alt="多级设置主页（Catppuccin Latte 浅色）" width="94%" /><br />
      <sub><b>多级设置主页 · 分类导航与实时摘要（Catppuccin 浅色）</b><br />Multi-Level Settings Hub · Catppuccin Latte</sub>
    </td>
    <td align="center" width="33%">
      <img src="docs/images/binary-provenance.png" alt="关于与开源许可：端侧二进制溯源校验页面" width="94%" /><br />
      <sub><b>关于与端侧二进制溯源（设置 → 关于与开源许可）</b><br />About &amp; On-Device Binary Provenance</sub>
    </td>
    <td align="center" width="33%">
      <img src="docs/images/app-permissions.png" alt="Android 系统应用权限页：未请求任何权限且零流量" width="94%" /><br />
      <sub><b>系统应用信息与权限 · 未请求任何权限、零网络流量</b><br />Android App Info · Zero Permissions &amp; Data</sub>
    </td>
  </tr>
</table>

---

<a id="简体中文"></a>

## 简体中文

### 目录

- [项目简介](#项目简介)
- [特色与创新功能](#特色与创新功能)
- [布局与手势速查](#布局与手势速查)
- [下载与安装步骤](#下载与安装步骤)
- [隐私保护与后量子签名验证](#隐私保护与后量子签名验证)
- [架构与从源码构建](#架构与从源码构建)
- [致谢与开源来源](#致谢与开源来源)
- [参与贡献与开源协议](#参与贡献与开源协议)

---

### 项目简介

**YaIME (Yet Another IME)** 是一款现代、轻量、纯原生的 Android 多布局输入法应用，底层由 **RIME（`librime` + `librime-lua`）** 引擎与 **[雾凇拼音（Rime-ICE）](https://github.com/iDvel/rime-ice)** 词库强力驱动。

当前内置中文方案为 **百度乱序 17 拼音（`yaime_luanxu17`）**，并同时提供 **英文 26 键全键盘 / 英文 9 键 T9**、**九宫格数字键盘**、**分类符号面板**、**双语离线表情搜索** 与 **隐私感知离线剪贴板**。键盘界面完全采用原生 Android `View`/`Canvas` 绘制与纯 Kotlin 手势状态机，追求亚帧级响应速度与零冗余依赖。

---

### 特色与创新功能

- **原生 RIME 引擎驱动的百度乱序 17 拼音（`yaime_luanxu17`）**
  - 基于完整原生 `librime` + `librime-lua` + 雾凇拼音词库，通过专属拼写运算（`speller/algebra`）实现流畅整句输入与动态词频记忆。
  - **双网格几何形态**：支持 **6 列均匀网格** 与 **3+3 分列居中标点网格** 自由切换，兼顾单手握持与双手拇指输入习惯。
  - **记忆友好型上下滑符号排布**：上滑数字按类 T9 三行排布（从 `Sh` 开始依次为 `123` / `456` / `7890`），第一行下滑连续排布四则运算符（`+`、`-`、`×`、`÷`），高频成对标点就近分组（`？`/`！`、`：`/`；`、`<`/`>`），低频半角英文符号（`*`、`/`、`&`、`\`、`^` 等）收纳至长按浮窗右翼并标注 `EN`。
  - **双层真实拼音提示**：按键表面可选显示韵母提示（如 `a ia ua`），候选组字栏实时解码显示完整真实拼音（如 `zhong guo`、`h/p`、`q/~`），大幅降低乱序 17 键的学习与纠错门槛。
- **简洁统一的英文 26 键 / 9 键 T9 体验**
  - **英文 26 键对角上下滑提示**：所有字母键左上角显示数字、右下角显示 ASCII 符号（键高小于 `42 dp` 时自动隐藏，避免紧凑屏拥挤），并保持连续回退删字跨句号边界时不被自动大写中断。
  - **英文 T9 键面简化与统一 CapsLock LED 指示灯**：T9 字母键仅显示大写字母（移除冗余 `CAPS`/小写次要提示与重复的 `1`），单次 Shift / 自动大写在输入首键后立即熄灭但保持整词首字母大写，组字途中双击或长按 Shift 可将整词及候选一并转为全大写；T9 Shift 键顶部与英文 26 键左侧共用同一套多层柔光 LED 指示灯效果。
  - **中英文面板自适应**：英文模式下符号键显示为 `Sym`，点击默认定位到 **英文** 分组（URL / 邮箱输入框优先 **网络** 分组），并可在设置中自由切换符号与数字键盘界面语言（跟随输入布局 / 强制英文 / 强制中文 / 跟随系统）。
- **二维四向十字长按浮窗 · 磨砂聚焦与原键实时预览**
  - 告别传统一维长条浮窗的大幅度横向滑动：长按任意字符、数字或标点键后，候选围绕被按按键呈 **上下左右四向十字排布**——上下方向与键面上下滑符号保持一致且默认高亮顶部符号（松手即输）；侧翼超过 2 项时自动折叠为紧凑双行网格（同一英文字母的大小写始终保持同侧纵向对齐），大幅缩短拇指滑距。
  - **场景感知与边缘智能翻转**：中文乱序 17 两侧覆盖完整 26 个英文字母大小写与高频符号（含 `*`、`/`、`&`、`\`、`^`、`` ` ``、中文 `～` / 英文 `~`、`"`、`'` 及全半角逗号句号），所有半角英文符号在浮窗与实时预览键中均附带清晰的 **`EN`** 角标，一眼区分全角中文与半角英文标点；英文 26 键完整覆盖全部 32 个 ASCII 符号，长按不重复当前默认大小写，直接提供反向大小写字母、随 Shift 状态同步的拉丁变音符号（如 `à á â ä`、`è é ê ë`、`ç`、`ñ`、`ß`/`ẞ`）以及无变音辅音的常用扩展符号；靠近屏幕左右边或底行的按键会自动将受限方向的候选翻转至对侧，杜绝溢出裁切。
  - **磨砂暗化聚焦与防遮挡实时预览**：浮窗弹出时自动对主键盘其余按键施加暗化与 GPU 磨砂模糊（Android 12+ 原生 `RenderEffect`，低版本平滑降级暗化），让浮窗层次一目了然；滑动选字时手指不再遮挡视线——原按键实时变身为当前待输入字符的高亮大字预览窗。
- **候选词上滑 / 长按拖拽删词**
  - 输入法记住了误触错词？在候选栏直接按住向上拖拽（或在展开候选网格中长按上拖）至顶部动态红色删词区，伴随触感刻度提示与防误触滞回区间，松手即可将错词从 RIME 用户词典中即时清除。
- **4 种物理拟真触感主题与即刻试震体验**
  - 深度调用 Android `VibrationEffect.Composition` 硬件触感原语（并为 API 26–29 提供平滑降级波形），精心调校 4 套差异化敲击手感：
    1. **清脆线性** — 轻快干脆的短促点按反馈，适合高速连续打字。
    2. **机械键盘** — 模拟机械轴清脆触发与触底回弹的双段段落感。
    3. **模拟木板** — 模拟轻敲实木板与木鱼的温润低频敲击，柔和带余韵。
    4. **传统单一** — 经典定长单次脉冲震动，支持自定义时长（`10ms` / `22ms` / `38ms`）与强度。
  - 精细区分 **8 种语义交互事件**（普通键、功能键、滑输触发、长按弹出、浮窗滑选、高度刻度吸附、进入删词区、确认删词），内置 **即刻手感体验区** 与 **连击试震** 演示。
- **8 款开发者喜爱的配色方案与三场景实时预览**
  - 内置 **默认（Material）**、**Solarized**、**Selenized**、**Gruvbox**、**Nord**、**Catppuccin（Latte & Mocha）**、**Tokyo Night（Day & Night）** 与 **Rosé Pine（Dawn & Main）**，键盘、浮窗、面板与设置页面全局统一着色。
  - 支持 **跟随系统** 与 **强制深色** 外观模式切换；主题页提供 **拼音与浮窗**、**符号与表情**、**删词与高度** 三个真实交互场景的实时预览。
- **中英双语离线表情面板与实时候选联动搜索**
  - 内置来自雾凇拼音 `emoji-map.txt` 的 1,700+ 表情，顶部动态置顶 **高频常用 10 强**，支持分组浏览与 **中英文双语离线排序搜索**（内置日常英文同义词桥接，如 `coffee`、`lol`、`thanks`、`china`，并实时联动 RIME 组字候选，未按空格即可匹配对应表情）。
- **隐私感知离线剪贴板管理器**
  - 复制文本后在候选栏即时呈现一键 **快捷粘贴** 胶囊，面板支持 **活动 / 固定** 双标签页；严格识别并忽略 Android `EXTRA_IS_SENSITIVE` 敏感标记（密码管理器复制的密码、验证码绝不记录）；支持自定义活动剪贴板自动过期清理天数（`1`–`365` 天，默认 `7` 天）。
- **实时拖拽调节键盘高度与磁吸默认刻度**
  - 支持在输入法内或设置预览页实时拖拽调整竖屏/横屏键盘高度，滑近默认高度（`268 dp` / `196 dp`）时触发磁吸对齐与触感提示，并可一键 **重置**。
- **零网络权限与后量子密码学发行验证**
  - **完全零网络权限**（`AndroidManifest.xml` 仅申请 `VIBRATE` 一项权限，系统应用信息页显示未请求任何权限且零流量）。
  - 官方 GitHub Release 采用 **APK Signature Scheme v3.2（经典 + 后量子 ML-DSA-65 混合签名）**、**FIPS 204 ML-DSA-87** 独立校验签名、**GitHub SLSA 构建溯源证明**，并在应用内提供 **二进制溯源校验** 页面。

---

### 布局与手势速查

> 完整按键上下滑、四向十字长按浮窗与分类符号面板映射表请参阅：[**符号与手势速查表（CheatSheet）**](docs/CHEATSHEET.md)。

| 手势 / 入口 | 功能说明 |
|---|---|
| **点按按键** | 输入主字符 / 拼音编码；成对标点（`“”`、`（）`、`()`）自动将光标置于符号中间 |
| **上滑 / 下滑按键** | 无需切换面板，快捷输入数字、常用符号与标点 |
| **长按 + 四向滑动松手** | 以当前键为中心呼出二维四向十字浮窗（背景自动暗化磨砂，原键实时大字预览当前待输入字符）；默认选中顶部上滑符号，松手即输，滑动可选全套英文字母、变音符号或扩展标点 |
| **长按空格（`Space`）** | 连续重复输入空格（语言切换由专用 `中/En` 键负责） |
| **长按退格（`⌫`）** | 主键盘、符号面板与剪贴板面板均支持长按连删；按完整字形簇原子删除 Emoji / 合成字符，英文连删跨句号边界不中断 |
| **点按 `中/En`** | 切换中文（乱序 17）与英文（26 键或 T9），当前激活语言高亮显示 |
| **上滑 `中/En`（`⚙`）** | 一键直达 YaIME 设置页 |
| **长按 `中/En`** | 弹出快捷菜单，可快速进入 **设置（`⚙ 设置`）** 或开启 **键盘高度调节（`↕ 高度调节`）** |
| **上滑 / 下滑 / 长按 `符` / `Sym`** | 直达 **表情（Emoji）** 面板（点按打开分类符号面板；英文模式默认定位 **英文** 分组，URL/邮箱优先 **网络** 分组） |
| **上滑 `123`** | 直达 **离线剪贴板** 面板（点按 `123` 进入九宫格数字键盘） |
| **候选词向上拖拽** | 从 RIME 用户词典中即时删除不需要的自造词 / 误触词 |

---

### 下载与安装步骤

> **系统要求**：Android 8.0（API 26）及以上版本。

1. **前往官方 [GitHub Releases](https://github.com/genzj/YaIME/releases/latest) 页面下载 APK**：
   - **`YaIME-vX.Y.Z-arm64-v8a.apk`** — 推荐绝大多数现代 64 位 ARM 安卓手机下载。
   - **`YaIME-vX.Y.Z-armeabi-v7a.apk`** — 适用于较老的 32 位 ARM 设备。
   - **`YaIME-vX.Y.Z-x86_64.apk`** — 适用于 x86_64 架构平板或模拟器。
   - **`YaIME-vX.Y.Z-universal.apk`** — 通用全架构安装包（若不确定设备架构可选此包）。
2. **安装安装包**：在手机上点击已下载的 `.apk` 文件完成安装（如系统提示，请允许浏览器或文件管理器安装未知来源应用）。
3. **启用输入法**：从桌面打开 **YaIME** 应用，按顶部引导卡片进入系统 *设置 → 语言和输入法 → 屏幕键盘*，打开 **YaIME** 开关。
4. **切换至 YaIME**：点击引导卡片中的 *切换输入法*（或在任意输入框点击系统键盘切换图标），选择 **YaIME** 即可开始使用。
5. **个性化配置**：按个人习惯选择乱序 17 网格形态（6 列均匀 / 3+3 分列）、英文布局（26 键 / 9 键 T9）、外观主题、触感主题与键盘高度。

---

### 隐私保护与后量子签名验证

- **100% 本地离线运行**：YaIME **不申请** `INTERNET` 或 `ACCESS_NETWORK_STATE` 权限，所有 RIME 解码、词库学习、表情检索与剪贴板历史完全保存在设备本地。
- **多层次可验证发行物**：每个官方 GitHub Release 均附带：
  - 使用 **APK Signature Scheme v2 / v3 / v3.2（经典 + 后量子 ML-DSA-65 混合签名）** 签名的多架构 APK
  - `SHA256SUMS` 校验清单及其 **后量子 FIPS 204 ML-DSA-87** 分离签名 `SHA256SUMS.mldsa87.sig`（对应公钥位于 [`docs/release/yaime-release-mldsa87.pub.pem`](docs/release/yaime-release-mldsa87.pub.pem)）
  - **GitHub Actions SLSA 构建溯源证明**（可通过 `gh attestation verify` 验证）
  - **端侧二进制溯源**：打开 **YaIME 设置 → 关于与开源许可**，即可直接查看当前版本、Release 标识、YaIME / 雾凇拼音 / `fcitx5-prebuilt` 精确提交哈希，以及设备上 `libyaime_rime.so` 与 `rime-assets` 的实时 SHA-256 摘要。
- 详细校验命令与官方签名指纹请参阅 [**发行版验证指南（简体中文）**](docs/release/VERIFYING_RELEASES.md#简体中文)。

---

### 架构与从源码构建

项目将上游依赖与 YaIME 自身代码严格解耦，并通过精确提交哈希锁定，确保构建完全可复现：

- `rime-data/upstream-rime-ice/` — 只读上游 `iDvel/rime-ice` 词库（以 **Git Submodule** 锁定精确版本）。
- `rime-data/yaime-overlay/` — YaIME 专属 RIME 方案叠加层（`default.custom.yaml`、`yaime_luanxu17.schema.yaml`、`yaime_en_t9.schema.yaml`、`yaime_en_qwerty.schema.yaml`）。
- `tests/rime_schema/` — 基于 **Meson + Ninja + C++17** 的宿主机 RIME 方案验证器与纯数据驱动 `cases/*.toml` 测试用例。
- `third_party/fcitx5-prebuilt.lock` — 唯一锁定文件，固定 `fcitx5-android/prebuilt` 预编译 Android 静态 `librime` + `librime-lua` 及底层依赖的提交版本。

#### 本地构建步骤

```bash
git clone https://github.com/genzj/YaIME.git
cd YaIME

# 1. 拉取锁定的 iDvel/rime-ice 子模块
git submodule update --init --depth 1

# 2. 按锁文件拉取预编译 Android librime 静态库与依赖
./scripts/fetch_librime_prebuilt.sh

# 3. 运行 JVM 单元测试并构建 Debug APK
./gradlew testDebugUnitTest
./gradlew assembleDebug
```

#### 三层自动化测试

> 第一层宿主机 RIME 验证器使用 **Meson + Ninja + C++17 + `tomlplusplus` + `librime`**。运行 `./scripts/rime_verifier_setup.sh` 可检查依赖（传 `--install` 可按发行版自动安装；Arch/CachyOS：`sudo pacman -S --needed meson ninja pkgconf gcc librime tomlplusplus`；Ubuntu/Debian：`sudo apt-get install -y librime-dev librime-bin librime-plugin-lua g++ meson ninja-build pkg-config libtomlplusplus-dev`）。
>
> 端到端测试环境由 [`uv`](https://docs.astral.sh/uv/getting-started/installation/) + `pytest` 管理（定义于根目录 `pyproject.toml` 与 `uv.lock`）。首次运行前请安装 `uv`（例如 Arch/CachyOS：`sudo pacman -S uv`；macOS/Linux：`curl -LsSf https://astral.sh/uv/install.sh | sh`）并执行 `uv sync`（`./scripts/avd_setup.sh` 亦会自动执行）。

```bash
# 第一层：宿主机 RIME 方案与拼写运算验证（Meson + Ninja，约 5 秒）
./scripts/rime_verifier_setup.sh          # 检查宿主机依赖（可选 --install）
python3 scripts/verify_rime_schemas.py    # 或：meson test -C build/rime-verifier --verbose
python3 scripts/verify_rime_schemas.py --schema yaime_luanxu17 --filter ztgm  # 定向调试

# 第二层：纯 Kotlin JVM 单元测试 + Python 工具/TOML 用例校验单元测试（无需 AVD / librime）
./gradlew testDebugUnitTest
uv run pytest tests/e2e/unit tests/test_check_footprint.py tests/test_rime_schema_cases.py

# 第三层：KVM 加速 Android 15 (API 35) AVD 端到端与视觉回归测试
./scripts/avd_setup.sh                    # 首次初始化 AVD 快照并同步 uv 环境
python3 scripts/avd_ctl.py start
uv run yaime-e2e --scenario all           # 运行全部 39 个场景（或：uv run python tests/e2e/run_e2e.py --scenario all）
python3 scripts/avd_ctl.py stop

# 手动按场景、标签或 pytest 表达式定向调试（--skip-install 跳过重复装包）：
uv run yaime-e2e --list
uv run yaime-e2e --scenario luanxu17_uniform,cross_popup_2d --skip-install
uv run yaime-e2e --tag english --fail-fast --skip-install
uv run pytest tests/e2e/suites -m "chinese and not slow" -k disambiguation -x --skip-install
```

#### 维护 RIME 方案测试用例

所有宿主机 RIME 断言均为纯数据驱动 TOML 文件，位于 `tests/rime_schema/cases/`（`luanxu17.toml`、`luanxu17_regressions.toml`、`en_t9.toml`、`en_qwerty.toml`），新增或修改用例**无需重新编译 C++ 代码**：

- `[[candidate]]` — 候选词查找（可选 `expected_comment_substr`、`max_rank`、`verify_commit = true`）
- `[[regression]]` — 奇数长度 / 退格切分回归检查（`allowed_leading_syllables`、`required_single_char`）
- `[[order]]` — 排序优先级断言（`expected_before` 必须排在 `expected_after` 之前）
- `[[top_co_present]]` — 多候选同时出现在 `max_rank` 内
- `[[user_dict_delete]]` — 用户词造词、重输可见及 `delete_candidate()` 删除验证

编辑 `.toml` 后运行 `uv run pytest tests/test_rime_schema_cases.py` 与 `python3 scripts/verify_rime_schemas.py` 即可验证。若修改 `tests/rime_schema/src/` 中的 C++ 运行器，请额外运行 `clang-format`、`clang-tidy -p build/rime-verifier` 及 ASan/UBSan 构建（详见 `.agents/skills/yaime-rime-verifier/SKILL.md`）。

---

### 致谢与开源来源

YaIME 的诞生离不开以下优秀开源社区与项目（亦可于应用内 **设置 → 关于与开源许可 → 开源许可与致谢** 及 [THIRD_PARTY_LICENSES.md](THIRD_PARTY_LICENSES.md) 查看完整许可信息）：

- **输入引擎、词库与原生基础库**
  - [**RIME (`librime`)**](https://github.com/rime/librime) 与 [**`librime-lua`**](https://github.com/hchunweiler/librime-lua) — 核心输入法引擎与 Lua 脚本扩展运行时（BSD-3-Clause）
  - [**雾凇拼音（Rime-ICE / `iDvel/rime-ice`）**](https://github.com/iDvel/rime-ice) — 内置中英文词库、OpenCC 繁简配置、Lua 滤镜及 Emoji 映射表（GPL-3.0）
  - [**`fcitx5-android/prebuilt`**](https://github.com/fcitx5-android/prebuilt) — Android 预编译静态原生依赖：[**OpenCC**](https://github.com/BYVoid/OpenCC)、[**marisa-trie**](https://github.com/s-yata/marisa-trie)、[**yaml-cpp**](https://github.com/jbeder/yaml-cpp)、[**LevelDB**](https://github.com/google/leveldb)、[**glog**](https://github.com/google/glog)、[**Boost**](https://www.boost.org/)、[**Lua**](https://www.lua.org/)
  - [**AndroidX**](https://developer.android.com/jetpack/androidx)、[**Material Components for Android**](https://github.com/material-components/material-components-android)、[**Kotlin**](https://github.com/JetBrains/kotlin) 与 [**`kotlinx.coroutines`**](https://github.com/Kotlin/kotlinx.coroutines)（Apache-2.0）
- **社区配色方案**（MIT License）
  - [**Solarized**](https://github.com/altercation/solarized) — Ethan Schoonover
  - [**Selenized**](https://github.com/jan-warchol/selenized) — Jan Warchoł
  - [**Gruvbox**](https://github.com/morhetz/gruvbox) — Pavel Pertsev（`morhetz`）
  - [**Nord**](https://github.com/nordtheme/nord) — Arctic Ice Studio
  - [**Catppuccin**](https://github.com/catppuccin/catppuccin)（Latte & Mocha）— Catppuccin Org
  - [**Tokyo Night**](https://github.com/enkia/tokyo-night-vscode-theme) / [**tokyonight.nvim**](https://github.com/folke/tokyonight.nvim) — Enkia & Folke Lemaitre
  - [**Rosé Pine**](https://github.com/rose-pine/rose-pine-theme)（Dawn & Main）— Rosé Pine Org

---

### 参与贡献与开源协议

- **问题反馈与 PR**：欢迎在 [GitHub Issues](https://github.com/genzj/YaIME/issues) 提交 Bug 反馈、新布局建议或 Pull Request。
- **发行文档**：[发布流程](docs/release/RELEASE_PROCEDURE.md) · [发行校验指南](docs/release/VERIFYING_RELEASES.md#简体中文) · [本地发行测试](docs/release/LOCAL_RELEASE_TESTING.md)
- **开源协议**：本项目遵循 **GNU General Public License v3.0 (GPL-3.0)** 开源协议，详见 [LICENSE](LICENSE) 与 [THIRD_PARTY_LICENSES.md](THIRD_PARTY_LICENSES.md)。

---

<a id="english"></a>

## English

### Table of Contents

- [Overview](#overview)
- [Special & Innovative Features](#special--innovative-features)
- [Layouts & Quick Gesture Guide](#layouts--quick-gesture-guide)
- [Installation & Setup](#installation--setup)
- [Privacy & Post-Quantum Release Verification](#privacy--post-quantum-release-verification)
- [Architecture & Building from Source](#architecture--building-from-source)
- [Credits & Open-Source Acknowledgements](#credits--open-source-acknowledgements)
- [Contributing & License](#contributing--license)

---

### Overview

**YaIME (Yet Another IME)** is a modern, minimal, native Android input method built around **RIME (`librime` + `librime-lua`)** and the **[Rime-ICE](https://github.com/iDvel/rime-ice)** word library.

It currently ships with **Baidu Luanxu 17 Pinyin (百度乱序17拼音)** as its built-in Chinese layout alongside **English (26-key QWERTY & 9-key T9)**, **9-key Numpad**, **Categorized Symbols**, **Bilingual Emoji Picker**, and an **Offline Clipboard Manager** — rendered directly with native Android `View`/`Canvas` and pure-Kotlin gesture state machines for sub-frame responsiveness and zero bloat.

---

### Special & Innovative Features

- **Real RIME Engine for Luanxu 17 Pinyin (`yaime_luanxu17`)**
  - Driven by full native `librime` + `librime-lua` + `Rime-ICE` via custom speller algebra — not a static lookup table.
  - **Two Ergonomic Grid Geometries**: Switch between **6-Column Uniform Grid** and **Split 3+3 Grid with Center Punctuation Strip** for comfortable one- or two-thumb typing.
  - **Ergonomic Flick & Symbol Layout**: Flick-up digits follow a T9-style 3-row layout (`123` / `456` / `7890` starting at `Sh`); Row 1 flick-down groups arithmetic operators (`+`, `-`, `×`, `÷`); paired punctuation sits together (`？`/`！`, `：`/`；`, `<`/`>`); and less-common ASCII symbols (`*`, `/`, `&`, `\`, `^`, etc.) live in right-wing cross popups marked with `EN`.
  - **Dual-Layer Real Pinyin Hints**: Optional finals hints printed directly on keys (e.g. `a ia ua`) paired with decoded real pinyin in the composing bar (`zhong guo`, `h/p`, `q/~`) so learning and disambiguating 17-key Pinyin feels effortless.
- **Clean, Unified English 26-Key & 9-Key T9 Experience**
  - **Staggered Flick Hints on English 26-Key**: Every letter key shows its flick-up digit (top-left) and flick-down ASCII symbol (bottom-right), auto-hiding flick-down hints below `42 dp` key height to keep compact screens uncluttered. Auto-capitalization defers layout refreshes while keys are held so continuous Backspace deletion never stalls across sentence boundaries.
  - **Simplified English T9 & Unified CapsLock LED Glow**: T9 letter keys show uppercase letters only (no redundant `CAPS`/lowercase sublabels or duplicate `1` on `@ .`). Single-shift / auto-cap turns the Shift key off immediately after the first key while keeping the word capitalized; double-tap or long-press Shift mid-word upgrades both the composing word and candidate bar to uppercase. T9's Shift top LED strip and 26-key's left-margin LED share the same multi-layer soft glow effect.
  - **Mode-Aware Symbol Panel Localization**: In English mode the symbol key displays `Sym` and defaults to the **English** symbol tab (`Web` takes priority for URL/email fields). Optional UI label language setting supports Follow Input Layout, Force English, Force Chinese, or Follow System.
- **2D Four-Way Cross Long-Press Popup · Frosted Focus & Live Key Preview**
  - Replaces wide 1D long-press strips with a compact **four-way cross centered on the pressed key** — **Up / Down** mirror the key's flick-up / flick-down symbols (with the top symbol selected by default for instant hold-and-release), while side wings with 3+ items automatically wrap into compact **2-row grids** (keeping same-letter uppercase/lowercase paired on the same side) for short, effortless thumb slides.
  - **Mode-Aware Candidates & Automatic Edge Flipping**: Chinese Luanxu 17 covers all 26 Latin letters (upper & lower) plus high-frequency symbols (`*`, `/`, `&`, `\`, `^`, `` ` ``, full-width `～` & ASCII `~`, `"`, `'`, and half-width `,` / `.`), marking every half-width English symbol with a crisp **`EN`** micro-badge in both the floating cell and live center preview so full-width Chinese and half-width English punctuation are never confused. English 26-key covers all 32 printable ASCII symbols, omitting the redundant default case to prioritize the opposite-case letter, shift-aware Latin diacritics (`à á â ä`, `è é ê ë`, `ç`, `ñ`, `ß`/`ẞ`), and useful symbols on non-accented consonants. Keys along screen edges (left/right columns or bottom row) automatically flip blocked arms to the opposite side with zero clipping.
  - **Frosted Backdrop & Live Anchor Preview**: Opening the popup darkens and softly blurs the rest of the keyboard (GPU `RenderEffect` on Android 12+, clean dim scrim on API 26–30) for immediate visual focus, while the original pressed key turns into a crisp **live preview** of the currently selected character so your sliding finger never hides what you are about to commit.
- **Press-and-Drag-Up User Dictionary Word Deletion**
  - Accidentally committed a typo into RIME's user dictionary? Drag any learned candidate straight upward from the candidate bar (or long-press and drag up in the expanded candidate grid) into a dynamic danger drop zone — complete with tactile confirmation detents and anti-slip hysteresis — to prune it on the spot.
- **4 Physics-Inspired Tactile Haptic Themes & Live Try-Out Pad**
  - Uses Android `VibrationEffect.Composition` hardware primitives (with smooth API 26–29 fallbacks) to craft 4 distinct physical feels:
    1. **Crisp Linear** — fast, clean micro-taps for rapid continuous typing.
    2. **Mechanical Keyboard** — dual-stage actuation click + bottom-out rebound.
    3. **Wooden Tap** — warm low-frequency solid wood / mokugyo thud with subtle resonance.
    4. **Classic Single-Pulse** — traditional fixed-pulse vibration with custom duration (`10ms` / `22ms` / `38ms`) and strength.
  - Differentiates **8 semantic IME events** (regular key, modifier, flick trigger, long-press open, popup slide step, height resize magnetic detent, delete-zone enter, delete confirm) and includes an interactive **Live Try-Out Pad** with a simulated typing cadence demo.
- **8 Developer-Favorite Color Palettes & 3-Scene Live Theme Preview**
  - Includes **Default (Material)**, **Solarized**, **Selenized**, **Gruvbox**, **Nord**, **Catppuccin (Latte & Mocha)**, **Tokyo Night (Day & Night)**, and **Rosé Pine (Dawn & Main)** — all applied coherently across the keyboard, popups, panels, and Settings UI.
  - Supports **Follow System** or **Force Dark** appearance mode independently of OS settings, plus an interactive **Live Theme Preview** spanning Composing/Popups, Symbols/Emoji, and Delete/Height Feedback scenes.
- **Bilingual Offline Emoji Picker & Live Candidate-Synced Search**
  - 1,700+ emojis sourced from Rime-ICE's curated `emoji-map.txt`, featuring a dynamic **Top-10 Frequent Bar**, category pills, and **offline Chinese + English ranked search** (with an everyday English synonym bridge like `coffee`, `lol`, `thanks`, `china` and live RIME candidate matching before you even press Space).
- **Privacy-Aware Offline Clipboard Manager**
  - One-tap **Quick Paste** chip right on the candidate bar, **Active** & **Pinned** tabs, automatic filtering of Android `EXTRA_IS_SENSITIVE` (passwords / OTPs are never recorded), and configurable auto-expiry TTL cleanup (`1`–`365` days, default `7` days).
- **Live Drag-and-Drop Keyboard Height with Magnetic Default Detent**
  - Resize portrait and landscape keyboard height smoothly inline from the IME or in Settings Preview, with a magnetic haptic snap at the default height (`268 dp` / `196 dp`) and one-tap **Reset**.
- **Zero-Network Privacy & Post-Quantum Release Provenance**
  - Requests **zero network permissions** (`VIBRATE` is the sole permission in `AndroidManifest.xml`, showing *No permissions requested* and *No data used* in Android App Info).
  - Official releases ship with **Hybrid Post-Quantum ML-DSA-65 APK Signature Scheme v3.2**, **FIPS 204 ML-DSA-87** detached signatures, **GitHub SLSA Build Provenance**, and an **in-app binary provenance inspector**.

---

### Layouts & Quick Gesture Guide

> For the complete key-by-key table of flick-up, flick-down, 2D cross long-press popups, and symbol panel categories, see the [**Symbol & Gesture CheatSheet**](docs/CHEATSHEET.md).

| Gesture / Entry | Action |
|---|---|
| **Tap Key** | Input primary character / Pinyin key; smart paired symbols (`“”`, `（）`, `()`) automatically place the cursor inside |
| **Flick Up / Down** | Quick numbers, symbols, and punctuation without switching panels |
| **Long-Press + 4-Way Slide & Release** | Opens a 2D four-way cross around the pressed key (frosted dimmed keyboard + live character preview on the original key); top symbol is selected by default, and short slides pick Latin letters, diacritics, or extra symbols |
| **Long-Press `Space`** | Repeats spaces continuously (language switching is dedicated to `中/En`) |
| **Long-Press Backspace (`⌫`)** | Repeatable deletion on the main keyboard, Symbol panel, and Clipboard panel; deletes full grapheme clusters (emojis/ZWJ sequences) atomically without stalling at sentence boundaries |
| **Tap `中/En`** | Switch between Chinese (Luanxu 17) and English (26-key QWERTY or 9-key T9); active language is highlighted |
| **Flick Up `中/En` (`⚙`)** | Open YaIME Settings directly |
| **Long-Press `中/En`** | Floating quick menu for **Settings** (`⚙ 设置`) and inline **Live Height Resize** (`↕ 高度调节`) |
| **Flick Up / Down / Long-Press `符` / `Sym`** | Jump straight to the **Emoji** tab (tap for categorized symbols; English mode defaults to **English**, URL/email prioritizes **Web**) |
| **Flick Up `123`** | Open the **Offline Clipboard Manager** directly (tap `123` for 9-key Numpad) |
| **Drag Candidate Upward** | Delete unwanted learned phrases from RIME's user dictionary |

---

### Installation & Setup

> **Requirements**: Android 8.0 (API 26) or newer.

1. **Download the APK** from the official [**GitHub Releases**](https://github.com/genzj/YaIME/releases/latest) page:
   - **`YaIME-vX.Y.Z-arm64-v8a.apk`** — Recommended for almost all modern 64-bit ARM Android phones.
   - **`YaIME-vX.Y.Z-armeabi-v7a.apk`** — For older 32-bit ARM devices.
   - **`YaIME-vX.Y.Z-x86_64.apk`** — For x86_64 tablets or Android emulators.
   - **`YaIME-vX.Y.Z-universal.apk`** — Contains all ABIs if you are unsure which architecture your device uses.
2. **Install the APK**: Open the downloaded `.apk` file on your Android device (enable *Install unknown apps* for your browser/file manager if prompted).
3. **Enable YaIME**: Launch the **YaIME** app from your launcher and follow the onboarding card to enable **YaIME** in Android *System → Languages & input → On-screen keyboard*.
4. **Switch to YaIME**: Tap the *Switch Input Method* button in YaIME Settings (or the system keyboard switcher icon in any text field) and select **YaIME**.
5. **Customize**: Choose your Luanxu 17 grid style (Uniform 6-Col vs Split 3+3), English mode (26-key QWERTY vs 9-key T9), color theme, tactile haptic profile, and keyboard height.

---

### Privacy & Post-Quantum Release Verification

- **100% Offline**: YaIME does **not** request `INTERNET` or `ACCESS_NETWORK_STATE`. All RIME decoding, dictionaries, emoji search, and clipboard history stay strictly on your device.
- **Cryptographic Release Verification**: Every official GitHub Release includes:
  - APKs signed with **APK Signature Scheme v2, v3, and v3.2 (Hybrid Classical + Post-Quantum ML-DSA-65)**
  - `SHA256SUMS` + detached **Post-Quantum FIPS 204 ML-DSA-87** signature (`SHA256SUMS.mldsa87.sig`) verifiable with [`docs/release/yaime-release-mldsa87.pub.pem`](docs/release/yaime-release-mldsa87.pub.pem)
  - **GitHub Actions SLSA Build Provenance** (`gh attestation verify`)
  - **On-Device Provenance**: Open **YaIME Settings → 关于与开源许可 (About & Open-Source Licenses)** to inspect the exact build version, release badge, YaIME / Rime-ICE / `fcitx5-prebuilt` commit SHAs, and runtime SHA-256 of `libyaime_rime.so` & `rime-assets`.
- See [**Verifying Releases (English)**](docs/release/VERIFYING_RELEASES.md#english) for step-by-step verification commands and official signing fingerprints.

---

### Architecture & Building from Source

Upstream dependencies are strictly separated from YaIME's source code and pinned to exact commits for reproducible builds:

- `rime-data/upstream-rime-ice/` — Immutable upstream `iDvel/rime-ice` tracked as a pinned **Git submodule**.
- `rime-data/yaime-overlay/` — YaIME schema overlays (`default.custom.yaml`, `yaime_luanxu17.schema.yaml`, `yaime_en_t9.schema.yaml`, `yaime_en_qwerty.schema.yaml`).
- `tests/rime_schema/` — **Meson + Ninja + C++17** host RIME schema verifier and pure data-driven `cases/*.toml` test suites.
- `third_party/fcitx5-prebuilt.lock` — Single source of truth pinning the exact commit of `fcitx5-android/prebuilt` static Android `librime` + `librime-lua` + dependencies.

#### Reproducible Build

```bash
git clone https://github.com/genzj/YaIME.git
cd YaIME

# 1. Fetch exact pinned iDvel/rime-ice submodule
git submodule update --init --depth 1

# 2. Fetch exact locked prebuilt Android librime + deps
./scripts/fetch_librime_prebuilt.sh

# 3. Run JVM unit tests & build debug APK
./gradlew testDebugUnitTest
./gradlew assembleDebug
```

#### Three-Tier Testing

> The Tier 1 host RIME verifier is built with **Meson + Ninja + C++17 + `tomlplusplus` + `librime`**. Run `./scripts/rime_verifier_setup.sh` to check prerequisites (`--install` runs your OS package manager; Arch/CachyOS: `sudo pacman -S --needed meson ninja pkgconf gcc librime tomlplusplus`; Ubuntu/Debian: `sudo apt-get install -y librime-dev librime-bin librime-plugin-lua g++ meson ninja-build pkg-config libtomlplusplus-dev`).
>
> The AVD E2E suite is managed with [`uv`](https://docs.astral.sh/uv/getting-started/installation/) + `pytest` (`pyproject.toml` & `uv.lock`). Install `uv` once before running E2E tests (e.g., Arch/CachyOS: `sudo pacman -S uv`; macOS/Linux: `curl -LsSf https://astral.sh/uv/install.sh | sh`) and run `uv sync` (also invoked automatically by `./scripts/avd_setup.sh`).

```bash
# Tier 1: Host RIME schema & algebra verification (Meson + Ninja, ~5s)
./scripts/rime_verifier_setup.sh          # Check host dependencies (optional --install)
python3 scripts/verify_rime_schemas.py    # or: meson test -C build/rime-verifier --verbose
python3 scripts/verify_rime_schemas.py --schema yaime_luanxu17 --filter ztgm  # Targeted run

# Tier 2: Pure-Kotlin JVM unit tests + host-only Python E2E/footprint/TOML-case unit tests
./gradlew testDebugUnitTest
uv run pytest tests/e2e/unit tests/test_check_footprint.py tests/test_rime_schema_cases.py

# Tier 3: KVM Android 15 (API 35) AVD E2E + visual-loopback suite
./scripts/avd_setup.sh                    # First-time AVD snapshot provisioning + `uv sync`
python3 scripts/avd_ctl.py start
uv run yaime-e2e --scenario all           # Full 39-scenario suite (or: uv run python tests/e2e/run_e2e.py --scenario all)
python3 scripts/avd_ctl.py stop

# Manual targeted runs by scenario, tag, or pytest filter (--skip-install reuses the installed APK):
uv run yaime-e2e --list
uv run yaime-e2e --scenario luanxu17_uniform,cross_popup_2d --skip-install
uv run yaime-e2e --tag english --fail-fast --skip-install
uv run pytest tests/e2e/suites -m "chinese and not slow" -k disambiguation -x --skip-install
```

#### Maintaining RIME Schema Test Cases

All host RIME assertions live as pure data-driven TOML files under `tests/rime_schema/cases/` (`luanxu17.toml`, `luanxu17_regressions.toml`, `en_t9.toml`, `en_qwerty.toml`), so adding or editing cases **does not require recompiling C++ code**:

- `[[candidate]]` — candidate lookup (optional `expected_comment_substr`, `max_rank`, `verify_commit = true`)
- `[[regression]]` — odd-length / BackSpace segmentation guard (`allowed_leading_syllables`, `required_single_char`)
- `[[order]]` — relative ranking assertion (`expected_before` must outrank `expected_after`)
- `[[top_co_present]]` — all `expected_texts` must appear within `max_rank`
- `[[user_dict_delete]]` — user phrase creation, retype visibility, and `delete_candidate()` removal

After editing `.toml` files, run `uv run pytest tests/test_rime_schema_cases.py` and `python3 scripts/verify_rime_schemas.py`. If you modify `tests/rime_schema/src/`, also run `clang-format`, `clang-tidy -p build/rime-verifier`, and an ASan/UBSan build (see `.agents/skills/yaime-rime-verifier/SKILL.md`).

#### Bumping Upstream Dependencies

```bash
# Update iDvel/rime-ice submodule and validate schemas on host
./scripts/update_rime_ice.sh
git add rime-data/upstream-rime-ice && git commit

# Update prebuilt librime: edit ref= in third_party/fcitx5-prebuilt.lock, then:
./scripts/fetch_librime_prebuilt.sh
./gradlew assembleDebug assembleRelease
```

---

### Credits & Open-Source Acknowledgements

YaIME stands on the shoulders of outstanding open-source projects (also viewable in-app under **Settings → 关于与开源许可 → 开源许可与致谢** and in [THIRD_PARTY_LICENSES.md](THIRD_PARTY_LICENSES.md)):

- **Input Engine, Wordlists & Native Libraries**
  - [**RIME (`librime`)**](https://github.com/rime/librime) & [**`librime-lua`**](https://github.com/hchunweiler/librime-lua) — Core input method engine & Lua scripting runtime (BSD-3-Clause)
  - [**Rime-ICE (雾凇拼音 / `iDvel/rime-ice`)**](https://github.com/iDvel/rime-ice) — Built-in Chinese & English dictionaries, OpenCC configs, Lua filters, and emoji mapping table (GPL-3.0)
  - [**`fcitx5-android/prebuilt`**](https://github.com/fcitx5-android/prebuilt) — Prebuilt static Android native dependencies: [**OpenCC**](https://github.com/BYVoid/OpenCC), [**marisa-trie**](https://github.com/s-yata/marisa-trie), [**yaml-cpp**](https://github.com/jbeder/yaml-cpp), [**LevelDB**](https://github.com/google/leveldb), [**glog**](https://github.com/google/glog), [**Boost**](https://www.boost.org/), and [**Lua**](https://www.lua.org/)
  - [**AndroidX**](https://developer.android.com/jetpack/androidx), [**Material Components for Android**](https://github.com/material-components/material-components-android), [**Kotlin**](https://github.com/JetBrains/kotlin) & [**`kotlinx.coroutines`**](https://github.com/Kotlin/kotlinx.coroutines) (Apache-2.0)
- **Color Palette Themes** (MIT License)
  - [**Solarized**](https://github.com/altercation/solarized) by Ethan Schoonover
  - [**Selenized**](https://github.com/jan-warchol/selenized) by Jan Warchoł
  - [**Gruvbox**](https://github.com/morhetz/gruvbox) by Pavel Pertsev (`morhetz`)
  - [**Nord**](https://github.com/nordtheme/nord) by Arctic Ice Studio
  - [**Catppuccin**](https://github.com/catppuccin/catppuccin) (Latte & Mocha) by Catppuccin Org
  - [**Tokyo Night**](https://github.com/enkia/tokyo-night-vscode-theme) / [**tokyonight.nvim**](https://github.com/folke/tokyonight.nvim) by Enkia & Folke Lemaitre
  - [**Rosé Pine**](https://github.com/rose-pine/rose-pine-theme) (Dawn & Main) by Rosé Pine Org

---

### Contributing & License

- **Issues & PRs**: Bug reports, layout proposals, and pull requests are welcome on [GitHub Issues](https://github.com/genzj/YaIME/issues).
- **Release Docs**: [Release Procedure](docs/release/RELEASE_PROCEDURE.md) · [Verifying Releases](docs/release/VERIFYING_RELEASES.md#english) · [Local Release Testing](docs/release/LOCAL_RELEASE_TESTING.md)
- **License**: Distributed under the **GNU General Public License v3.0 (GPL-3.0)** — see [LICENSE](LICENSE) and [THIRD_PARTY_LICENSES.md](THIRD_PARTY_LICENSES.md).
