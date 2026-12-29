"""Pytest fixtures and hooks for YaIME AVD E2E suites (unused by host-only unit tests)."""
from __future__ import annotations

from pathlib import Path
from typing import List, Optional

import pytest

from yaime_e2e.driver.client import AvdImeDriver
from yaime_e2e.driver.models import ScenarioResult
from yaime_e2e.helpers.session import ImeSession


def pytest_addoption(parser: pytest.Parser) -> None:
    group = parser.getgroup("yaime-e2e")
    group.addoption("--serial", action="store", default="emulator-5554", help="ADB device serial")
    group.addoption("--out-dir", action="store", default=None, help="Output directory for screenshots & report")
    group.addoption("--skip-install", action="store_true", help="Skip APK reinstall & RIME init wait")


@pytest.fixture(scope="session")
def driver(request: pytest.FixtureRequest) -> AvdImeDriver:
    serial: str = request.config.getoption("--serial")
    out_dir_raw: Optional[str] = request.config.getoption("--out-dir")
    skip_install: bool = request.config.getoption("--skip-install")

    drv = AvdImeDriver(serial=serial, out_dir=Path(out_dir_raw) if out_dir_raw else None)
    request.config._yaime_e2e_driver = drv  # type: ignore[attr-defined]
    request.config._yaime_e2e_results = []  # type: ignore[attr-defined]
    print(f"\nArtifacts output: {drv.out_dir}")

    if not skip_install:
        print("Installing debug APK and activating YaIME ...")
        drv.install_and_activate_yaime()
        drv.open_harness(mode="text", clear=True)
        print("Waiting for RIME dictionary deployment ...")
        drv.wait_for_rime_ready(timeout_s=90.0)
        print("RIME ready.")
    else:
        drv.adb_client.clear_logcat()

    return drv


@pytest.fixture()
def ime_session(driver: AvdImeDriver):
    driver.current_scenario_shots = []
    session = ImeSession(driver)
    try:
        yield session
    finally:
        session.cleanup()


def _scenario_name_from_item(item: pytest.Item) -> str:
    name = item.name
    if name.startswith("test_"):
        name = name[len("test_") :]
    return name


@pytest.hookimpl(hookwrapper=True)
def pytest_runtest_makereport(item: pytest.Item, call: pytest.CallInfo):
    outcome = yield
    rep: pytest.TestReport = outcome.get_result()

    drv: Optional[AvdImeDriver] = getattr(item.config, "_yaime_e2e_driver", None)
    results: Optional[List[ScenarioResult]] = getattr(item.config, "_yaime_e2e_results", None)
    if drv is None or results is None:
        return
    if "driver" not in item.fixturenames and "ime_session" not in item.fixturenames:
        return

    scenario_name = _scenario_name_from_item(item)
    if rep.when == "call":
        if rep.passed:
            results.append(
                ScenarioResult(
                    name=scenario_name,
                    passed=True,
                    duration_s=rep.duration,
                    screenshots=list(drv.current_scenario_shots),
                )
            )
        elif rep.failed:
            try:
                drv.checkpoint(f"FAIL_{scenario_name}")
            except Exception:
                pass
            err_msg = str(call.excinfo.value) if call.excinfo is not None else rep.longreprtext
            results.append(
                ScenarioResult(
                    name=scenario_name,
                    passed=False,
                    duration_s=rep.duration,
                    error=err_msg,
                    screenshots=list(drv.current_scenario_shots),
                )
            )
    elif rep.when == "setup" and rep.failed:
        err_msg = str(call.excinfo.value) if call.excinfo is not None else rep.longreprtext
        results.append(
            ScenarioResult(
                name=scenario_name,
                passed=False,
                duration_s=rep.duration,
                error=f"setup failed: {err_msg}",
                screenshots=list(drv.current_scenario_shots),
            )
        )


def pytest_sessionfinish(session: pytest.Session, exitstatus: int) -> None:
    drv: Optional[AvdImeDriver] = getattr(session.config, "_yaime_e2e_driver", None)
    results: Optional[List[ScenarioResult]] = getattr(session.config, "_yaime_e2e_results", None)
    if drv is None or results is None:
        return

    log_path, crash_markers = drv.collect_diagnostics()
    report_path = drv.write_report(results, crash_markers)
    print(f"\nReport: {report_path}")
    print(f"Diagnostics: {log_path}")
    if crash_markers:
        print(f"Crash markers detected in logcat: {', '.join(crash_markers)}")
        session.exitstatus = 1
