"""Data models and Android package/component constants for YaIME AVD E2E testing."""
from __future__ import annotations

import os
from dataclasses import dataclass, field
from pathlib import Path
from typing import List, Optional, Tuple


def _find_repo_root() -> Path:
    here = Path(__file__).resolve()
    for parent in here.parents:
        if (parent / "settings.gradle.kts").exists() or (parent / "pyproject.toml").exists():
            return parent
    return here.parents[5]


ROOT_DIR = _find_repo_root()
DEFAULT_SDK = Path(
    os.environ.get("ANDROID_HOME")
    or os.environ.get("ANDROID_SDK_ROOT")
    or (Path.home() / "Android/Sdk")
)
ADB_BIN = str(DEFAULT_SDK / "platform-tools/adb")
IME_ID = "info.genzj.yaime/.ime.YaImeService"
PKG = "info.genzj.yaime"
HARNESS_COMPONENT = f"{PKG}/{PKG}.debug.ImeTestHarnessActivity"
SETTINGS_COMPONENT = f"{PKG}/{PKG}.settings.SettingsActivity"
HEIGHT_PREVIEW_COMPONENT = f"{PKG}/{PKG}.settings.HeightPreviewActivity"
SETUP_WIZARD_COMPONENT = f"{PKG}/{PKG}.settings.SetupWizardActivity"

# Normalized [0..1] key rectangles mirroring Kotlin layout definitions
Rect = Tuple[float, float, float, float]


@dataclass
class HarnessState:
    mode: str
    text: str
    sel_start: int
    sel_end: int
    ime_visible: bool
    ime_inset_px: int
    nav_bar_inset_px: int
    status_bar_inset_px: int
    screen_w: int
    screen_h: int
    density: float
    grid_style: str
    finals_hint: bool
    english_mode: str
    height_portrait_dp: int
    chinese_mode: str = "FULL_PINYIN_26"
    setup_wizard_completed: bool = False
    english_auto_cap: bool = True
    ui_label_language: str = "FOLLOW_INPUT_LAYOUT"
    theme_id: str = "default"
    theme_appearance_mode: str = "FOLLOW_SYSTEM"
    haptic_enabled: bool = True
    haptic_strength: str = "MEDIUM"
    haptic_theme: str = "CRISP"
    haptic_classic_duration: str = "MEDIUM"
    clipboard_ttl_days: int = 7
    clipboard_active_count: int = 0
    clipboard_pinned_count: int = 0
    clipboard_active_top: str = ""
    clipboard_pinned_top: str = ""
    secondary_text: str = ""
    secondary_sel_start: int = 0
    secondary_sel_end: int = 0
    focused_field: str = "primary"
    last_submitted_text: str = ""
    primary_rect: Optional[Tuple[int, int, int, int]] = None
    secondary_rect: Optional[Tuple[int, int, int, int]] = None
    submit_rect: Optional[Tuple[int, int, int, int]] = None
    submit_clear_rect: Optional[Tuple[int, int, int, int]] = None

    @classmethod
    def from_json(cls, data: dict) -> "HarnessState":
        def _rect(key: str) -> Optional[Tuple[int, int, int, int]]:
            raw = data.get(key)
            if isinstance(raw, list) and len(raw) == 4:
                return (int(raw[0]), int(raw[1]), int(raw[2]), int(raw[3]))
            return None

        return cls(
            mode=data.get("mode", "text"),
            text=data.get("text", ""),
            sel_start=int(data.get("selStart", 0)),
            sel_end=int(data.get("selEnd", 0)),
            ime_visible=bool(data.get("imeVisible", False)),
            ime_inset_px=int(data.get("imeInsetPx", 0)),
            nav_bar_inset_px=int(data.get("navBarInsetPx", 0)),
            status_bar_inset_px=int(data.get("statusBarInsetPx", 0)),
            screen_w=int(data.get("screenW", 1080)),
            screen_h=int(data.get("screenH", 2400)),
            density=float(data.get("density", 2.625)),
            chinese_mode=data.get("chineseMode", "FULL_PINYIN_26"),
            setup_wizard_completed=bool(data.get("setupWizardCompleted", False)),
            grid_style=data.get("gridStyle", "UNIFORM_6COL"),
            finals_hint=bool(data.get("finalsHint", True)),
            english_mode=data.get("englishMode", "QWERTY_26"),
            english_auto_cap=bool(data.get("englishAutoCap", True)),
            ui_label_language=data.get("uiLabelLanguage", "FOLLOW_INPUT_LAYOUT"),
            height_portrait_dp=int(data.get("heightPortraitDp", 268)),
            theme_id=data.get("themeId", "default"),
            theme_appearance_mode=data.get("themeAppearanceMode", "FOLLOW_SYSTEM"),
            haptic_enabled=bool(data.get("hapticEnabled", True)),
            haptic_strength=data.get("hapticStrength", "MEDIUM"),
            haptic_theme=data.get("hapticTheme", "CRISP"),
            haptic_classic_duration=data.get("hapticClassicDuration", "MEDIUM"),
            clipboard_ttl_days=int(data.get("clipboardTtlDays", 7)),
            clipboard_active_count=int(data.get("clipboardActiveCount", 0)),
            clipboard_pinned_count=int(data.get("clipboardPinnedCount", 0)),
            clipboard_active_top=data.get("clipboardActiveTop", ""),
            clipboard_pinned_top=data.get("clipboardPinnedTop", ""),
            secondary_text=data.get("secondaryText", ""),
            secondary_sel_start=int(data.get("secondarySelStart", 0)),
            secondary_sel_end=int(data.get("secondarySelEnd", 0)),
            focused_field=data.get("focusedField", "primary"),
            last_submitted_text=data.get("lastSubmittedText", ""),
            primary_rect=_rect("primaryRect"),
            secondary_rect=_rect("secondaryRect"),
            submit_rect=_rect("submitRect"),
            submit_clear_rect=_rect("submitClearRect"),
        )


@dataclass
class ScenarioResult:
    name: str
    passed: bool
    duration_s: float
    error: Optional[str] = None
    screenshots: List[str] = field(default_factory=list)
