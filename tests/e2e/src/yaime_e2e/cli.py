"""CLI entrypoint for `uv run yaime-e2e` and backwards-compatible `tests/e2e/run_e2e.py` shim."""
from __future__ import annotations

import argparse
import sys
from dataclasses import dataclass
from pathlib import Path
from typing import Dict, List, Optional, Sequence, Tuple

from yaime_e2e.driver.models import ROOT_DIR

SUITES_DIR = ROOT_DIR / "tests" / "e2e" / "suites"


@dataclass(frozen=True)
class ScenarioSpec:
    name: str
    suite_file: str
    tags: Tuple[str, ...]

    @property
    def node_id(self) -> str:
        return f"{self.suite_file}::test_{self.name}"


SCENARIO_CATALOG: Tuple[ScenarioSpec, ...] = (
    # 26-Key Chinese Full Pinyin
    ScenarioSpec("pinyin26_core_input", "test_pinyin26.py", ("chinese", "pinyin26", "rime")),
    ScenarioSpec("pinyin26_caps_and_shift", "test_pinyin26.py", ("chinese", "pinyin26", "rime", "visual")),
    ScenarioSpec("pinyin26_gestures_and_themes", "test_pinyin26.py", ("chinese", "pinyin26", "gestures", "visual")),
    # Luanxu 17 Core
    ScenarioSpec("luanxu17_uniform", "test_luanxu17_core.py", ("chinese", "luanxu17")),
    ScenarioSpec("luanxu17_expanded", "test_luanxu17_core.py", ("chinese", "luanxu17")),
    ScenarioSpec("luanxu17_split", "test_luanxu17_core.py", ("chinese", "luanxu17")),
    ScenarioSpec("luanxu17_backspace_enter_space_switch", "test_luanxu17_core.py", ("chinese", "luanxu17")),
    ScenarioSpec("luanxu17_multichar_backspace_syllables", "test_luanxu17_core.py", ("chinese", "luanxu17")),
    ScenarioSpec("luanxu17_composing_ui_feedback", "test_luanxu17_core.py", ("chinese", "luanxu17")),
    # Luanxu 17 RIME
    ScenarioSpec("luanxu17_pinyin_disambiguation", "test_luanxu17_rime.py", ("chinese", "luanxu17", "rime")),
    ScenarioSpec("luanxu17_candidate_drag_delete", "test_luanxu17_rime.py", ("chinese", "luanxu17", "rime")),
    ScenarioSpec("luanxu17_rime_redeploy", "test_luanxu17_rime.py", ("chinese", "luanxu17", "rime", "slow")),
    # English Input
    ScenarioSpec("english_modes", "test_english_input.py", ("english",)),
    ScenarioSpec("en_enter_backspace_space", "test_english_input.py", ("english",)),
    ScenarioSpec("en_oov_candidate_tap", "test_english_input.py", ("english",)),
    ScenarioSpec("en_auto_space_punct", "test_english_input.py", ("english",)),
    # English Caps & Hints
    ScenarioSpec("en_shift_capslock_led", "test_english_caps_hints.py", ("english", "visual")),
    ScenarioSpec("en_auto_capitalize", "test_english_caps_hints.py", ("english",)),
    ScenarioSpec("en_qwerty_flick_down_hints", "test_english_caps_hints.py", ("english", "visual")),
    ScenarioSpec("en_t9_shift_led", "test_english_caps_hints.py", ("english", "visual")),
    # Gestures & Popups
    ScenarioSpec("luanxu17_gestures_flick_longpress", "test_gestures_popups.py", ("gestures", "luanxu17")),
    ScenarioSpec("luanxu17_longpress_26_letters", "test_gestures_popups.py", ("gestures", "luanxu17")),
    ScenarioSpec("luanxu17_cross_popup_2d", "test_gestures_popups.py", ("gestures", "luanxu17", "visual")),
    ScenarioSpec("repeat_space_and_backspace", "test_gestures_popups.py", ("gestures",)),
    ScenarioSpec("lang_key_shortcuts", "test_gestures_popups.py", ("gestures", "visual")),
    # Panels & Emoji
    ScenarioSpec("numpad_and_symbols", "test_panels_emoji.py", ("panels",)),
    ScenarioSpec("en_sym_panel_l10n", "test_panels_emoji.py", ("panels", "visual")),
    ScenarioSpec("emoji_input", "test_panels_emoji.py", ("panels",)),
    # Clipboard
    ScenarioSpec("clipboard", "test_clipboard.py", ("panels", "clipboard")),
    # Themes & Visuals
    ScenarioSpec("theme_palettes", "test_themes_visuals.py", ("theme", "visual")),
    ScenarioSpec("theme_appearance_mode", "test_themes_visuals.py", ("theme", "visual")),
    ScenarioSpec("dismiss_button", "test_themes_visuals.py", ("visual",)),
    ScenarioSpec("luanxu17_key_hint_alignment", "test_themes_visuals.py", ("visual", "luanxu17")),
    ScenarioSpec("ui_label_language", "test_themes_visuals.py", ("visual", "settings")),
    # Settings
    ScenarioSpec("height_resize", "test_settings.py", ("settings", "visual")),
    ScenarioSpec("settings_and_editors", "test_settings.py", ("settings",)),
    ScenarioSpec("haptic_settings", "test_settings.py", ("settings",)),
    ScenarioSpec("settings_single_back", "test_settings.py", ("settings",)),
    ScenarioSpec("settings_multilevel", "test_settings.py", ("settings", "visual")),
    ScenarioSpec("setup_wizard_and_chinese_settings", "test_settings.py", ("settings", "visual")),
    # IME Integration
    ScenarioSpec("uri_pinyin_switch", "test_ime_integration.py", ("integration",)),
    ScenarioSpec("focus_cursor_autocommit", "test_ime_integration.py", ("integration",)),
    ScenarioSpec("ime_surface_alignment", "test_ime_integration.py", ("integration", "slow")),
)

