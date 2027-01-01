#!/usr/bin/env python3
"""
Synchronize and validate Fastlane per-ABI changelog symlinks for YaIME.

YaIME uses deterministic ABI versionCode offsets:
  - <base>0 : universal / Play AAB (canonical source changelog file)
  - <base>1 : armeabi-v7a (relative symlink -> <base>0.txt)
  - <base>2 : arm64-v8a   (relative symlink -> <base>0.txt)
  - <base>3 : x86_64      (relative symlink -> <base>0.txt)

Usage:
  python3 scripts/release/sync_fastlane_changelogs.py
  python3 scripts/release/sync_fastlane_changelogs.py --check
  python3 scripts/release/sync_fastlane_changelogs.py --base-version-code 20261231
"""
from __future__ import annotations

import argparse
import os
import re
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent.parent
GRADLE_FILE = ROOT / "app" / "build.gradle.kts"
FASTLANE_ROOT = ROOT / "fastlane" / "metadata" / "android"
ABI_OFFSETS = (1, 2, 3)
MAX_CHANGELOG_CHARS = 500


def read_default_version_code(gradle_file: Path = GRADLE_FILE) -> int:
    text = gradle_file.read_text(encoding="utf-8")
    match = re.search(r"^\s*val\s+defaultVersionCode\s*=\s*(\d+)\s*$", text, re.MULTILINE)
    if not match:
        raise ValueError(f"Could not find 'val defaultVersionCode = <int>' in {gradle_file}")
    return int(match.group(1))


def sync_locale_changelogs(locale_dir: Path, base_code: int, check_only: bool) -> list[str]:
    errors: list[str] = []
    changelogs_dir = locale_dir / "changelogs"
    canonical_name = f"{base_code * 10}.txt"
    canonical_path = changelogs_dir / canonical_name

    if not canonical_path.is_file():
        errors.append(f"Missing canonical changelog: {canonical_path}")
        return errors

    content = canonical_path.read_text(encoding="utf-8").strip()
    if not content:
        errors.append(f"Empty changelog: {canonical_path}")
    elif len(content) > MAX_CHANGELOG_CHARS:
        errors.append(
            f"Changelog exceeds {MAX_CHANGELOG_CHARS} chars ({len(content)}): {canonical_path}"
        )

    for offset in ABI_OFFSETS:
        link_path = changelogs_dir / f"{base_code * 10 + offset}.txt"
        if check_only:
            if not link_path.is_symlink():
                errors.append(f"Missing or non-symlink ABI changelog: {link_path}")
            elif os.readlink(link_path) != canonical_name:
                errors.append(
                    f"Wrong symlink target for {link_path}: {os.readlink(link_path)} != {canonical_name}"
                )
        else:
            if link_path.exists() or link_path.is_symlink():
                link_path.unlink()
            os.symlink(canonical_name, link_path)

    return errors


def main() -> int:
    parser = argparse.ArgumentParser(description="Sync/validate Fastlane per-ABI changelog symlinks.")
    parser.add_argument(
        "--base-version-code",
        type=int,
        default=None,
        help="Base versionCode (defaults to defaultVersionCode in app/build.gradle.kts)",
    )
    parser.add_argument(
        "--check",
        action="store_true",
        help="Validate only without modifying files",
    )
    args = parser.parse_args()

    base_code = args.base_version_code or read_default_version_code()
    if not FASTLANE_ROOT.is_dir():
        print(f"Error: Missing Fastlane metadata directory: {FASTLANE_ROOT}", file=sys.stderr)
        return 1

    locales = sorted(p for p in FASTLANE_ROOT.iterdir() if p.is_dir())
    if not locales:
        print(f"Error: No locale directories under {FASTLANE_ROOT}", file=sys.stderr)
        return 1

    all_errors: list[str] = []
    for locale_dir in locales:
        all_errors.extend(sync_locale_changelogs(locale_dir, base_code, check_only=args.check))

    if all_errors:
        for err in all_errors:
            print(f"Error: {err}", file=sys.stderr)
        return 1

    action = "Verified" if args.check else "Synchronized"
    print(
        f"{action} Fastlane changelogs for baseVersionCode={base_code} "
        f"({base_code * 10} -> +{','.join(str(o) for o in ABI_OFFSETS)}) across "
        f"{', '.join(p.name for p in locales)}"
    )
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
