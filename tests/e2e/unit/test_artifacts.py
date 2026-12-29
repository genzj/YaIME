"""Host-only unit tests for checkpoint naming, crash-marker detection, and Markdown reporting."""
from __future__ import annotations

from pathlib import Path

from yaime_e2e.driver.artifacts import (
    ArtifactRecorder,
    detect_crash_markers,
    format_report,
    sanitize_checkpoint_name,
)
from yaime_e2e.driver.models import ScenarioResult


def test_sanitize_checkpoint_name() -> None:
    assert sanitize_checkpoint_name("lx17 uniform / light!") == "lx17_uniform_light"
    assert sanitize_checkpoint_name("  __foo-bar_1__ ") == "foo-bar_1"


def test_detect_crash_markers() -> None:
    assert detect_crash_markers("I/YaIME-RimeEngine: RIME initialized\n") == []
    found = detect_crash_markers("E/AndroidRuntime: FATAL EXCEPTION: main\nF/DEBUG: signal 11 (SIGSEGV)\n")
    assert found == ["FATAL EXCEPTION", "SIGSEGV"]


def test_format_report_contains_summary_and_table() -> None:
    md = format_report(
        run_name="avd-run-test",
        serial="emulator-5554",
        results=[
            ScenarioResult("luanxu17_uniform", True, 2.34, screenshots=["01_a.png", "02_b.png"]),
            ScenarioResult("clipboard", False, 5.1, error="line1\nline2", screenshots=["03_FAIL_clipboard.png"]),
        ],
        crash_markers=["FATAL EXCEPTION"],
        ime_offset_warnings=["warn1"],
    )
    assert "# YaIME AVD E2E Report (avd-run-test)" in md
    assert "**Passed**: `1/2`" in md
    assert "**Crash Markers**: `FATAL EXCEPTION`" in md
    assert "**IME Surface Offset Warnings**: `1`" in md
    assert "| `luanxu17_uniform` | **PASS** | 2.3s | `01_a.png`, `02_b.png` | OK |" in md
    assert "| `clipboard` | **FAIL** | 5.1s | `03_FAIL_clipboard.png` | line1 line2 |" in md


class _FakeAdbForArtifacts:
    serial = "emulator-5554"
    ime_offset_warnings: list[str] = []

    def screencap_png(self) -> bytes:
        return b"\x89PNG\r\n\x1a\nFAKE"


def test_artifact_recorder_numbers_checkpoints_and_writes_report(tmp_path: Path) -> None:
    rec = ArtifactRecorder(_FakeAdbForArtifacts(), out_dir=tmp_path / "run")  # type: ignore[arg-type]
    p1 = rec.checkpoint("first shot")
    p2 = rec.checkpoint("second shot")
    assert p1.name == "01_first_shot.png"
    assert p2.name == "02_second_shot.png"
    assert p1.read_bytes().startswith(b"\x89PNG")
    assert rec.current_scenario_shots == ["01_first_shot.png", "02_second_shot.png"]

    report_path = rec.write_report([ScenarioResult("demo", True, 1.0, screenshots=rec.current_scenario_shots)], [])
    assert report_path.exists()
    assert "**Passed**: `1/1`" in report_path.read_text(encoding="utf-8")
