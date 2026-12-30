"""Host-only unit tests for ImeSession setup and guaranteed teardown isolation."""
from __future__ import annotations

from yaime_e2e.driver.models import HarnessState
from yaime_e2e.helpers.session import BASELINE_PREFS, ImeSession


class _RecordingDriver:
    def __init__(self):
        self.events: list[tuple] = []

    def set_night_mode(self, dark: bool) -> None:
        self.events.append(("night", dark))

    def set_pref(self, **kwargs):
        self.events.append(("pref", kwargs))
        return HarnessState.from_json({})

    def open_harness(self, mode: str = "text", clear: bool = True):
        self.events.append(("open_harness", mode, clear))
        return HarnessState.from_json({"mode": mode, "imeVisible": True, "chineseMode": "FULL_PINYIN_26"})

    def press_back(self, pause_s: float = 0.75) -> None:
        self.events.append(("back",))

    def set_rotation(self, rotation: int, auto_rotate: bool = False, pause_s: float = 1.2) -> None:
        self.events.append(("rotation", rotation))

    def tap_key(self, layout: str, key: str, state=None, pause_s: float = 0.16) -> None:
        self.events.append(("tap_key", layout, key))


def test_ime_session_restores_rotation_night_prefs_and_chinese_on_cleanup() -> None:
    drv = _RecordingDriver()
    session = ImeSession(drv)  # type: ignore[arg-type]
    _, state = session.start(english_mode="T9_9", height_portrait_dp=180)
    assert state is not None
    session.set_night_mode(True)
    session.set_landscape(pause_s=0.0)
    session.switch_to_english(state, english_layout="en_t9", pause_s=0.0)

    drv.events.clear()
    session.cleanup()

    assert ("rotation", 0) in drv.events
    assert ("night", False) in drv.events
    assert ("pref", BASELINE_PREFS) in drv.events
    # After BASELINE_PREFS resets english_mode to QWERTY_26, cleanup must tap en_qwerty26's lang key
    assert ("tap_key", "en_qwerty26", "lang") in drv.events


def test_ime_session_uses_recorded_layout_when_prefs_not_dirty() -> None:
    drv = _RecordingDriver()
    session = ImeSession(drv)  # type: ignore[arg-type]
    _, state = session.start()
    assert state is not None
    session.switch_to_english(state, english_layout="en_t9", pause_s=0.0)
    drv.events.clear()
    session.cleanup()
    assert ("tap_key", "en_t9", "lang") in drv.events


def test_adb_client_deduplicates_redundant_night_mode_calls(monkeypatch) -> None:
    from yaime_e2e.driver.adb import AdbClient

    adb = AdbClient()
    shell_calls: list[tuple[str, ...]] = []
    monkeypatch.setattr(adb, "shell", lambda *args, **kwargs: shell_calls.append(args) or "")
    monkeypatch.setattr("yaime_e2e.driver.adb.time.sleep", lambda _s: None)

    adb.set_night_mode(False)
    adb.set_night_mode(False)
    adb.set_night_mode(True)
    adb.set_night_mode(True)
    adb.set_night_mode(False)
    assert len(shell_calls) == 3
    assert shell_calls[-1] == ("cmd", "uimode", "night", "no")


def test_ime_session_skips_unnecessary_cleanup_when_clean() -> None:
    drv = _RecordingDriver()
    session = ImeSession(drv)  # type: ignore[arg-type]
    session.start()
    drv.events.clear()
    session.cleanup()
    assert drv.events == []


def test_ime_session_switch_to_english_infers_active_chinese_layout() -> None:
    drv = _RecordingDriver()
    session = ImeSession(drv)  # type: ignore[arg-type]
    p26_state = HarnessState.from_json({"chineseMode": "FULL_PINYIN_26"})
    lx_state = HarnessState.from_json({"chineseMode": "LUANXU_17"})

    session.switch_to_english(p26_state, english_layout="en_qwerty26", pause_s=0.0)
    session.switch_to_english(lx_state, english_layout="en_qwerty26", pause_s=0.0)

    assert ("tap_key", "pinyin26", "lang") in drv.events
    assert ("tap_key", "luanxu17_uniform", "lang") in drv.events