SCENARIO_MAP: Dict[str, ScenarioSpec] = {spec.name: spec for spec in SCENARIO_CATALOG}


def build_parser() -> argparse.ArgumentParser:
    parser = argparse.ArgumentParser(description="YaIME AVD E2E & visual-loopback runner (pytest-backed)")
    parser.add_argument("--serial", default="emulator-5554", help="ADB device serial (default: emulator-5554)")
    parser.add_argument(
        "--scenario",
        default="all",
        help="Scenario name, comma-separated names, or 'all' (use --list to inspect all scenarios)",
    )
    parser.add_argument(
        "--tag",
        "-m",
        dest="tag",
        default=None,
        help="Pytest marker expression to filter scenarios (e.g. 'english', 'chinese and not slow')",
    )
    parser.add_argument("--out-dir", default=None, help="Output directory for screenshots & report")
    parser.add_argument("--skip-install", action="store_true", help="Skip APK reinstall & RIME init wait")
    parser.add_argument("--fail-fast", "-x", action="store_true", help="Stop on first failing scenario")
    parser.add_argument("--list", action="store_true", help="List all scenarios grouped by suite and exit")
    return parser


def format_scenario_list() -> str:
    lines: List[str] = [f"YaIME AVD E2E Scenarios ({len(SCENARIO_CATALOG)} total):"]
    current_suite = ""
    for spec in SCENARIO_CATALOG:
        if spec.suite_file != current_suite:
            current_suite = spec.suite_file
            lines.append(f"\n[{current_suite}]")
        tags = ", ".join(spec.tags)
        lines.append(f"  - {spec.name:<38} ({tags})")
    return "\n".join(lines)


def build_pytest_args(
    args: argparse.Namespace,
    suites_dir: Path = SUITES_DIR,
) -> Tuple[int, List[str], Optional[str]]:
    """
    Translate CLI arguments into a pytest argv list.
    Returns (error_code, pytest_args, error_message).
    """
    pytest_args: List[str] = ["-s", f"--serial={args.serial}"]
    if args.out_dir:
        pytest_args.append(f"--out-dir={args.out_dir}")
    if args.skip_install:
        pytest_args.append("--skip-install")
    if args.fail_fast:
        pytest_args.append("-x")
    if args.tag:
        pytest_args.extend(["-m", args.tag])

    if args.scenario == "all":
        pytest_args.append(str(suites_dir))
        return 0, pytest_args, None

    selected = [s.strip() for s in args.scenario.split(",") if s.strip()]
    if not selected:
        return 2, [], "No scenario specified."

    for name in selected:
        if name not in SCENARIO_MAP:
            return 2, [], f"Unknown scenario: {name}. Available: {', '.join(SCENARIO_MAP)}"
        pytest_args.append(str(suites_dir / SCENARIO_MAP[name].node_id))
    return 0, pytest_args, None


def main(argv: Optional[Sequence[str]] = None) -> int:
    parser = build_parser()
    args, extra_pytest_args = parser.parse_known_args(argv)

    if args.list:
        print(format_scenario_list())
        return 0

    err_code, pytest_args, err_msg = build_pytest_args(args)
    if err_code != 0:
        print(err_msg, file=sys.stderr)
        return err_code

    import pytest

    return int(pytest.main(pytest_args + list(extra_pytest_args)))


if __name__ == "__main__":
    sys.exit(main())
