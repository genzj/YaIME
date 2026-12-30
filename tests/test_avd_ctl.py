#!/usr/bin/env python3
"""Host-only unit tests for scripts/avd_ctl.py."""
from __future__ import annotations

import importlib.util
from pathlib import Path
from unittest import mock

import pytest

ROOT = Path(__file__).resolve().parent.parent
_SPEC = importlib.util.spec_from_file_location("yaime_avd_ctl", ROOT / "scripts" / "avd_ctl.py")
assert _SPEC is not None and _SPEC.loader is not None
avd_ctl = importlib.util.module_from_spec(_SPEC)
_SPEC.loader.exec_module(avd_ctl)


def _make_fake_sdk(tmp_path: Path, plugins: tuple[str, ...]) -> Path:
    platforms_dir = tmp_path / "emulator" / "lib64" / "qt" / "plugins" / "platforms"
    platforms_dir.mkdir(parents=True)
    for plugin in plugins:
        (platforms_dir / f"libq{plugin}AndroidEmu.so").write_bytes(b"")
    return tmp_path


def test_bundled_qt_platforms_parses_android_emu_plugins(tmp_path: Path) -> None:
    sdk = _make_fake_sdk(tmp_path, ("xcb", "vnc", "offscreen", "linuxfb", "minimal"))
    assert avd_ctl._bundled_qt_platforms(sdk) == frozenset({"xcb", "vnc", "offscreen", "linuxfb", "minimal"})


def test_emulator_env_rewrites_wayland_to_xcb_on_linux_gui(tmp_path: Path, capsys: pytest.CaptureFixture[str]) -> None:
    sdk = _make_fake_sdk(tmp_path, ("xcb", "vnc", "offscreen"))
    env = avd_ctl._emulator_env(
        gui=True,
        base_env={"QT_QPA_PLATFORM": "wayland", "DISPLAY": ":0"},
        platform="linux",
        sdk_root=sdk,
    )
    assert env["QT_QPA_PLATFORM"] == "xcb"
    assert "QT_QPA_PLATFORM='wayland'" in capsys.readouterr().err


def test_emulator_env_selects_first_supported_token_from_fallback_list(tmp_path: Path) -> None:
    sdk = _make_fake_sdk(tmp_path, ("xcb", "vnc", "offscreen"))
    env = avd_ctl._emulator_env(
        gui=True,
        base_env={"QT_QPA_PLATFORM": "wayland;xcb", "DISPLAY": ":0"},
        platform="linux",
        sdk_root=sdk,
    )
    assert env["QT_QPA_PLATFORM"] == "xcb"


def test_emulator_env_preserves_supported_non_xcb_plugin_without_display(tmp_path: Path) -> None:
    sdk = _make_fake_sdk(tmp_path, ("xcb", "vnc", "offscreen"))
    env = avd_ctl._emulator_env(
        gui=True,
        base_env={"QT_QPA_PLATFORM": "vnc"},
        platform="linux",
        sdk_root=sdk,
    )
    assert env["QT_QPA_PLATFORM"] == "vnc"


def test_emulator_env_sets_xcb_when_wayland_display_present_and_qpa_unset(tmp_path: Path) -> None:
    sdk = _make_fake_sdk(tmp_path, ("xcb", "offscreen"))
    env = avd_ctl._emulator_env(
        gui=True,
        base_env={"WAYLAND_DISPLAY": "wayland-1", "DISPLAY": ":0"},
        platform="linux",
        sdk_root=sdk,
    )
    assert env["QT_QPA_PLATFORM"] == "xcb"


def test_emulator_env_raises_when_linux_gui_missing_display(tmp_path: Path) -> None:
    sdk = _make_fake_sdk(tmp_path, ("xcb", "offscreen"))
    with pytest.raises(RuntimeError, match="DISPLAY is not set"):
        avd_ctl._emulator_env(
            gui=True,
            base_env={"QT_QPA_PLATFORM": "wayland"},
            platform="linux",
            sdk_root=sdk,
        )


def test_emulator_env_leaves_headless_and_non_linux_unchanged(tmp_path: Path) -> None:
    sdk = _make_fake_sdk(tmp_path, ("xcb",))
    headless = avd_ctl._emulator_env(
        gui=False,
        base_env={"QT_QPA_PLATFORM": "wayland"},
        platform="linux",
        sdk_root=sdk,
    )
    assert headless["QT_QPA_PLATFORM"] == "wayland"

    macos = avd_ctl._emulator_env(
        gui=True,
        base_env={"QT_QPA_PLATFORM": "cocoa"},
        platform="darwin",
        sdk_root=sdk,
    )
    assert macos["QT_QPA_PLATFORM"] == "cocoa"


def test_build_emulator_args_matches_clean_base_gpu_mode() -> None:
    gui_snap = avd_ctl._build_emulator_args(gui=True, cold=False, has_snapshot=True)
    assert "-no-window" not in gui_snap
    assert gui_snap[gui_snap.index("-gpu") + 1] == "swiftshader"
    assert "-snapshot" in gui_snap

    gui_cold = avd_ctl._build_emulator_args(gui=True, cold=True, has_snapshot=True)
    assert "-no-window" not in gui_cold
    assert gui_cold[gui_cold.index("-gpu") + 1] == "auto"
    assert "-no-snapshot-load" in gui_cold

    gui_override = avd_ctl._build_emulator_args(gui=True, cold=False, gpu="host", has_snapshot=True)
    assert gui_override[gui_override.index("-gpu") + 1] == "host"

    headless = avd_ctl._build_emulator_args(gui=False, cold=False, has_snapshot=True)
    assert "-no-window" in headless
    assert headless[headless.index("-gpu") + 1] == "swiftshader"


