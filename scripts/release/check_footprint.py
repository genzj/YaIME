#!/usr/bin/env python3
"""
YaIME Release Build Size & Flash Disk Usage Verification Tool.

Modes:
  --mode build   Verify release APK(s) and/or AAB against scripts/release/footprint-baseline.json.
                 Aborts if any artifact increases by >= 5.00 MiB (configurable in baseline).
  --mode flash   Simulate post-initialization on-device flash footprint from the built universal
                 release APK (APK + host rime_deployer build + RimeAssetManager pruning) and
                 verify against baseline. Aborts if total flash usage increases by > 10.00 MiB.
  --mode all     Run both build and flash checks.

Baseline update (only after human / release-manager confirmation):
  python3 scripts/release/check_footprint.py --update-baseline \
    --apk-dir app/build/outputs/apk/release \
    --aab app/build/outputs/bundle/release/app-release.aab
"""
from __future__ import annotations

import argparse
import json
import math
import os
import shutil
import subprocess
import sys
import tempfile
import zipfile
from dataclasses import dataclass
from datetime import datetime, timezone
from pathlib import Path
from typing import Any

MIB = 1024 * 1024
DEFAULT_BUILD_MAX_DELTA_BYTES = 5 * MIB    # 5.00 MiB (abort when delta >= threshold)
DEFAULT_FLASH_MAX_DELTA_BYTES = 10 * MIB   # 10.00 MiB (abort when delta > threshold)
APK_TRACKED_FILE_MIN_BYTES = 4 * 1024      # Track APK files >= 4 KiB in baseline for fine diffs

ROOT = Path(__file__).resolve().parent.parent.parent
DEFAULT_BASELINE_PATH = ROOT / "scripts" / "release" / "footprint-baseline.json"
DEFAULT_APK_DIR = ROOT / "app" / "build" / "outputs" / "apk" / "release"
DEFAULT_AAB_PATH = ROOT / "app" / "build" / "outputs" / "bundle" / "release" / "app-release.aab"

# Mirrors RimeAssetManager.REQUIRED_BUILD_ARTIFACTS in app/src/main/java/info/genzj/yaime/rime/RimeAssetManager.kt
REQUIRED_RIME_BUILD_ARTIFACTS = (
    "build/rime_ice.table.bin",
    "build/melt_eng.table.bin",
    "build/yaime_luanxu17.schema.yaml",
)

# Historical on-device reference measured in PR #32 on yaime_api35 AVD
PR32_DEVICE_REFERENCE = {
    "pr": "#32 (perf/reduce-rime-disk-usage)",
    "device": "yaime_api35 (Android 15 x86_64)",
    "universal_apk_mib": 26.94,
    "data_app_dir_mib": 28.63,
    "rime_shared_post_prune_mib": 1.31,
    "rime_user_build_mib": 32.16,
    "rime_ice_table_bin_mib": 27.73,
    "data_data_dir_mib": 33.88,
    "total_on_flash_mib": 62.52,
    "note": (
        "On-device total includes ~1.69 MiB ART oat/odex + ~0.41 MiB empty userdb/prefs "
        "and 4 KiB ext4 block rounding; host verification measures the deterministic "
        "APK + post-deploy rime/shared (post-prune) + rime/user bytes."
    ),
}


def fmt_mib(num_bytes: int) -> str:
    return f"{num_bytes / MIB:.2f} MiB"


def fmt_signed_mib(delta_bytes: int) -> str:
    sign = "+" if delta_bytes >= 0 else "-"
    return f"{sign}{abs(delta_bytes) / MIB:.2f} MiB"


def fmt_signed_bytes(delta_bytes: int) -> str:
    sign = "+" if delta_bytes >= 0 else "-"
    return f"{sign}{abs(delta_bytes):,} B"


def round_mib(num_bytes: int) -> float:
    return round(num_bytes / MIB, 2)


def block_aligned_size(num_bytes: int, block_size: int = 4096) -> int:
    if num_bytes <= 0:
        return 0
    return int(math.ceil(num_bytes / block_size) * block_size)


def categorize_apk_entry(entry_name: str) -> str:
    if entry_name.startswith("lib/"):
        parts = entry_name.split("/")
        return f"lib/{parts[1]}" if len(parts) > 2 else "lib"
    if entry_name.startswith("assets/rime/"):
        parts = entry_name.split("/")
        return f"assets/rime/{parts[2]}" if len(parts) > 3 else "assets/rime/<root>"
    if entry_name.startswith("assets/"):
        parts = entry_name.split("/")
        return f"assets/{parts[1]}" if len(parts) > 2 else "assets/<root>"
    if entry_name.endswith(".dex"):
        return "dex"
    if entry_name.startswith("res/") or entry_name == "resources.arsc":
        return "res"
    if entry_name.startswith("META-INF/"):
        return "meta-inf"
    return "other"


def categorize_aab_entry(entry_name: str) -> str:
    # AAB entries live under base/<dir>/... or BUNDLE-METADATA/...
    if entry_name.startswith("base/"):
        sub = entry_name[len("base/") :]
        if sub.startswith("lib/"):
            parts = sub.split("/")
            return f"base/lib/{parts[1]}" if len(parts) > 2 else "base/lib"
        if sub.startswith("assets/rime/"):
            parts = sub.split("/")
            return f"base/assets/rime/{parts[2]}" if len(parts) > 3 else "base/assets/rime/<root>"
        if sub.startswith("assets/"):
            parts = sub.split("/")
            return f"base/assets/{parts[1]}" if len(parts) > 2 else "base/assets/<root>"
        if sub.startswith("dex/"):
            return "base/dex"
        if sub.startswith("res/") or sub == "resources.pb":
            return "base/res"
        return "base/other"
    if entry_name.startswith("BUNDLE-METADATA/"):
        parts = entry_name.split("/")
        return f"BUNDLE-METADATA/{parts[1]}" if len(parts) > 2 else "BUNDLE-METADATA"
    return "other"


