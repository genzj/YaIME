#!/usr/bin/env python3
"""
Host-side verification orchestrator for YaIME Rime-ICE overlay schemas.

Builds (via Meson + Ninja) and runs the standalone C++17 verifier under
tests/rime_schema/ against data-driven TOML cases in tests/rime_schema/cases/.
Stages upstream rime-ice + yaime-overlay into a temp directory, runs
rime_deployer --build, verifies Pass 1 (raw dict sources present), prunes raw
dict sources to mirror RimeAssetManager, and verifies Pass 2 (--no-full-check).
"""
from __future__ import annotations

import argparse
import shutil
import subprocess
import sys
import tempfile
from pathlib import Path
from typing import Sequence

ROOT = Path(__file__).resolve().parent.parent
UPSTREAM = ROOT / "rime-data" / "upstream-rime-ice"
OVERLAY = ROOT / "rime-data" / "yaime-overlay"
VERIFIER_SRC_DIR = ROOT / "tests" / "rime_schema"
DEFAULT_BUILD_DIR = ROOT / "build" / "rime-verifier"
DEFAULT_CASES_DIR = VERIFIER_SRC_DIR / "cases"
VERIFIER_BIN_NAME = "yaime_rime_verifier"

UPSTREAM_DIRS = ("cn_dicts", "en_dicts", "opencc", "lua")
UPSTREAM_FILES = (
    "default.yaml",
    "rime_ice.dict.yaml",
    "melt_eng.dict.yaml",
    "symbols_v.yaml",
    "custom_phrase.txt",
)
# Match app/build.gradle.kts prepareRimeAssets exclusions
EXCLUDED_UPSTREAM_FILES = (
    "cn_dicts/tencent.dict.yaml",
    "cn_dicts/41448.dict.yaml",
    "en_dicts/cn_en_abc.txt",
    "en_dicts/cn_en_double_pinyin.txt",
    "en_dicts/cn_en_flypy.txt",
    "en_dicts/cn_en_jiajia.txt",
    "en_dicts/cn_en_mspy.txt",
    "en_dicts/cn_en_sogou.txt",
    "en_dicts/cn_en_ziguang.txt",
)


def stage_rime_dir(target: Path, upstream: Path = UPSTREAM, overlay: Path = OVERLAY) -> None:
    if not upstream.exists():
        raise RuntimeError(f"Upstream rime-ice missing at {upstream}")
    for rel in UPSTREAM_DIRS:
        src = upstream / rel
        if src.exists():
            shutil.copytree(src, target / rel, dirs_exist_ok=True)
    for excluded in EXCLUDED_UPSTREAM_FILES:
        excluded_path = target / excluded
        if excluded_path.exists():
            excluded_path.unlink()
    for rel in UPSTREAM_FILES:
        src = upstream / rel
        if src.exists():
            shutil.copy2(src, target / rel)
    shutil.copytree(overlay, target, dirs_exist_ok=True)


def prune_raw_dict_sources(shared_dir: Path) -> None:
    cn_dir = shared_dir / "cn_dicts"
    if cn_dir.exists():
        shutil.rmtree(cn_dir)
    en_dir = shared_dir / "en_dicts"
    if en_dir.is_dir():
        for f in list(en_dir.iterdir()):
            if f.is_file() and (f.name.endswith(".dict.yaml") or f.name != "cn_en.txt"):
                f.unlink()
        if not any(en_dir.iterdir()):
            en_dir.rmdir()
    for f in shared_dir.glob("*.dict.yaml"):
        f.unlink()


def require_tool(name: str, hint: str) -> str:
    resolved = shutil.which(name)
    if not resolved:
        raise RuntimeError(f"Required tool '{name}' not found on PATH. {hint}")
    return resolved


def ensure_verifier_built(build_dir: Path, src_dir: Path = VERIFIER_SRC_DIR) -> Path:
    setup_hint = "Run `./scripts/rime_verifier_setup.sh` to check host dependencies and install hints."
    meson_bin = require_tool("meson", setup_hint)
    require_tool("ninja", setup_hint)

    if not (build_dir / "build.ninja").exists():
        print(f"Configuring Meson build in {build_dir} ...")
        setup_proc = subprocess.run(
            [meson_bin, "setup", str(build_dir), str(src_dir), "--backend=ninja"],
            check=False,
        )
        if setup_proc.returncode != 0:
            raise RuntimeError(
                f"meson setup failed (exit {setup_proc.returncode}). {setup_hint}"
            )

    print(f"Building verifier via Meson/Ninja in {build_dir} ...")
    compile_proc = subprocess.run([meson_bin, "compile", "-C", str(build_dir)], check=False)
    if compile_proc.returncode != 0:
        raise RuntimeError(f"meson compile failed (exit {compile_proc.returncode}).")

    verifier_bin = build_dir / VERIFIER_BIN_NAME
    if not verifier_bin.is_file():
        raise RuntimeError(f"Expected verifier binary not found at {verifier_bin}")
    return verifier_bin