def test_wait_ready_fails_fast_when_emulator_exits_prematurely(tmp_path: Path, monkeypatch: pytest.MonkeyPatch) -> None:
    log_file = tmp_path / "emu.log"
    pid_file = tmp_path / "emu.pid"
    log_file.write_text('Fatal: Could not find the Qt platform plugin "wayland"\n', encoding="utf-8")
    pid_file.write_text("4242", encoding="utf-8")

    monkeypatch.setattr(avd_ctl, "LOG_FILE", log_file)
    monkeypatch.setattr(avd_ctl, "PID_FILE", pid_file)
    monkeypatch.setattr(avd_ctl, "is_running", lambda: False)

    fake_proc = mock.Mock()
    fake_proc.pid = 4242
    fake_proc.poll.return_value = -6
    fake_proc.returncode = -6

    with pytest.raises(RuntimeError, match="exited prematurely with code -6") as exc_info:
        avd_ctl.wait_ready(timeout_s=150, proc=fake_proc)

    assert 'Qt platform plugin "wayland"' in str(exc_info.value)
    assert not pid_file.exists()


def test_wait_ready_timeout_includes_log_tail(tmp_path: Path, monkeypatch: pytest.MonkeyPatch) -> None:
    log_file = tmp_path / "emu.log"
    log_file.write_text("INFO | booting slowly\n", encoding="utf-8")
    monkeypatch.setattr(avd_ctl, "LOG_FILE", log_file)
    monkeypatch.setattr(avd_ctl, "is_running", lambda: False)
    monkeypatch.setattr(avd_ctl.time, "sleep", lambda _s: None)

    ticks = iter([0.0, 0.5, 2.0])
    monkeypatch.setattr(avd_ctl.time, "monotonic", lambda: next(ticks))

    fake_proc = mock.Mock()
    fake_proc.pid = 1234
    fake_proc.poll.return_value = None

    with pytest.raises(TimeoutError, match="did not appear in `adb devices`") as exc_info:
        avd_ctl.wait_ready(timeout_s=1, proc=fake_proc)

    assert "booting slowly" in str(exc_info.value)


def test_init_snapshot_always_stops_avd_on_failure(monkeypatch: pytest.MonkeyPatch) -> None:
    calls: list[str] = []
    monkeypatch.setattr(avd_ctl, "stop_avd", lambda: calls.append("stop"))
    monkeypatch.setattr(avd_ctl, "start_avd", lambda **kwargs: calls.append(f"start:{kwargs}") or "emulator-5554")
    monkeypatch.setattr(avd_ctl.time, "sleep", lambda _s: None)

    def _fake_adb(*args: str, **_kwargs):
        if args[:3] == ("emu", "avd", "snapshot"):
            raise RuntimeError("snapshot save failed")
        res = mock.Mock()
        res.stdout = ""
        return res

    monkeypatch.setattr(avd_ctl, "_adb", _fake_adb)

    with pytest.raises(RuntimeError, match="snapshot save failed"):
        avd_ctl.init_snapshot()

    assert calls[0] == "stop"
    assert calls[-1] == "stop"
    assert calls.count("stop") == 2


def test_resolve_avd_paths_defaults_to_home_dot_android_even_with_xdg(tmp_path: Path) -> None:
    user_home, avd_home = avd_ctl._resolve_avd_paths(
        env={"XDG_CONFIG_HOME": str(tmp_path / ".config")},
        home=tmp_path,
    )
    assert user_home == tmp_path / ".android"
    assert avd_home == tmp_path / ".android" / "avd"


def test_resolve_avd_paths_respects_android_user_home_and_avd_home(tmp_path: Path) -> None:
    custom_user = tmp_path / "custom-android"
    user_home, avd_home = avd_ctl._resolve_avd_paths(
        env={"ANDROID_USER_HOME": str(custom_user)},
        home=tmp_path,
    )
    assert user_home == custom_user
    assert avd_home == custom_user / "avd"

    custom_avd = tmp_path / "custom-avds"
    user_home2, avd_home2 = avd_ctl._resolve_avd_paths(
        env={"ANDROID_USER_HOME": str(custom_user), "ANDROID_AVD_HOME": str(custom_avd)},
        home=tmp_path,
    )
    assert user_home2 == custom_user
    assert avd_home2 == custom_avd


def test_env_exports_android_user_home_and_avd_home(tmp_path: Path, monkeypatch: pytest.MonkeyPatch) -> None:
    custom_user = tmp_path / ".android"
    custom_avd = custom_user / "avd"
    monkeypatch.setattr(avd_ctl, "ANDROID_USER_HOME", custom_user)
    monkeypatch.setattr(avd_ctl, "AVD_HOME", custom_avd)

    env = avd_ctl._env()
    assert env["ANDROID_USER_HOME"] == str(custom_user)
    assert env["ANDROID_AVD_HOME"] == str(custom_avd)