@dataclass
class ArchiveMetrics:
    path: Path
    size_bytes: int
    components: dict[str, int]
    files: dict[str, int]
    native_lib_extracted_bytes: int = 0
    compressed_native_libs: list[str] = None  # type: ignore[assignment]

    def __post_init__(self) -> None:
        if self.compressed_native_libs is None:
            self.compressed_native_libs = []


def analyze_apk(apk_path: Path) -> ArchiveMetrics:
    size_bytes = apk_path.stat().st_size
    components: dict[str, int] = {}
    files: dict[str, int] = {}
    native_lib_extracted_bytes = 0
    compressed_native_libs: list[str] = []

    with zipfile.ZipFile(apk_path, "r") as zf:
        for info in zf.infolist():
            if info.is_dir():
                continue
            cat = categorize_apk_entry(info.filename)
            components[cat] = components.get(cat, 0) + info.compress_size
            files[info.filename] = info.compress_size
            if info.filename.startswith("lib/") and info.filename.endswith(".so"):
                if info.compress_type != zipfile.ZIP_STORED:
                    native_lib_extracted_bytes += info.file_size
                    compressed_native_libs.append(info.filename)

    return ArchiveMetrics(
        path=apk_path,
        size_bytes=size_bytes,
        components=dict(sorted(components.items())),
        files=dict(sorted(files.items())),
        native_lib_extracted_bytes=native_lib_extracted_bytes,
        compressed_native_libs=sorted(compressed_native_libs),
    )


def analyze_aab(aab_path: Path) -> ArchiveMetrics:
    size_bytes = aab_path.stat().st_size
    components: dict[str, int] = {}
    files: dict[str, int] = {}

    with zipfile.ZipFile(aab_path, "r") as zf:
        for info in zf.infolist():
            if info.is_dir():
                continue
            cat = categorize_aab_entry(info.filename)
            components[cat] = components.get(cat, 0) + info.compress_size
            files[info.filename] = info.compress_size

    return ArchiveMetrics(
        path=aab_path,
        size_bytes=size_bytes,
        components=dict(sorted(components.items())),
        files=dict(sorted(files.items())),
    )


def classify_apk_filename(filename: str) -> str | None:
    lower = filename.lower()
    if not lower.endswith(".apk"):
        return None
    if "arm64-v8a" in lower:
        return "arm64-v8a_apk"
    if "armeabi-v7a" in lower:
        return "armeabi-v7a_apk"
    if "x86_64" in lower:
        return "x86_64_apk"
    if "universal" in lower or lower in ("app-release.apk", "app-release-unsigned.apk"):
        return "universal_apk"
    return None


def discover_apks(apk_dir: Path | None, explicit_apk: Path | None) -> dict[str, Path]:
    found: dict[str, Path] = {}
    if explicit_apk is not None:
        if not explicit_apk.is_file():
            raise FileNotFoundError(f"APK not found: {explicit_apk}")
        key = classify_apk_filename(explicit_apk.name) or "universal_apk"
        found[key] = explicit_apk
        return found

    if apk_dir is None or not apk_dir.is_dir():
        return found

    candidates: list[Path] = []
    metadata_file = apk_dir / "output-metadata.json"
    if metadata_file.is_file():
        try:
            meta = json.loads(metadata_file.read_text(encoding="utf-8"))
            for elem in meta.get("elements", []):
                out_name = elem.get("outputFile")
                if out_name:
                    p = apk_dir / out_name
                    if p.is_file():
                        candidates.append(p)
        except (json.JSONDecodeError, OSError):
            candidates = []

    if not candidates:
        candidates = sorted(apk_dir.glob("*.apk"), key=lambda p: p.stat().st_mtime, reverse=True)

    for path in candidates:
        key = classify_apk_filename(path.name)
        if key and key not in found:
            found[key] = path

    return found


def _prune_deployed_dictionary_sources(shared_dir: Path, user_dir: Path) -> None:
    """Exact Python mirror of RimeAssetManager.pruneDeployedDictionarySourcesInternal()."""
    missing = []
    for rel in REQUIRED_RIME_BUILD_ARTIFACTS:
        p = user_dir / rel
        if not p.is_file() or p.stat().st_size <= 0:
            missing.append(rel)
    if missing:
        raise RuntimeError(
            "RIME deployment did not produce required build artifacts: " + ", ".join(missing)
        )

    for dir_name in ("cn_dicts", "en_dicts"):
        target = shared_dir / dir_name
        if target.exists():
            shutil.rmtree(target)

    for dict_file in shared_dir.glob("*.dict.yaml"):
        if dict_file.is_file():
            dict_file.unlink()


@dataclass
class FlashMetrics:
    apk_metrics: ArchiveMetrics
    rime_shared_pre_prune_bytes: int
    rime_shared_post_prune_bytes: int
    rime_user_post_deploy_bytes: int
    rime_shared_components: dict[str, int]
    rime_shared_files: dict[str, int]
    rime_user_files: dict[str, int]
    estimated_block_aligned_total_bytes: int

    @property
    def total_bytes(self) -> int:
        return (
            self.apk_metrics.size_bytes
            + self.apk_metrics.native_lib_extracted_bytes
            + self.rime_shared_post_prune_bytes
            + self.rime_user_post_deploy_bytes
        )