def build_verifier_cmd(
    verifier_bin: Path,
    shared_dir: Path,
    user_dir: Path,
    cases_paths: Sequence[Path],
    *,
    full_check: bool,
    schema_filter: str | None = None,
    text_filter: str | None = None,
) -> list[str]:
    cmd = [
        str(verifier_bin),
        "--shared-dir",
        str(shared_dir),
        "--user-dir",
        str(user_dir),
    ]
    for path in cases_paths:
        cmd.extend(["--cases", str(path)])
    if not full_check:
        cmd.append("--no-full-check")
    if schema_filter:
        cmd.extend(["--schema", schema_filter])
    if text_filter:
        cmd.extend(["--filter", text_filter])
    return cmd


def build_parser() -> argparse.ArgumentParser:
    parser = argparse.ArgumentParser(
        description="Stage YaIME RIME overlay schemas, deploy, and run the Meson/Ninja verifier."
    )
    parser.add_argument(
        "--build-dir",
        type=Path,
        default=DEFAULT_BUILD_DIR,
        help=f"Meson build directory (default: {DEFAULT_BUILD_DIR})",
    )
    parser.add_argument(
        "--verifier-bin",
        type=Path,
        default=None,
        help="Path to a prebuilt yaime_rime_verifier executable (overrides --build-dir binary path).",
    )
    parser.add_argument(
        "--no-build",
        action="store_true",
        help="Skip meson setup/compile and require --verifier-bin (or existing binary in --build-dir) to exist.",
    )
    parser.add_argument(
        "--cases",
        type=Path,
        action="append",
        dest="cases",
        default=None,
        help=f"TOML case file or directory (repeatable; default: {DEFAULT_CASES_DIR})",
    )
    parser.add_argument(
        "--schema",
        default=None,
        help="Run only cases matching this schema id.",
    )
    parser.add_argument(
        "--filter",
        default=None,
        help="Run only cases whose label or keys contain this substring.",
    )
    parser.add_argument(
        "--deploy-only",
        action="store_true",
        help="Run rime_deployer --build only and skip live librime verifier assertions.",
    )
    return parser


def main(argv: Sequence[str] | None = None) -> int:
    args = build_parser().parse_args(argv)
    cases_paths = args.cases if args.cases else [DEFAULT_CASES_DIR]
    setup_hint = "Run `./scripts/rime_verifier_setup.sh` to check host dependencies and install hints."

    try:
        deployer_bin = require_tool("rime_deployer", setup_hint)
        verifier_bin: Path | None = None
        if not args.deploy_only:
            if args.no_build:
                verifier_bin = args.verifier_bin or (args.build_dir / VERIFIER_BIN_NAME)
                if not verifier_bin.is_file():
                    raise RuntimeError(
                        f"Verifier binary not found at {verifier_bin} (--no-build specified)."
                    )
            else:
                verifier_bin = ensure_verifier_built(args.build_dir)
                if args.verifier_bin is not None:
                    verifier_bin = args.verifier_bin
    except RuntimeError as exc:
        print(f"Error: {exc}", file=sys.stderr)
        return 2

    with tempfile.TemporaryDirectory(prefix="yaime_rime_verify_") as tmp:
        tmp_path = Path(tmp)
        shared_dir = tmp_path / "shared"
        user_dir = tmp_path / "user"
        shared_dir.mkdir()
        user_dir.mkdir()

        stage_rime_dir(shared_dir)
        shutil.copy2(OVERLAY / "default.custom.yaml", user_dir / "default.custom.yaml")

        print("Running rime_deployer --build ...")
        dep = subprocess.run(
            [deployer_bin, "--build", str(user_dir), str(shared_dir)],
            capture_output=True,
            text=True,
            check=False,
        )
        if dep.returncode != 0:
            if dep.stdout:
                print(dep.stdout)
            if dep.stderr:
                print(dep.stderr, file=sys.stderr)
            print("rime_deployer failed!", file=sys.stderr)
            return dep.returncode

        if args.deploy_only:
            print("rime_deployer succeeded (--deploy-only; skipping live query assertions).")
            return 0

        assert verifier_bin is not None
        print("Running live librime schema assertions (with raw dict sources present) ...")
        cmd1 = build_verifier_cmd(
            verifier_bin,
            shared_dir,
            user_dir,
            cases_paths,
            full_check=True,
            schema_filter=args.schema,
            text_filter=args.filter,
        )
        res1 = subprocess.run(cmd1, check=False)
        if res1.returncode != 0:
            return res1.returncode

        prune_raw_dict_sources(shared_dir)
        assert not (shared_dir / "cn_dicts").exists()
        assert (shared_dir / "en_dicts" / "cn_en.txt").is_file()
        assert not list((shared_dir / "en_dicts").glob("*.dict.yaml"))
        assert not list(shared_dir.glob("*.dict.yaml"))

        print(
            "Running live librime schema assertions "
            "(after pruning raw dict sources, fullCheck=false) ..."
        )
        cmd2 = build_verifier_cmd(
            verifier_bin,
            shared_dir,
            user_dir,
            cases_paths,
            full_check=False,
            schema_filter=args.schema,
            text_filter=args.filter,
        )
        res2 = subprocess.run(cmd2, check=False)
        return res2.returncode


if __name__ == "__main__":
    sys.exit(main())
