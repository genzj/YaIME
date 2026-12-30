"""Host-only unit tests for filtered SurfaceFlinger parsing and epoch-gated surface verification."""
from __future__ import annotations

import pytest

from yaime_e2e.driver.adb import AdbClient, parse_ime_surface_top
from yaime_e2e.driver.harness import HarnessClient
from yaime_e2e.driver.models import HarnessState

SAMPLE_SF_FILTERED = """  Layer [126] InputMethod#126
    visible reason= buffer=10685878632453 frame=2 color{< 0, 0, 0, 1 >}
    bounds={0,1419,2400,1080} toDisplayTransform={ tx=0.0000 ty=1419.0000 }
    input{(NOT_FOCUSABLE | TRUSTED_OVERLAY) canOccludePresentation}
"""


def test_parse_ime_surface_top_extracts_ty() -> None:
    assert parse_ime_surface_top(SAMPLE_SF_FILTERED) == 1419.0
    assert parse_ime_surface_top("  InputMethod#9\n    toDisplayTransform={ tx=0 ty=-12.5 }\n") == -12.5
    assert parse_ime_surface_top("") is None
    assert parse_ime_surface_top("  Layer [98] StatusBar#98\n    toDisplayTransform={ ty=0.0 }\n") is None


def test_adb_ime_surface_top_uses_on_device_layers_filter(monkeypatch) -> None:
    adb = AdbClient()
    seen: list[tuple[str, ...]] = []
    monkeypatch.setattr(adb, "shell", lambda *args, **kwargs: seen.append(args) or SAMPLE_SF_FILTERED)

    ty = adb.ime_surface_top()
    assert ty == 1419.0
    assert len(seen) == 1
    assert "--layers" in seen[0][0] and "InputMethod#" in seen[0][0]


def test_open_harness_checks_surface_once_per_epoch_and_on_explicit_flag(monkeypatch) -> None:
    monkeypatch.setattr("yaime_e2e.driver.harness.time.sleep", lambda _s: None)
    monkeypatch.setattr("yaime_e2e.driver.adb.time.sleep", lambda _s: None)

    adb = AdbClient()
    harness = HarnessClient(adb)
    sample_state = HarnessState.from_json(
        {"imeVisible": True, "imeInsetPx": 981, "screenH": 2400, "navBarInsetPx": 126}
    )

    verify_calls: list[int] = []
    monkeypatch.setattr(adb, "shell", lambda *args, **kwargs: "")
    monkeypatch.setattr(harness, "query_state", lambda: sample_state)
    monkeypatch.setattr(harness, "ime_surface_offset_px", lambda _s=None: 0.0)

    def _fake_verify(state, auto_recover=True, tolerance_px=4.0):
        verify_calls.append(adb.surface_epoch)
        harness._verified_surface_epoch = adb.surface_epoch
        return state

    monkeypatch.setattr(harness, "verify_or_recover_ime_surface", _fake_verify)

    # First open_harness at epoch 0 verifies surface
    harness.open_harness(mode="text", clear=True)
    assert verify_calls == [0]

    # Subsequent routine open_harness at same epoch skips SurfaceFlinger dump
    harness.open_harness(mode="text", clear=True)
    harness.open_harness(mode="text", clear=True)
    assert verify_calls == [0]

    # Rotation bumps surface_epoch -> next open_harness automatically re-verifies
    adb.set_rotation(1, pause_s=0.0)
    harness.open_harness(mode="text", clear=True)
    assert verify_calls == [0, 1]

    # Explicit verify_surface=True always verifies
    harness.open_harness(mode="text", clear=True, verify_surface=True)
    assert verify_calls == [0, 1, 1]


def test_open_harness_waits_for_launch_and_retries_cold_start_broadcast(monkeypatch) -> None:
    monkeypatch.setattr("yaime_e2e.driver.harness.time.sleep", lambda _s: None)

    adb = AdbClient()
    harness = HarnessClient(adb)
    shell_calls: list[tuple[str, ...]] = []
    monkeypatch.setattr(adb, "shell", lambda *args, **kwargs: shell_calls.append(args) or "")

    not_visible = HarnessState.from_json(
        {"imeVisible": False, "imeInsetPx": 0, "screenH": 2400, "navBarInsetPx": 126}
    )
    visible = HarnessState.from_json(
        {"imeVisible": True, "imeInsetPx": 981, "screenH": 2400, "navBarInsetPx": 126}
    )
    responses: list[HarnessState | RuntimeError] = [
        RuntimeError("Could not parse harness broadcast JSON from: 'Broadcast completed: result=0'"),
        RuntimeError("Could not parse harness broadcast JSON from: 'Broadcast completed: result=0'"),
        not_visible,
        visible,
    ]

    def _fake_query() -> HarnessState:
        nxt = responses.pop(0)
        if isinstance(nxt, Exception):
            raise nxt
        return nxt

    monkeypatch.setattr(harness, "query_state", _fake_query)
    monkeypatch.setattr(harness, "verify_or_recover_ime_surface", lambda st, auto_recover=True: st)

    state = harness.open_harness(mode="text", clear=True, wait_ime_s=5.0)
    assert state is visible
    assert not responses
    assert shell_calls[0][:3] == ("am", "start", "-W")
    show_ime_broadcasts = [c for c in shell_calls if "ACTION_SHOW_IME" in " ".join(c)]
    assert len(show_ime_broadcasts) == 2


def test_open_harness_raises_with_last_error_when_receiver_never_responds(monkeypatch) -> None:
    monkeypatch.setattr("yaime_e2e.driver.harness.time.sleep", lambda _s: None)
    ticks = iter([0.0, 0.2, 0.6, 2.0])
    monkeypatch.setattr("yaime_e2e.driver.harness.time.time", lambda: next(ticks))

    adb = AdbClient()
    harness = HarnessClient(adb)
    monkeypatch.setattr(adb, "shell", lambda *args, **kwargs: "")
    monkeypatch.setattr(
        harness,
        "query_state",
        lambda: (_ for _ in ()).throw(RuntimeError("Broadcast completed: result=0")),
    )

    with pytest.raises(RuntimeError, match="Failed to query harness state before timeout.*result=0"):
        harness.open_harness(mode="text", clear=True, wait_ime_s=1.0)
