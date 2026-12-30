#!/usr/bin/env python3
"""
Feature-richness vs. computing consumption benchmark for YaIME RIME schemas.

Compares Baidu Luanxu 17 (`yaime_luanxu17`) as the baseline against four progressive
`yaime_pinyin26` profiles (Core -> +Super-Jianpin -> +Typo-Autocorrect -> +Mixed-English)
using the Meson + Ninja C++17 `yaime_rime_bench` runner (zero embedded C/C++ in Python).
"""
from __future__ import annotations

import argparse
import json
import shutil
import subprocess
import sys
import tempfile
import time
from dataclasses import dataclass
from pathlib import Path
from typing import Any

from verify_rime_schemas import (
    DEFAULT_BUILD_DIR,
    OVERLAY,
    prune_raw_dict_sources,
    require_tool,
    stage_rime_dir,
)

BENCH_BIN_NAME = "yaime_rime_bench"

# Equivalent utterances for Luanxu 17 (2 keys/syllable) vs 26-Key Full Pinyin
LUANXU17_SEQUENCES = [
    ("common_words", "njhb"),          # 你好
    ("common_words", "tysm"),          # 听说
    ("common_words", "ztgm"),          # 中国
    ("common_words", "d"),             # 的 (prefix completion)
    ("common_words", "m"),             # 吗/嘛
    ("common_words", "nlnr"),          # 女人
    ("common_words", "xjqn"),          # 西安
    ("common_words", "fzqn"),          # 方案
    ("long_sentences", "zthhnrmsgmhwgm"),  # 中华人民共和国
    ("long_sentences", "wgsmmwhczwyy"),    # 为什么会这样
]

PINYIN26_COMMON_AND_LONG = [
    ("common_words", "nihao"),
    ("common_words", "tingshuo"),
    ("common_words", "zhongguo"),
    ("common_words", "d"),
    ("common_words", "m"),
    ("common_words", "nvren"),
    ("common_words", "xi'an"),
    ("common_words", "fang'an"),
    ("long_sentences", "zhonghuarenmingongheguo"),
    ("long_sentences", "weishenmehuizheyang"),
]

PINYIN26_JIANPIN = [
    ("super_jianpin", "nh"),
    ("super_jianpin", "chsh"),
    ("super_jianpin", "wsm"),
    ("super_jianpin", "zhrmghg"),
]

PINYIN26_TYPO = [
    ("typo_autocorrect", "nihoa"),
    ("typo_autocorrect", "zhogn"),
    ("typo_autocorrect", "hzi"),
    ("typo_autocorrect", "tneg"),
]

PINYIN26_MIXED_EN = [
    ("mixed_english", "iphone"),
    ("mixed_english", "Hello"),
    ("mixed_english", "txu"),
    ("mixed_english", "hongbuff"),
    ("mixed_english", "rug"),
    ("mixed_english", "Test'zhongwen"),
    ("mixed_english", "Testzhongwen"),
    ("mixed_english", "testzhongwen"),
    ("mixed_english", "zhongwentest"),
]


@dataclass(frozen=True)
class ProfileSpec:
    profile_id: str
    title: str
    schema_id: str
    enable_jianpin: bool = False
    enable_autocorrect: bool = False
    enable_mixed_english: bool = False


PROFILES = (
    ProfileSpec(
        profile_id="baseline_luanxu17",
        title="Baseline: Luanxu 17 (`yaime_luanxu17`)",
        schema_id="yaime_luanxu17",
    ),
    ProfileSpec(
        profile_id="p26_1_core",
        title="Pinyin26 [1] Core + v->ü + pin_cand",
        schema_id="yaime_pinyin26",
    ),
    ProfileSpec(
        profile_id="p26_2_jianpin",
        title="Pinyin26 [2] + Super-Jianpin",
        schema_id="yaime_pinyin26",
        enable_jianpin=True,
    ),
    ProfileSpec(
        profile_id="p26_3_autocorrect",
        title="Pinyin26 [3] + Typo Auto-Correction",
        schema_id="yaime_pinyin26",
        enable_jianpin=True,
        enable_autocorrect=True,
    ),
    ProfileSpec(
        profile_id="p26_4_full",
        title="Pinyin26 [4] Full (+ Mixed English)",
        schema_id="yaime_pinyin26",
        enable_jianpin=True,
        enable_autocorrect=True,
        enable_mixed_english=True,
    ),
)


