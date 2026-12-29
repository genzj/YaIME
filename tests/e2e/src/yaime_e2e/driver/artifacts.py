"""Visual checkpoint capture, logcat/crash-marker auditing, and Markdown report generation."""
from __future__ import annotations

import re
from datetime import datetime
from pathlib import Path
from typing import TYPE_CHECKING, List, Optional, Sequence, Tuple

from yaime_e2e.driver.models import ROOT_DIR, ScenarioResult

if TYPE_CHECKING:
    from yaime_e2e.driver.adb import AdbClient

CRASH_PATTERNS: Tuple[str, ...] = (
    "FATAL EXCEPTION",
    "SIGSEGV",
    "SIGABRT",
    "ANR in info.genzj.yaime",
    "RIME initialization error",
)


def sanitize_checkpoint_name(name: str) -> str:
    return re.sub(r"[^a-zA-Z0-9_-]+", "_", name).strip("_")


def detect_crash_markers(log_text: str) -> List[str]:
    return [pattern for pattern in CRASH_PATTERNS if pattern in log_text]


def format_report(
    run_name: str,
    serial: str,
    results: Sequence[ScenarioResult],
    crash_markers: Sequence[str],
    ime_offset_warnings: Sequence[str] = (),
) -> str:
    passed_count = sum(1 for r in results if r.passed)
    lines = [
        f"# YaIME AVD E2E Report ({run_name})",
        "",
        f"- **Serial**: `{serial}`",
        f"- **Passed**: `{passed_count}/{len(results)}`",
        f"- **Crash Markers**: `{', '.join(crash_markers) if crash_markers else 'None'}`",
        f"- **IME Surface Offset Warnings**: `{len(ime_offset_warnings)}`",
        "",
        "## Scenarios",
        "",
        "| Scenario | Status | Time | Checkpoints | Details |",
        "|---|---|---|---|---|",
    ]
    for r in results:
        status = "PASS" if r.passed else "FAIL"
        shots = ", ".join(f"`{s}`" for s in r.screenshots) if r.screenshots else "-"
        detail = (r.error or "OK").replace("\n", " ")
        lines.append(f"| `{r.name}` | **{status}** | {r.duration_s:.1f}s | {shots} | {detail} |")
    return "\n".join(lines) + "\n"


class ArtifactRecorder:
    """Manages numbered PNG screenshots, logcat dumps, and report.md output."""

    def __init__(self, adb: "AdbClient", out_dir: Optional[Path] = None):
        self._adb = adb
        if out_dir is None:
            stamp = datetime.now().strftime("%Y%m%d-%H%M%S")
            out_dir = ROOT_DIR / "test-artifacts" / f"avd-run-{stamp}"
        self.out_dir = Path(out_dir)
        self.out_dir.mkdir(parents=True, exist_ok=True)
        self._shot_counter = 0
        self.current_scenario_shots: List[str] = []

    def reset_scenario_shots(self) -> None:
        self.current_scenario_shots = []

    def checkpoint(self, name: str) -> Path:
        self._shot_counter += 1
        safe = sanitize_checkpoint_name(name)
        filename = f"{self._shot_counter:02d}_{safe}.png"
        out_path = self.out_dir / filename
        out_path.write_bytes(self._adb.screencap_png())
        self.current_scenario_shots.append(filename)
        return out_path

    def collect_diagnostics(self) -> Tuple[Path, List[str]]:
        log_path = self.out_dir / "logcat.txt"
        log_out = self._adb.adb(
            "logcat", "-d", "-v", "time",
            "YaIME-RimeJNI:V", "YaIME-RimeEngine:V", "YAIME_HARNESS:V",
            "AndroidRuntime:E", "DEBUG:F", "*:S",
            check=False,
        ).stdout
        ime_dump = self._adb.shell("dumpsys", "input_method", check=False)
        log_path.write_text(log_out + "\n\n=== DUMPSYS INPUT_METHOD ===\n" + ime_dump, encoding="utf-8")
        return log_path, detect_crash_markers(log_out)

    def write_report(
        self,
        results: Sequence[ScenarioResult],
        crash_markers: Sequence[str],
        ime_offset_warnings: Optional[Sequence[str]] = None,
    ) -> Path:
        report_path = self.out_dir / "report.md"
        warnings = self._adb.ime_offset_warnings if ime_offset_warnings is None else ime_offset_warnings
        content = format_report(
            run_name=self.out_dir.name,
            serial=self._adb.serial,
            results=results,
            crash_markers=crash_markers,
            ime_offset_warnings=warnings,
        )
        report_path.write_text(content, encoding="utf-8")
        return report_path
