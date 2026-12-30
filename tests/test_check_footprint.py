#!/usr/bin/env python3
"""Unit tests for scripts/release/check_footprint.py."""
from __future__ import annotations

import json
import os
import sys
import tempfile
import unittest
import zipfile
from pathlib import Path
from unittest import mock

ROOT = Path(__file__).resolve().parent.parent
sys.path.insert(0, str(ROOT / "scripts" / "release"))

import check_footprint as cf  # noqa: E402


def _make_apk(
    path: Path,
    entries: dict[str, tuple[bytes, int]],
) -> Path:
    """Create a synthetic APK ZIP where each value is (payload_bytes, compress_type)."""
    with zipfile.ZipFile(path, "w") as zf:
        for name, (data, ctype) in entries.items():
            zi = zipfile.ZipInfo(name)
            zi.compress_type = ctype
            zf.writestr(zi, data)
    return path


class CheckFootprintTests(unittest.TestCase):
    def setUp(self) -> None:
        self._tmp = tempfile.TemporaryDirectory(prefix="yaime_fp_test_")
        self.tmp = Path(self._tmp.name)

    def tearDown(self) -> None:
        self._tmp.cleanup()

    def _base_entries(self, extra_asset_size: int = 0, compress_so: bool = False) -> dict[str, tuple[bytes, int]]:
        so_ctype = zipfile.ZIP_DEFLATED if compress_so else zipfile.ZIP_STORED
        # Use incompressible pseudo-random bytes for size-sensitive entries so ZIP sizes are predictable
        rng_so = os.urandom(200_000)
        rng_dict = os.urandom(100_000)
        entries: dict[str, tuple[bytes, int]] = {
            "lib/arm64-v8a/libyaime_rime.so": (rng_so, so_ctype),
            "classes.dex": (b"dex\n" + os.urandom(50_000), zipfile.ZIP_DEFLATED),
            "assets/rime/rime_files.txt": (
                b"cn_dicts/base.dict.yaml\nlua/helper.lua\ndefault.custom.yaml\n",
                zipfile.ZIP_DEFLATED,
            ),
            "assets/rime/cn_dicts/base.dict.yaml": (rng_dict, zipfile.ZIP_DEFLATED),
            "assets/rime/lua/helper.lua": (b"-- lua helper\n" * 500, zipfile.ZIP_DEFLATED),
            "assets/rime/default.custom.yaml": (b"patch:\n  schema_list: []\n", zipfile.ZIP_DEFLATED),
        }
        if extra_asset_size > 0:
            entries["assets/rime/cn_dicts/bloat.dict.yaml"] = (
                os.urandom(extra_asset_size),
                zipfile.ZIP_STORED,
            )
        return entries

    def _fake_rime_deployer_factory(self, table_size_bytes: int):
        def _fake_run(cmd, capture_output=True, text=True):
            user_dir = Path(cmd[2])
            build_dir = user_dir / "build"
            build_dir.mkdir(parents=True, exist_ok=True)
            (build_dir / "rime_ice.table.bin").write_bytes(b"\x01" * table_size_bytes)
            (build_dir / "melt_eng.table.bin").write_bytes(b"\x02" * 50_000)
            (build_dir / "yaime_luanxu17.schema.yaml").write_text("schema:\n  schema_id: yaime_luanxu17\n")
            (build_dir / "yaime_pinyin26.schema.yaml").write_text("schema:\n  schema_id: yaime_pinyin26\n")
            (build_dir / "yaime_pinyin26.prism.bin").write_bytes(b"\x03" * 39_000)
            res = mock.Mock()
            res.returncode = 0
            res.stdout = "deployed"
            res.stderr = ""
            return res

        return _fake_run

    def test_build_size_threshold_pass_and_abort_at_exact_5mib(self) -> None:
        baseline_path = self.tmp / "baseline.json"
        apk_v1 = _make_apk(self.tmp / "app-release.apk", self._base_entries())
        cf.update_baseline_file(
            baseline_path,
            {"universal_apk": apk_v1},
            aab_path=None,
            include_flash=False,
        )
        baseline = cf.load_baseline(baseline_path)

        # Delta just under 5 MiB -> PASS
        apk_ok = _make_apk(self.tmp / "app-release.apk", self._base_entries(extra_asset_size=4 * cf.MIB))
        passed_ok, text_ok, _, _ = cf.verify_build_sizes(
            baseline, {"universal_apk": apk_ok}, None, baseline_path
        )
        self.assertTrue(passed_ok, text_ok)

        # Delta >= 5 MiB -> ABORT with component & file attribution
        apk_big = _make_apk(
            self.tmp / "app-release.apk",
            self._base_entries(extra_asset_size=5 * cf.MIB),
        )
        passed_big, text_big, md_big, _ = cf.verify_build_sizes(
            baseline, {"universal_apk": apk_big}, None, baseline_path
        )
        self.assertFalse(passed_big)
        self.assertIn("ABORT:", text_big)
        self.assertIn("assets/rime/cn_dicts", text_big)
        self.assertIn("assets/rime/cn_dicts/bloat.dict.yaml", text_big)
        self.assertIn("ABORT", md_big)

        # Exact boundary: baseline + exact 5 MiB must FAIL (>= 5 MiB)
        exact_base = json.loads(baseline_path.read_text(encoding="utf-8"))
        exact_base["release_build"]["artifacts"]["universal_apk"]["bytes"] = (
            apk_big.stat().st_size - 5 * cf.MIB
        )
        passed_exact, _, _, _ = cf.verify_build_sizes(
            exact_base, {"universal_apk": apk_big}, None, baseline_path
        )
        self.assertFalse(passed_exact)

        # 1 byte below 5 MiB must PASS
        exact_base["release_build"]["artifacts"]["universal_apk"]["bytes"] = (
            apk_big.stat().st_size - (5 * cf.MIB - 1)
        )
        passed_under, _, _, _ = cf.verify_build_sizes(
            exact_base, {"universal_apk": apk_big}, None, baseline_path
        )
        self.assertTrue(passed_under)

    def test_flash_usage_threshold_and_component_attribution(self) -> None:
        baseline_path = self.tmp / "baseline.json"
        apk = _make_apk(self.tmp / "app-release.apk", self._base_entries())

        with mock.patch("shutil.which", return_value="/usr/bin/rime_deployer"), mock.patch(
            "subprocess.run", side_effect=self._fake_rime_deployer_factory(1_000_000)
        ):
            cf.update_baseline_file(
                baseline_path,
                {"universal_apk": apk},
                aab_path=None,
                include_flash=True,
            )

        baseline = cf.load_baseline(baseline_path)

        # Exactly +10 MiB -> PASS (threshold is > 10 MiB)
        with mock.patch("shutil.which", return_value="/usr/bin/rime_deployer"), mock.patch(
            "subprocess.run",
            side_effect=self._fake_rime_deployer_factory(1_000_000 + 10 * cf.MIB),
        ):
            passed_eq, text_eq, _, _ = cf.verify_flash_usage(baseline, apk, baseline_path)
            self.assertTrue(passed_eq, text_eq)

        # +10 MiB + 1 byte -> FAIL with top offender rime_ice.table.bin
        with mock.patch("shutil.which", return_value="/usr/bin/rime_deployer"), mock.patch(
            "subprocess.run",
            side_effect=self._fake_rime_deployer_factory(1_000_000 + 10 * cf.MIB + 1),
        ):
            passed_over, text_over, md_over, report = cf.verify_flash_usage(
                baseline, apk, baseline_path
            )
            self.assertFalse(passed_over)
            self.assertIn("ABORT: Flash disk usage increased", text_over)
            self.assertIn("rime/user:build/rime_ice.table.bin", text_over)
            self.assertIn("rime/user:build/rime_ice.table.bin", md_over)
            self.assertEqual(
                report["top_component_deltas"][0]["component"],
                "rime/user:build/rime_ice.table.bin",
            )

    def test_detects_compressed_native_lib_extraction_overhead(self) -> None:
        apk_compressed = _make_apk(
            self.tmp / "app-release.apk",
            self._base_entries(compress_so=True),
        )
        metrics = cf.analyze_apk(apk_compressed)
        self.assertEqual(metrics.native_lib_extracted_bytes, 200_000)
        self.assertEqual(metrics.compressed_native_libs, ["lib/arm64-v8a/libyaime_rime.so"])

    def test_discover_apks_prefers_output_metadata(self) -> None:
        apk_dir = self.tmp / "apks"
        apk_dir.mkdir()
        _make_apk(apk_dir / "app-arm64-v8a-release-unsigned.apk", self._base_entries())
        _make_apk(apk_dir / "app-release.apk", self._base_entries())
        (apk_dir / "output-metadata.json").write_text(
            json.dumps({"elements": [{"outputFile": "app-release.apk"}]}),
            encoding="utf-8",
        )
        found = cf.discover_apks(apk_dir, None)
        self.assertEqual(list(found.keys()), ["universal_apk"])
        self.assertEqual(found["universal_apk"].name, "app-release.apk")


if __name__ == "__main__":
    unittest.main()