def render_pinyin26_variant(base_yaml: str, spec: ProfileSpec) -> str:
    """Derives an ablation variant from the canonical yaime_pinyin26.schema.yaml."""
    if spec.enable_jianpin and spec.enable_autocorrect and spec.enable_mixed_english:
        return base_yaml

    lines = base_yaml.splitlines()
    out: list[str] = []
    skip_section = False
    for line in lines:
        if not spec.enable_mixed_english:
            if line.strip() in (
                "- yaime_en_qwerty",
                "- lua_translator@*yaime_mixed_en_cn",
                "- table_translator@melt_eng",
                "- table_translator@cn_en",
                "- lua_filter@*autocap_filter",
                "- lua_filter@*reduce_english_filter",
            ):
                continue
            if line.startswith(("reduce_english_filter:", "melt_eng:", "cn_en:")):
                skip_section = True
                continue
            if skip_section:
                if line and not line.startswith(" ") and not line.startswith("#"):
                    skip_section = False
                else:
                    continue
        if not spec.enable_jianpin and line.strip().startswith("abbrev/"):
            continue
        if not spec.enable_jianpin and line.strip() in (
            "- abbrev/^([a-z]).+$/$1/",
            "- abbrev/^([zcs]h).+$/$1/",
        ):
            continue
        if not spec.enable_autocorrect and line.strip().startswith("- derive/") and (
            "ve$" not in line and "ue$" not in line and "[jqxy]" not in line
        ):
            continue
        out.append(line)
    return "\n".join(out) + "\n"


def ensure_bench_built(build_dir: Path) -> Path:
    meson_bin = require_tool("meson", "Run ./scripts/rime_verifier_setup.sh")
    require_tool("ninja", "Run ./scripts/rime_verifier_setup.sh")
    src_dir = Path(__file__).resolve().parent.parent / "tests" / "rime_schema"
    if not (build_dir / "build.ninja").exists():
        proc = subprocess.run([meson_bin, "setup", str(build_dir), str(src_dir), "--backend=ninja"], check=False)
        if proc.returncode != 0:
            raise RuntimeError(f"meson setup failed ({proc.returncode})")
    proc = subprocess.run([meson_bin, "compile", "-C", str(build_dir)], check=False)
    if proc.returncode != 0:
        raise RuntimeError(f"meson compile failed ({proc.returncode})")
    bench_bin = build_dir / BENCH_BIN_NAME
    if not bench_bin.is_file():
        raise RuntimeError(f"Missing {bench_bin}")
    return bench_bin


def run_single_profile(
    bench_bin: Path,
    deployer_bin: str,
    base_pinyin26_yaml: str,
    spec: ProfileSpec,
    warmup: int,
    iters: int,
) -> dict[str, Any]:
    with tempfile.TemporaryDirectory(prefix=f"yaime_bench_{spec.profile_id}_") as tmp:
        tmp_path = Path(tmp)
        shared_dir = tmp_path / "shared"
        user_dir = tmp_path / "user"
        shared_dir.mkdir()
        user_dir.mkdir()

        stage_rime_dir(shared_dir)
        if spec.schema_id == "yaime_pinyin26":
            variant_yaml = render_pinyin26_variant(base_pinyin26_yaml, spec)
            (shared_dir / "yaime_pinyin26.schema.yaml").write_text(variant_yaml, encoding="utf-8")
            default_custom = (
                "patch:\n  schema_list:\n    - schema: yaime_pinyin26\n"
                + ("    - schema: yaime_en_qwerty\n" if spec.enable_mixed_english else "")
                + "  menu/page_size: 20\n"
            )
        else:
            default_custom = "patch:\n  schema_list:\n    - schema: yaime_luanxu17\n  menu/page_size: 20\n"

        (shared_dir / "default.custom.yaml").write_text(default_custom, encoding="utf-8")
        (user_dir / "default.custom.yaml").write_text(default_custom, encoding="utf-8")

        t0 = time.perf_counter()
        dep = subprocess.run(
            [deployer_bin, "--build", str(user_dir), str(shared_dir)],
            capture_output=True,
            text=True,
            check=False,
        )
        deploy_ms = (time.perf_counter() - t0) * 1000.0
        if dep.returncode != 0:
            raise RuntimeError(f"rime_deployer failed for {spec.profile_id}:\n{dep.stderr}")

        prune_raw_dict_sources(shared_dir)
        prism_path = user_dir / "build" / f"{spec.schema_id}.prism.bin"
        prism_bytes = prism_path.stat().st_size if prism_path.is_file() else 0

        if spec.schema_id == "yaime_luanxu17":
            seqs = list(LUANXU17_SEQUENCES)
        else:
            seqs = list(PINYIN26_COMMON_AND_LONG)
            if spec.enable_jianpin:
                seqs.extend(PINYIN26_JIANPIN)
            if spec.enable_autocorrect:
                seqs.extend(PINYIN26_TYPO)
            if spec.enable_mixed_english:
                seqs.extend(PINYIN26_MIXED_EN)

        seq_file = tmp_path / "sequences.tsv"
        seq_file.write_text(
            "\n".join(f"{cat}\t{keys}" for cat, keys in seqs) + "\n",
            encoding="utf-8",
        )

        proc = subprocess.run(
            [
                str(bench_bin),
                "--shared-dir",
                str(shared_dir),
                "--user-dir",
                str(user_dir),
                "--schema",
                spec.schema_id,
                "--sequences-file",
                str(seq_file),
                "--warmup",
                str(warmup),
                "--iters",
                str(iters),
            ],
            capture_output=True,
            text=True,
            check=True,
        )
        metrics = json.loads(proc.stdout.strip())
        metrics["profile_id"] = spec.profile_id
        metrics["title"] = spec.title
        metrics["deploy_ms"] = round(deploy_ms, 1)
        metrics["prism_bytes"] = prism_bytes
        return metrics