def measure_flash_usage(apk_path: Path, rime_deployer_bin: str = "rime_deployer") -> FlashMetrics:
    deployer = shutil.which(rime_deployer_bin)
    if not deployer:
        raise RuntimeError(
            f"'{rime_deployer_bin}' not found on PATH. Install host librime tools "
            "(e.g. `sudo apt-get install -y librime-bin librime-plugin-lua`)."
        )

    apk_metrics = analyze_apk(apk_path)

    with tempfile.TemporaryDirectory(prefix="yaime_flash_verify_") as tmp:
        tmp_path = Path(tmp)
        shared_dir = tmp_path / "shared"
        user_dir = tmp_path / "user"
        shared_dir.mkdir()
        user_dir.mkdir()

        with zipfile.ZipFile(apk_path, "r") as zf:
            if "assets/rime/rime_files.txt" not in zf.namelist():
                raise RuntimeError(
                    f"Missing assets/rime/rime_files.txt inside {apk_path}; cannot simulate RimeAssetManager."
                )
            manifest_lines = [
                line.strip()
                for line in zf.read("assets/rime/rime_files.txt").decode("utf-8").splitlines()
                if line.strip()
            ]
            for rel in manifest_lines:
                dest = shared_dir / rel
                dest.parent.mkdir(parents=True, exist_ok=True)
                dest.write_bytes(zf.read(f"assets/rime/{rel}"))

        overlay_default = shared_dir / "default.custom.yaml"
        if overlay_default.is_file():
            shutil.copy2(overlay_default, user_dir / "default.custom.yaml")

        pre_prune_bytes = sum(f.stat().st_size for f in shared_dir.rglob("*") if f.is_file())

        proc = subprocess.run(
            [deployer, "--build", str(user_dir), str(shared_dir)],
            capture_output=True,
            text=True,
        )
        if proc.returncode != 0:
            raise RuntimeError(
                f"rime_deployer --build failed (exit {proc.returncode}):\n"
                f"STDOUT:\n{proc.stdout}\nSTDERR:\n{proc.stderr}"
            )

        _prune_deployed_dictionary_sources(shared_dir, user_dir)

        rime_shared_components: dict[str, int] = {}
        rime_shared_files: dict[str, int] = {}
        shared_block_bytes = 0
        for f in sorted(shared_dir.rglob("*")):
            if not f.is_file():
                continue
            rel = f.relative_to(shared_dir).as_posix()
            sz = f.stat().st_size
            rime_shared_files[rel] = sz
            shared_block_bytes += block_aligned_size(sz)
            cat = rel.split("/")[0] if "/" in rel else "<root>"
            rime_shared_components[cat] = rime_shared_components.get(cat, 0) + sz

        rime_user_files: dict[str, int] = {}
        user_block_bytes = 0
        for f in sorted(user_dir.rglob("*")):
            if not f.is_file():
                continue
            rel = f.relative_to(user_dir).as_posix()
            sz = f.stat().st_size
            rime_user_files[rel] = sz
            user_block_bytes += block_aligned_size(sz)

        post_shared_bytes = sum(rime_shared_files.values())
        post_user_bytes = sum(rime_user_files.values())
        est_block_total = (
            block_aligned_size(apk_metrics.size_bytes)
            + block_aligned_size(apk_metrics.native_lib_extracted_bytes)
            + shared_block_bytes
            + user_block_bytes
        )

    return FlashMetrics(
        apk_metrics=apk_metrics,
        rime_shared_pre_prune_bytes=pre_prune_bytes,
        rime_shared_post_prune_bytes=post_shared_bytes,
        rime_user_post_deploy_bytes=post_user_bytes,
        rime_shared_components=dict(sorted(rime_shared_components.items())),
        rime_shared_files=dict(sorted(rime_shared_files.items())),
        rime_user_files=dict(sorted(rime_user_files.items())),
        estimated_block_aligned_total_bytes=est_block_total,
    )


def compute_deltas(
    baseline_map: dict[str, int], current_map: dict[str, int]
) -> list[tuple[str, int, int, int, str]]:
    """Return list of (name, base, curr, delta, tag) sorted by largest delta descending."""
    keys = sorted(set(baseline_map.keys()) | set(current_map.keys()))
    rows: list[tuple[str, int, int, int, str]] = []
    for k in keys:
        base = baseline_map.get(k, 0)
        curr = current_map.get(k, 0)
        delta = curr - base
        if k not in baseline_map:
            tag = "NEW"
        elif k not in current_map:
            tag = "REMOVED"
        else:
            tag = ""
        rows.append((k, base, curr, delta, tag))
    rows.sort(key=lambda r: (-r[3], -r[2], r[0]))
    return rows


def resolve_git_sha() -> str:
    try:
        out = subprocess.check_output(
            ["git", "-C", str(ROOT), "rev-parse", "HEAD"],
            stderr=subprocess.DEVNULL,
            text=True,
        ).strip()
        return out
    except Exception:
        return "unknown"


def load_baseline(path: Path) -> dict[str, Any]:
    if not path.is_file():
        raise FileNotFoundError(
            f"Baseline file not found: {path}. Run with --update-baseline to generate it."
        )
    return json.loads(path.read_text(encoding="utf-8"))


def filter_tracked_files(files_map: dict[str, int], min_bytes: int = APK_TRACKED_FILE_MIN_BYTES) -> dict[str, int]:
    return dict(sorted((k, v) for k, v in files_map.items() if v >= min_bytes))


