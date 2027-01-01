"""Host-only unit tests for Fastlane store metadata and F-Droid release config."""
from __future__ import annotations

import re
import struct
import subprocess
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
FASTLANE_ROOT = ROOT / "fastlane" / "metadata" / "android"
GRADLE_FILE = ROOT / "app" / "build.gradle.kts"
LOCK_FILE = ROOT / "third_party" / "fcitx5-prebuilt.lock"
FDROID_RECIPE = ROOT / "docs" / "release" / "fdroid" / "info.genzj.yaime.yml"
SYNC_SCRIPT = ROOT / "scripts" / "release" / "sync_fastlane_changelogs.py"

PNG_SIGNATURE = b"\x89PNG\r\n\x1a\n"


def read_png_dimensions(path: Path) -> tuple[int, int]:
    data = path.read_bytes()
    assert data[:8] == PNG_SIGNATURE, f"{path} is not a valid PNG"
    width, height = struct.unpack(">II", data[16:24])
    return width, height


def read_lock_map() -> dict[str, str]:
    result: dict[str, str] = {}
    for raw in LOCK_FILE.read_text(encoding="utf-8").splitlines():
        line = raw.strip()
        if not line or line.startswith("#") or "=" not in line:
            continue
        k, v = line.split("=", 1)
        result[k.strip()] = v.strip()
    return result


def test_fastlane_locales_and_text_limits() -> None:
    for locale in ("en-US", "zh-CN"):
        locale_dir = FASTLANE_ROOT / locale
        assert locale_dir.is_dir(), f"Missing locale directory {locale_dir}"

        title = (locale_dir / "title.txt").read_text(encoding="utf-8").strip()
        short_desc = (locale_dir / "short_description.txt").read_text(encoding="utf-8").strip()
        full_desc = (locale_dir / "full_description.txt").read_text(encoding="utf-8").strip()

        assert 1 <= len(title) <= 30, f"{locale} title length {len(title)} out of [1..30]"
        assert 1 <= len(short_desc) <= 80, (
            f"{locale} short_description length {len(short_desc)} exceeds 80 chars"
        )
        assert 1 <= len(full_desc) <= 4000, (
            f"{locale} full_description length {len(full_desc)} exceeds 4000 chars"
        )


def test_fastlane_graphics_and_screenshots() -> None:
    images_dir = FASTLANE_ROOT / "en-US" / "images"
    icon = images_dir / "icon.png"
    feature = images_dir / "featureGraphic.png"
    screenshots_dir = images_dir / "phoneScreenshots"

    assert read_png_dimensions(icon) == (512, 512)
    assert read_png_dimensions(feature) == (1024, 500)

    screenshots = sorted(screenshots_dir.glob("*.png"))
    assert len(screenshots) >= 2, "Expected at least 2 phoneScreenshots PNGs"
    for shot in screenshots:
        w, h = read_png_dimensions(shot)
        assert w > 0 and h > 0


def test_fastlane_changelog_sync_check_passes() -> None:
    proc = subprocess.run(
        [sys.executable, str(SYNC_SCRIPT), "--check"],
        cwd=ROOT,
        capture_output=True,
        text=True,
    )
    assert proc.returncode == 0, f"sync_fastlane_changelogs --check failed:\n{proc.stderr}"


def test_fdroid_recipe_matches_lockfile_and_gradle() -> None:
    recipe = FDROID_RECIPE.read_text(encoding="utf-8")
    lock = read_lock_map()
    gradle = GRADLE_FILE.read_text(encoding="utf-8")

    assert "License: GPL-3.0-only" in recipe
    assert "submodules: true" in recipe
    assert "UpdateCheckMode: Tags ^v[0-9]+\\.[0-9]+\\.[0-9]+$" in recipe
    assert "AutoUpdateMode: Version v%v" in recipe

    prebuilder_ref = lock.get("prebuilder_ref")
    assert prebuilder_ref and len(prebuilder_ref) == 40, "lockfile must pin 40-char prebuilder_ref"
    assert f"fcitx5-android-prebuilder@{prebuilder_ref}" in recipe
    assert f"yaimeLibrimeSourceRef=prebuilder:{prebuilder_ref[:12]}" in recipe

    # Verify UpdateCheckData regexes extract defaultVersionCode & defaultVersionName from app/build.gradle.kts
    ucd_match = re.search(r"^UpdateCheckData:\s*(.+)$", recipe, re.MULTILINE)
    assert ucd_match, "Missing UpdateCheckData in F-Droid recipe"
    parts = ucd_match.group(1).strip().split("|")
    assert len(parts) == 4, f"Unexpected UpdateCheckData format: {parts}"
    code_file, code_regex, name_file, name_regex = parts
    assert code_file == "app/build.gradle.kts"
    assert name_file == "app/build.gradle.kts"

    code_m = re.search(code_regex, gradle)
    name_m = re.search(name_regex, gradle)
    assert code_m and code_m.group(1).isdigit(), "UpdateCheckData versionCode regex failed"
    assert name_m and name_m.group(1), "UpdateCheckData versionName regex failed"