def format_markdown_report(results: list[dict[str, Any]]) -> str:
    base_mean = results[0]["overall"]["mean_us"] or 1.0
    base_common = results[0]["categories"]["common_words"]["mean_us"] or 1.0

    lines = [
        "## YaIME RIME Schema Performance & Feature-Richness Benchmark",
        "",
        "| Profile | Prism Size | Deploy Time | RSS (MiB) | Common+Long Mean (µs/key) | Overall Mean (µs/key) | Overall p50 / p95 / max (µs/key) | vs. Luanxu 17 |",
        "|---|---:|---:|---:|---:|---:|---:|---:|",
    ]
    for r in results:
        ov = r["overall"]
        cw = r["categories"].get("common_words", ov)
        ls = r["categories"].get("long_sentences", ov)
        cl_count = cw["count"] + ls["count"]
        cl_mean = (
            (cw["mean_us"] * cw["count"] + ls["mean_us"] * ls["count"]) / cl_count
            if cl_count
            else ov["mean_us"]
        )
        prism_kib = r["prism_bytes"] / 1024.0
        prism_str = f"{prism_kib:.1f} KiB" if prism_kib < 1024 else f"{prism_kib / 1024.0:.2f} MiB"
        rss_mib = r["rss_after_kb"] / 1024.0
        ratio = ov["mean_us"] / base_mean
        lines.append(
            f"| {r['title']} | {prism_str} | {r['deploy_ms']:.0f} ms | {rss_mib:.1f} | "
            f"{cl_mean:.1f} | {ov['mean_us']:.1f} | "
            f"{ov['p50_us']:.1f} / {ov['p95_us']:.1f} / {ov['max_us']:.1f} | {ratio:.2f}x |"
        )

    lines.extend([
        "",
        "### Per-Category Mean / p95 Keystroke Latency (µs/key)",
        "",
        "| Profile | Common Words | Long Sentences | Super-Jianpin | Typo-Autocorrect | Mixed English |",
        "|---|---:|---:|---:|---:|---:|",
    ])
    for r in results:
        cats = r["categories"]

        def fmt_cat(key: str) -> str:
            if key not in cats:
                return "—"
            c = cats[key]
            return f"{c['mean_us']:.1f} / {c['p95_us']:.1f}"

        lines.append(
            f"| {r['title']} | {fmt_cat('common_words')} | {fmt_cat('long_sentences')} | "
            f"{fmt_cat('super_jianpin')} | {fmt_cat('typo_autocorrect')} | {fmt_cat('mixed_english')} |"
        )
    _ = base_common
    return "\n".join(lines)


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description="Benchmark YaIME RIME schemas.")
    parser.add_argument("--build-dir", type=Path, default=DEFAULT_BUILD_DIR)
    parser.add_argument("--warmup", type=int, default=3)
    parser.add_argument("--iters", type=int, default=15)
    parser.add_argument("--json-out", type=Path, default=None)
    args = parser.parse_args(argv)

    deployer_bin = require_tool("rime_deployer", "Run ./scripts/rime_verifier_setup.sh")
    bench_bin = ensure_bench_built(args.build_dir)
    base_yaml = (OVERLAY / "yaime_pinyin26.schema.yaml").read_text(encoding="utf-8")

    results: list[dict[str, Any]] = []
    for spec in PROFILES:
        print(f"Benchmarking {spec.title} ...", file=sys.stderr)
        results.append(
            run_single_profile(bench_bin, deployer_bin, base_yaml, spec, args.warmup, args.iters)
        )

    if args.json_out is not None:
        args.json_out.parent.mkdir(parents=True, exist_ok=True)
        args.json_out.write_text(json.dumps(results, indent=2) + "\n", encoding="utf-8")

    print(format_markdown_report(results))
    return 0


if __name__ == "__main__":
    sys.exit(main())