def update_baseline_file(
    baseline_path: Path,
    apks: dict[str, Path],
    aab_path: Path | None,
    include_flash: bool,
) -> dict[str, Any]:
    existing: dict[str, Any] = {}
    if baseline_path.is_file():
        existing = json.loads(baseline_path.read_text(encoding="utf-8"))

    thresholds = existing.get("thresholds", {})
    build_max_delta = int(thresholds.get("release_build_max_delta_bytes", DEFAULT_BUILD_MAX_DELTA_BYTES))
    flash_max_delta = int(thresholds.get("flash_usage_max_delta_bytes", DEFAULT_FLASH_MAX_DELTA_BYTES))

    artifacts: dict[str, Any] = dict(existing.get("release_build", {}).get("artifacts", {}))
    universal_top_files: dict[str, int] = dict(existing.get("release_build", {}).get("universal_apk_files", {}))

    universal_metrics: ArchiveMetrics | None = None
    for key, apk_path in sorted(apks.items()):
        m = analyze_apk(apk_path)
        entry: dict[str, Any] = {
            "bytes": m.size_bytes,
            "mib": round_mib(m.size_bytes),
            "components": m.components,
        }
        artifacts[key] = entry
        if key == "universal_apk":
            universal_metrics = m
            universal_top_files = filter_tracked_files(m.files)

    if aab_path is not None and aab_path.is_file():
        m = analyze_aab(aab_path)
        artifacts["aab"] = {
            "bytes": m.size_bytes,
            "mib": round_mib(m.size_bytes),
            "components": m.components,
        }

    flash_section: dict[str, Any] = dict(existing.get("flash_usage", {}))
    flash_section["pr32_device_reference"] = PR32_DEVICE_REFERENCE

    if include_flash:
        universal_apk = apks.get("universal_apk")
        if universal_apk is None:
            raise RuntimeError(
                "Cannot update flash baseline without universal APK (provide --apk or --apk-dir)."
            )
        fm = measure_flash_usage(universal_apk)
        universal_metrics = fm.apk_metrics
        universal_top_files = filter_tracked_files(fm.apk_metrics.files)
        artifacts["universal_apk"] = {
            "bytes": fm.apk_metrics.size_bytes,
            "mib": round_mib(fm.apk_metrics.size_bytes),
            "components": fm.apk_metrics.components,
        }
        flash_section["host_deterministic"] = {
            "total_bytes": fm.total_bytes,
            "total_mib": round_mib(fm.total_bytes),
            "estimated_block_aligned_total_bytes": fm.estimated_block_aligned_total_bytes,
            "estimated_block_aligned_total_mib": round_mib(fm.estimated_block_aligned_total_bytes),
            "universal_apk_bytes": fm.apk_metrics.size_bytes,
            "native_lib_extracted_bytes": fm.apk_metrics.native_lib_extracted_bytes,
            "rime_shared_post_prune_bytes": fm.rime_shared_post_prune_bytes,
            "rime_user_post_deploy_bytes": fm.rime_user_post_deploy_bytes,
            "rime_shared_pre_prune_bytes": fm.rime_shared_pre_prune_bytes,
            "apk_components": fm.apk_metrics.components,
            "rime_shared_components": fm.rime_shared_components,
            "rime_shared_files": fm.rime_shared_files,
            "rime_user_files": fm.rime_user_files,
        }

    data = {
        "schema_version": 1,
        "captured_at_commit": resolve_git_sha(),
        "captured_at_utc": datetime.now(timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ"),
        "thresholds": {
            "release_build_max_delta_bytes": build_max_delta,
            "release_build_max_delta_mib": round_mib(build_max_delta),
            "release_build_operator": ">=",
            "flash_usage_max_delta_bytes": flash_max_delta,
            "flash_usage_max_delta_mib": round_mib(flash_max_delta),
            "flash_usage_operator": ">",
        },
        "release_build": {
            "artifacts": dict(sorted(artifacts.items())),
            "universal_apk_files": universal_top_files,
        },
        "flash_usage": flash_section,
    }

    baseline_path.parent.mkdir(parents=True, exist_ok=True)
    baseline_path.write_text(json.dumps(data, indent=2, sort_keys=False) + "\n", encoding="utf-8")
    return data


def render_table(headers: list[str], rows: list[list[str]], right_align: set[int]) -> str:
    widths = [len(h) for h in headers]
    for row in rows:
        for idx, cell in enumerate(row):
            widths[idx] = max(widths[idx], len(cell))

    def fmt_row(cols: list[str]) -> str:
        parts = []
        for idx, cell in enumerate(cols):
            if idx in right_align:
                parts.append(cell.rjust(widths[idx]))
            else:
                parts.append(cell.ljust(widths[idx]))
        return "  ".join(parts)

    lines = [fmt_row(headers), "  ".join("-" * w for w in widths)]
    for row in rows:
        lines.append(fmt_row(row))
    return "\n".join(lines)


def render_md_table(headers: list[str], rows: list[list[str]], right_align: set[int]) -> str:
    lines = [
        "| " + " | ".join(headers) + " |",
        "| " + " | ".join("---:" if i in right_align else "---" for i in range(len(headers))) + " |",
    ]
    for row in rows:
        lines.append("| " + " | ".join(row) + " |")
    return "\n".join(lines)


def verify_build_sizes(
    baseline: dict[str, Any],
    apks: dict[str, Path],
    aab_path: Path | None,
    baseline_path: Path,
) -> tuple[bool, str, str, dict[str, Any]]:
    thresholds = baseline.get("thresholds", {})
    max_delta = int(thresholds.get("release_build_max_delta_bytes", DEFAULT_BUILD_MAX_DELTA_BYTES))
    base_artifacts = baseline.get("release_build", {}).get("artifacts", {})
    base_universal_files = baseline.get("release_build", {}).get("universal_apk_files", {})

    checked: list[tuple[str, Path, ArchiveMetrics]] = []
    for key, path in sorted(apks.items()):
        checked.append((key, path, analyze_apk(path)))
    if aab_path is not None and aab_path.is_file():
        checked.append(("aab", aab_path, analyze_aab(aab_path)))

    if not checked:
        raise RuntimeError(
            "No release APK or AAB found to verify. Build a release artifact first or pass --apk-dir / --aab."
        )

    passed = True
    summary_rows: list[list[str]] = []
    failures: list[tuple[str, int, int, int, ArchiveMetrics]] = []
    json_artifacts: dict[str, Any] = {}

    for key, path, metrics in checked:
        base_entry = base_artifacts.get(key)
        if base_entry is None:
            passed = False
            summary_rows.append([
                key,
                path.name,
                "MISSING",
                fmt_mib(metrics.size_bytes),
                "N/A",
                "FAIL (no baseline)",
            ])
            json_artifacts[key] = {
                "file": path.name,
                "baseline_bytes": None,
                "current_bytes": metrics.size_bytes,
                "delta_bytes": None,
                "status": "MISSING_BASELINE",
            }
            continue

        base_bytes = int(base_entry["bytes"])
        delta = metrics.size_bytes - base_bytes
        breached = delta >= max_delta
        if breached:
            passed = False
            failures.append((key, base_bytes, metrics.size_bytes, delta, metrics))
        status = "FAIL (>= limit)" if breached else "PASS"
        summary_rows.append([
            key,
            path.name,
            fmt_mib(base_bytes),
            fmt_mib(metrics.size_bytes),
            f"{fmt_signed_mib(delta)} ({fmt_signed_bytes(delta)})",
            status,
        ])
        json_artifacts[key] = {
            "file": path.name,
            "baseline_bytes": base_bytes,
            "current_bytes": metrics.size_bytes,
            "delta_bytes": delta,
            "status": "FAIL" if breached else "PASS",
            "components": metrics.components,
        }

    text_lines = [
        "=== YaIME Release Build Size Check ===",
        f"Baseline: {baseline_path} (commit {baseline.get('captured_at_commit', 'unknown')[:12]})",
        f"Threshold: abort if delta >= {fmt_mib(max_delta)} ({max_delta:,} B)",
        "",
        render_table(
            ["Artifact", "File", "Baseline", "Current", "Delta", "Status"],
            summary_rows,
            {2, 3, 4},
        ),
    ]

    md_lines = [
        "### YaIME Release Build Size Check",
        f"- **Baseline commit:** `{baseline.get('captured_at_commit', 'unknown')[:12]}` (`{baseline_path.name}`)",
        f"- **Guardrail:** abort if delta `>= {fmt_mib(max_delta)}` (`{max_delta:,} B`)",
        "",
        render_md_table(
            ["Artifact", "File", "Baseline", "Current", "Delta", "Status"],
            summary_rows,
            {2, 3, 4},
        ),
    ]

    # Show component breakdown for every failing artifact, OR for universal_apk / first artifact when passing
    detail_targets = [(k, m) for k, _, _, _, m in failures]
    if not detail_targets:
        for k, _, m in checked:
            if k == "universal_apk":
                detail_targets = [(k, m)]
                break
        if not detail_targets:
            detail_targets = [(checked[0][0], checked[0][2])]

    for key, metrics in detail_targets:
        base_comps = base_artifacts.get(key, {}).get("components", {})
        comp_deltas = compute_deltas(base_comps, metrics.components)
        if not passed:
            comp_rows = [
                [
                    f"{name}" + (f" [{tag}]" if tag else ""),
                    fmt_mib(b),
                    fmt_mib(c),
                    f"{fmt_signed_mib(d)} ({fmt_signed_bytes(d)})",
                ]
                for name, b, c, d, tag in comp_deltas[:15]
            ]
            text_lines += [
                "",
                f"Component Delta Breakdown for {key} (sorted by largest increase):",
                render_table(["Component", "Baseline", "Current", "Delta"], comp_rows, {1, 2, 3}),
            ]
            md_lines += [
                "",
                f"#### Component Delta Breakdown (`{key}`)",
                render_md_table(["Component", "Baseline", "Current", "Delta"], comp_rows, {1, 2, 3}),
            ]

            if key == "universal_apk" and base_universal_files:
                file_deltas = compute_deltas(base_universal_files, filter_tracked_files(metrics.files))
                top_growing = [r for r in file_deltas if r[3] > 0][:15]
                if top_growing:
                    file_rows = [
                        [
                            f"{name}" + (f" [{tag}]" if tag else ""),
                            fmt_mib(b),
                            fmt_mib(c),
                            f"{fmt_signed_mib(d)} ({fmt_signed_bytes(d)})",
                        ]
                        for name, b, c, d, tag in top_growing
                    ]
                    text_lines += [
                        "",
                        "Top Growing Individual Files inside universal_apk:",
                        render_table(["APK Entry", "Baseline", "Current", "Delta"], file_rows, {1, 2, 3}),
                    ]
                    md_lines += [
                        "",
                        "#### Top Growing Files (`universal_apk`)",
                        render_md_table(["APK Entry", "Baseline", "Current", "Delta"], file_rows, {1, 2, 3}),
                    ]

    if not passed:
        text_lines += [
            "",
            "ABORT: Release build size increased by >= "
            f"{fmt_mib(max_delta)} ({max_delta:,} B) compared to baseline!",
            "Confirmation required before proceeding:",
            "  1. Investigate the top growing components/files above and fix any unintended size regression, OR",
            "  2. After developer/release-manager confirmation, update the baseline file:",
            "       python3 scripts/release/check_footprint.py --update-baseline "
            "--apk-dir app/build/outputs/apk/release "
            "[--aab app/build/outputs/bundle/release/app-release.aab]",
            f"     and commit the updated {baseline_path.relative_to(ROOT) if baseline_path.is_relative_to(ROOT) else baseline_path}.",
        ]
        md_lines += [
            "",
            f"> **ABORT:** Release build size delta reached/exceeded `{fmt_mib(max_delta)}`. "
            "Confirm whether this growth is expected, then either fix the regression or raise a commit updating "
            f"`{baseline_path.relative_to(ROOT) if baseline_path.is_relative_to(ROOT) else baseline_path}`.",
        ]
    else:
        text_lines += ["", "PASS: All checked release artifacts are within the build size budget."]

    return passed, "\n".join(text_lines), "\n".join(md_lines), {
        "passed": passed,
        "max_delta_bytes": max_delta,
        "artifacts": json_artifacts,
    }


def verify_flash_usage(
    baseline: dict[str, Any],
    universal_apk: Path,
    baseline_path: Path,
) -> tuple[bool, str, str, dict[str, Any]]:
    thresholds = baseline.get("thresholds", {})
    max_delta = int(thresholds.get("flash_usage_max_delta_bytes", DEFAULT_FLASH_MAX_DELTA_BYTES))
    flash_base = baseline.get("flash_usage", {}).get("host_deterministic")
    if not flash_base:
        raise RuntimeError(
            f"Baseline {baseline_path} is missing flash_usage.host_deterministic. "
            "Run with --update-baseline to initialize it."
        )

    fm = measure_flash_usage(universal_apk)
    base_total = int(flash_base["total_bytes"])
    total_delta = fm.total_bytes - base_total
    passed = total_delta <= max_delta

    bucket_specs = [
        ("Release APK (universal)", int(flash_base["universal_apk_bytes"]), fm.apk_metrics.size_bytes),
        (
            "Native lib extraction (compressed .so)",
            int(flash_base.get("native_lib_extracted_bytes", 0)),
            fm.apk_metrics.native_lib_extracted_bytes,
        ),
        (
            "RIME shared/ (post-prune)",
            int(flash_base["rime_shared_post_prune_bytes"]),
            fm.rime_shared_post_prune_bytes,
        ),
        (
            "RIME user/ (post-deploy compiled)",
            int(flash_base["rime_user_post_deploy_bytes"]),
            fm.rime_user_post_deploy_bytes,
        ),
        ("TOTAL deterministic flash", base_total, fm.total_bytes),
    ]
    bucket_rows = []
    for label, b, c in bucket_specs:
        d = c - b
        share = f"{(d / total_delta * 100):.1f}%" if total_delta != 0 and label != "TOTAL deterministic flash" else "-"
        bucket_rows.append([
            label,
            fmt_mib(b),
            fmt_mib(c),
            f"{fmt_signed_mib(d)} ({fmt_signed_bytes(d)})",
            share,
        ])

    # Unified component-level diff across APK categories, RIME shared categories, and RIME user files
    base_unified: dict[str, int] = {}
    curr_unified: dict[str, int] = {}
    for k, v in flash_base.get("apk_components", {}).items():
        base_unified[f"apk:{k}"] = int(v)
    for k, v in fm.apk_metrics.components.items():
        curr_unified[f"apk:{k}"] = int(v)
    if int(flash_base.get("native_lib_extracted_bytes", 0)) > 0 or fm.apk_metrics.native_lib_extracted_bytes > 0:
        base_unified["flash:native_lib_extracted"] = int(flash_base.get("native_lib_extracted_bytes", 0))
        curr_unified["flash:native_lib_extracted"] = fm.apk_metrics.native_lib_extracted_bytes
    for k, v in flash_base.get("rime_shared_components", {}).items():
        base_unified[f"rime/shared:{k}"] = int(v)
    for k, v in fm.rime_shared_components.items():
        curr_unified[f"rime/shared:{k}"] = int(v)
    for k, v in flash_base.get("rime_user_files", {}).items():
        base_unified[f"rime/user:{k}"] = int(v)
    for k, v in fm.rime_user_files.items():
        curr_unified[f"rime/user:{k}"] = int(v)

    unified_deltas = compute_deltas(base_unified, curr_unified)
    comp_rows = [
        [
            f"{name}" + (f" [{tag}]" if tag else ""),
            fmt_mib(b),
            fmt_mib(c),
            f"{fmt_signed_mib(d)} ({fmt_signed_bytes(d)})",
        ]
        for name, b, c, d, tag in unified_deltas[:20]
    ]

    # Fine-grained file-level diff across APK files, RIME shared files, and RIME user files
    base_files_all: dict[str, int] = {}
    curr_files_all: dict[str, int] = {}
    for k, v in baseline.get("release_build", {}).get("universal_apk_files", {}).items():
        base_files_all[f"apk:{k}"] = int(v)
    for k, v in filter_tracked_files(fm.apk_metrics.files).items():
        curr_files_all[f"apk:{k}"] = int(v)
    for k, v in flash_base.get("rime_shared_files", {}).items():
        base_files_all[f"rime/shared:{k}"] = int(v)
    for k, v in fm.rime_shared_files.items():
        curr_files_all[f"rime/shared:{k}"] = int(v)
    for k, v in flash_base.get("rime_user_files", {}).items():
        base_files_all[f"rime/user:{k}"] = int(v)
    for k, v in fm.rime_user_files.items():
        curr_files_all[f"rime/user:{k}"] = int(v)

    file_deltas = compute_deltas(base_files_all, curr_files_all)
    top_growing_files = [r for r in file_deltas if r[3] > 0][:15]
    top_shrinking_files = sorted([r for r in file_deltas if r[3] < 0], key=lambda r: r[3])[:5]

    pr32 = baseline.get("flash_usage", {}).get("pr32_device_reference", PR32_DEVICE_REFERENCE)
    pre_prune_base = int(flash_base.get("rime_shared_pre_prune_bytes", 0))
    pre_prune_delta = fm.rime_shared_pre_prune_bytes - pre_prune_base

    status_word = "PASS" if passed else "FAIL (EXCEEDS +10.00 MiB LIMIT)"
    headroom = max_delta - total_delta

    text_lines = [
        "=== YaIME Flash Disk Usage Verification ===",
        f"APK: {universal_apk}",
        f"Baseline: {baseline_path} (commit {baseline.get('captured_at_commit', 'unknown')[:12]})",
        f"Threshold: abort if flash delta > {fmt_mib(max_delta)} ({max_delta:,} B)",
        f"Result: {status_word} | Total: {fmt_mib(fm.total_bytes)} (delta {fmt_signed_mib(total_delta)}, "
        f"headroom {fmt_signed_mib(headroom)})",
        f"Informational: 4 KiB block-aligned estimate = {fmt_mib(fm.estimated_block_aligned_total_bytes)} | "
        f"First-launch pre-prune rime/shared peak = {fmt_mib(fm.rime_shared_pre_prune_bytes)} "
        f"({fmt_signed_mib(pre_prune_delta)}) | "
        f"PR #32 on-device reference ({pr32.get('device', 'yaime_api35')}) = {pr32.get('total_on_flash_mib', 62.52):.2f} MiB",
        "",
        "Flash Usage Summary:",
        render_table(
            ["Bucket", "Baseline", "Current", "Delta", "% of Total Delta"],
            bucket_rows,
            {1, 2, 3, 4},
        ),
        "",
        "Component Breakdown (sorted by largest increase):",
        render_table(["Component", "Baseline", "Current", "Delta"], comp_rows, {1, 2, 3}),
    ]

    if fm.apk_metrics.compressed_native_libs:
        text_lines += [
            "",
            "WARNING: Compressed native libraries detected in APK (violates useLegacyPackaging=false; "
            "Android will extract them onto flash):",
            "  " + ", ".join(fm.apk_metrics.compressed_native_libs),
        ]

    if top_growing_files:
        file_rows = [
            [
                f"{name}" + (f" [{tag}]" if tag else ""),
                fmt_mib(b),
                fmt_mib(c),
                f"{fmt_signed_mib(d)} ({fmt_signed_bytes(d)})",
            ]
            for name, b, c, d, tag in top_growing_files
        ]
        text_lines += [
            "",
            "Top Individual File Increases (APK + deployed RIME):",
            render_table(["File", "Baseline", "Current", "Delta"], file_rows, {1, 2, 3}),
        ]

    if top_shrinking_files:
        shrink_rows = [
            [
                f"{name}" + (f" [{tag}]" if tag else ""),
                fmt_mib(b),
                fmt_mib(c),
                f"{fmt_signed_mib(d)} ({fmt_signed_bytes(d)})",
            ]
            for name, b, c, d, tag in top_shrinking_files
        ]
        text_lines += [
            "",
            "Largest File Decreases:",
            render_table(["File", "Baseline", "Current", "Delta"], shrink_rows, {1, 2, 3}),
        ]

    md_lines = [
        "## YaIME Flash Disk Usage Verification",
        f"- **Status:** {'✅ PASS' if passed else '❌ FAIL — EXCEEDS LIMIT'}",
        f"- **Commit under test:** `{resolve_git_sha()[:12]}`",
        f"- **Baseline commit:** `{baseline.get('captured_at_commit', 'unknown')[:12]}` (`{baseline_path.name}`)",
        f"- **Total deterministic flash:** `{fmt_mib(fm.total_bytes)}` vs baseline `{fmt_mib(base_total)}` "
        f"(**`{fmt_signed_mib(total_delta)}`** / `{fmt_signed_bytes(total_delta)}`, limit `<= +{fmt_mib(max_delta)}`)",
        f"- **Estimated 4 KiB block-aligned flash:** `{fmt_mib(fm.estimated_block_aligned_total_bytes)}` "
        f"(PR #32 on-device reference on `{pr32.get('device', 'yaime_api35')}`: `{pr32.get('total_on_flash_mib', 62.52):.2f} MiB` including ART `oat/` + `userdb`)",
        f"- **First-launch pre-prune peak (`rime/shared/`):** `{fmt_mib(fm.rime_shared_pre_prune_bytes)}` (`{fmt_signed_mib(pre_prune_delta)}`)",
        "",
        "### Major Flash Buckets",
        render_md_table(
            ["Bucket", "Baseline", "Current", "Delta", "% of Total Delta"],
            bucket_rows,
            {1, 2, 3, 4},
        ),
        "",
        "### Component Breakdown (sorted by largest increase)",
        render_md_table(["Component", "Baseline", "Current", "Delta"], comp_rows, {1, 2, 3}),
    ]

    if top_growing_files:
        file_rows = [
            [
                f"`{name}`" + (f" ({tag})" if tag else ""),
                fmt_mib(b),
                fmt_mib(c),
                f"{fmt_signed_mib(d)} ({fmt_signed_bytes(d)})",
            ]
            for name, b, c, d, tag in top_growing_files
        ]
        md_lines += [
            "",
            "### Top Individual File Increases",
            render_md_table(["File", "Baseline", "Current", "Delta"], file_rows, {1, 2, 3}),
        ]

    if not passed:
        top3 = [
            f"{name} ({fmt_signed_mib(d)})"
            for name, _, _, d, _ in unified_deltas[:3]
            if d > 0
        ]
        top3_str = ", ".join(top3) if top3 else "see table above"
        rel_baseline = baseline_path.relative_to(ROOT) if baseline_path.is_relative_to(ROOT) else baseline_path
        text_lines += [
            "",
            f"ABORT: Flash disk usage increased by {fmt_signed_mib(total_delta)} "
            f"(exceeds +{fmt_mib(max_delta)} / {max_delta:,} B limit)!",
            f"Top contributing components: {top3_str}",
            "Release manager confirmation required:",
            "  A new commit must be raised to either:",
            "    1. Fix the flash disk usage regression in the components listed above, OR",
            "    2. Update the committed baseline after explicit confirmation:",
            "         ./gradlew bundleRelease -PyaimeOfficialRelease=true",
            "         ./gradlew assembleRelease -PyaimeOfficialRelease=true -PyaimeEnableAbiSplits=true",
            "         python3 scripts/release/check_footprint.py --update-baseline "
            "--apk-dir app/build/outputs/apk/release "
            "--aab app/build/outputs/bundle/release/app-release.aab",
            f"       and commit {rel_baseline}.",
        ]
        md_lines += [
            "",
            f"> **ABORT — Release Manager Confirmation Required:** Flash disk usage increased by **`{fmt_signed_mib(total_delta)}`**, "
            f"exceeding the `+{fmt_mib(max_delta)}` limit. Top contributors: **{top3_str}**. "
            f"Raise a new commit to either fix the regression or update `{rel_baseline}`.",
        ]

    return passed, "\n".join(text_lines), "\n".join(md_lines), {
        "passed": passed,
        "max_delta_bytes": max_delta,
        "baseline_total_bytes": base_total,
        "current_total_bytes": fm.total_bytes,
        "delta_bytes": total_delta,
        "estimated_block_aligned_total_bytes": fm.estimated_block_aligned_total_bytes,
        "rime_shared_pre_prune_bytes": fm.rime_shared_pre_prune_bytes,
        "buckets": {
            "universal_apk_bytes": fm.apk_metrics.size_bytes,
            "native_lib_extracted_bytes": fm.apk_metrics.native_lib_extracted_bytes,
            "rime_shared_post_prune_bytes": fm.rime_shared_post_prune_bytes,
            "rime_user_post_deploy_bytes": fm.rime_user_post_deploy_bytes,
        },
        "top_component_deltas": [
            {"component": n, "baseline_bytes": b, "current_bytes": c, "delta_bytes": d, "tag": t}
            for n, b, c, d, t in unified_deltas[:20]
        ],
        "top_file_increases": [
            {"file": n, "baseline_bytes": b, "current_bytes": c, "delta_bytes": d, "tag": t}
            for n, b, c, d, t in top_growing_files
        ],
    }


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(
        description="Verify YaIME release build sizes and post-deploy flash disk usage against baseline."
    )
    parser.add_argument(
        "--mode",
        choices=("build", "flash", "all"),
        default="build",
        help="Verification mode: 'build' (APK/AAB size >= 5 MiB gate), 'flash' (flash > 10 MiB gate), or 'all'.",
    )
    parser.add_argument(
        "--baseline",
        type=Path,
        default=DEFAULT_BASELINE_PATH,
        help=f"Path to footprint baseline JSON (default: {DEFAULT_BASELINE_PATH}).",
    )
    parser.add_argument(
        "--apk-dir",
        type=Path,
        default=None,
        help="Directory containing release APK(s) (defaults to app/build/outputs/apk/release if needed).",
    )
    parser.add_argument(
        "--apk",
        type=Path,
        default=None,
        help="Explicit release APK path (overrides --apk-dir discovery).",
    )
    parser.add_argument(
        "--aab",
        type=Path,
        default=None,
        help="Optional release AAB path to verify or include in baseline update.",
    )
    parser.add_argument(
        "--update-baseline",
        action="store_true",
        help="Measure current artifacts/flash usage and overwrite the baseline JSON file.",
    )
    parser.add_argument(
        "--skip-flash-update",
        action="store_true",
        help="When using --update-baseline, update only release artifact sizes without running rime_deployer.",
    )
    parser.add_argument(
        "--github-step-summary",
        action="store_true",
        help="Append Markdown report to $GITHUB_STEP_SUMMARY if set.",
    )
    parser.add_argument(
        "--markdown-out",
        type=Path,
        default=None,
        help="Write Markdown report to the given file path.",
    )
    parser.add_argument(
        "--json-out",
        type=Path,
        default=None,
        help="Write structured JSON report to the given file path.",
    )
    args = parser.parse_args(argv)

    apk_dir = args.apk_dir
    if apk_dir is None and args.apk is None and args.aab is None:
        apk_dir = DEFAULT_APK_DIR

    apks = discover_apks(apk_dir, args.apk)

    if args.update_baseline:
        aab_path = args.aab if args.aab is not None else (DEFAULT_AAB_PATH if DEFAULT_AAB_PATH.is_file() else None)
        include_flash = (not args.skip_flash_update) and ("universal_apk" in apks)
        data = update_baseline_file(args.baseline, apks, aab_path, include_flash=include_flash)
        print(f"Updated baseline: {args.baseline}")
        print(f"  Commit: {data['captured_at_commit']}")
        for art_key, art_val in data["release_build"]["artifacts"].items():
            print(f"  {art_key:18s}: {fmt_mib(art_val['bytes'])} ({art_val['bytes']:,} B)")
        host_flash = data.get("flash_usage", {}).get("host_deterministic")
        if host_flash:
            print(
                f"  {'flash_total':18s}: {fmt_mib(host_flash['total_bytes'])} "
                f"({host_flash['total_bytes']:,} B) "
                f"[APK {fmt_mib(host_flash['universal_apk_bytes'])} + "
                f"shared {fmt_mib(host_flash['rime_shared_post_prune_bytes'])} + "
                f"user {fmt_mib(host_flash['rime_user_post_deploy_bytes'])}]"
            )
        return 0

    baseline = load_baseline(args.baseline)
    overall_pass = True
    text_sections: list[str] = []
    md_sections: list[str] = []
    json_report: dict[str, Any] = {"mode": args.mode, "baseline": str(args.baseline)}

    if args.mode in ("build", "all"):
        b_pass, b_text, b_md, b_json = verify_build_sizes(baseline, apks, args.aab, args.baseline)
        overall_pass = overall_pass and b_pass
        text_sections.append(b_text)
        md_sections.append(b_md)
        json_report["build"] = b_json

    if args.mode in ("flash", "all"):
        universal_apk = apks.get("universal_apk")
        if universal_apk is None:
            raise RuntimeError(
                "Flash usage verification requires the universal release APK "
                "(pass --apk <path> or --apk-dir <dir> containing app-release.apk / app-universal-release*.apk)."
            )
        f_pass, f_text, f_md, f_json = verify_flash_usage(baseline, universal_apk, args.baseline)
        overall_pass = overall_pass and f_pass
        text_sections.append(f_text)
        md_sections.append(f_md)
        json_report["flash"] = f_json

    full_text = "\n\n".join(text_sections)
    full_md = "\n\n".join(md_sections) + "\n"
    json_report["passed"] = overall_pass

    print(full_text)

    if args.markdown_out is not None:
        args.markdown_out.parent.mkdir(parents=True, exist_ok=True)
        args.markdown_out.write_text(full_md, encoding="utf-8")

    if args.github_step_summary:
        summary_path = os.environ.get("GITHUB_STEP_SUMMARY")
        if summary_path:
            with open(summary_path, "a", encoding="utf-8") as fh:
                fh.write(full_md)

    if args.json_out is not None:
        args.json_out.parent.mkdir(parents=True, exist_ok=True)
        args.json_out.write_text(json.dumps(json_report, indent=2) + "\n", encoding="utf-8")

    return 0 if overall_pass else 1


if __name__ == "__main__":
    try:
        sys.exit(main())
    except Exception as exc:
        print(f"Error: {exc}", file=sys.stderr)
        sys.exit(2)
