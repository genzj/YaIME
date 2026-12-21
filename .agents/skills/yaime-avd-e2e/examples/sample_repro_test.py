#!/usr/bin/env python3
"""
Minimal template for a targeted YaIME AVD bug reproduction or new E2E test script.

Run:
  ./scripts/avd_session.sh start
  python3 /path/to/repro.py
"""
from __future__ import annotations

import sys
import time
from pathlib import Path

ROOT_DIR = Path(__file__).resolve().parents[4]  # Adjust if run from another directory
sys.path.insert(0, str(ROOT_DIR / "scripts"))

from avd_driver import AvdImeDriver, ScenarioResult  # noqa: E402


def main() -> int:
    driver = AvdImeDriver(serial="emulator-5554")
    # Uncomment if you rebuilt the APK before running:
    # driver.install_and_activate_yaime()
    # driver.open_harness(mode="text", clear=True)
    # driver.wait_for_rime_ready()

    driver.set_pref(grid_style="UNIFORM_6COL", finals_hint=True, height_portrait_dp=268)
    state = driver.open_harness(mode="text", clear=True)
    driver.checkpoint("repro_initial")

    # Example interaction: type z t g m (中国) and inspect composing bar before commit
    driver.tap_keys("luanxu17_uniform", ["z", "t", "g", "m"], state=state)
    time.sleep(0.25)
    driver.checkpoint("repro_composing")

    driver.tap_key("luanxu17_uniform", "space", state=state)
    time.sleep(0.2)
    after = driver.query_state()
    driver.checkpoint("repro_after_commit")

    log_path, crashes = driver.collect_diagnostics()
    passed = after.text == "中国" and not crashes
    report = driver.write_report(
        [ScenarioResult("sample_repro", passed, 0.0, None if passed else f"Got {after.text!r}", driver.current_scenario_shots)],
        crashes,
    )
    print(f"State: text={after.text!r}, sel=({after.sel_start}, {after.sel_end})")
    print(f"Report: {report}\nLogs: {log_path}")
    return 0 if passed else 1


if __name__ == "__main__":
    sys.exit(main())
