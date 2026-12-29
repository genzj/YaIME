"""Host-only unit tests for filtered SurfaceFlinger parsing and epoch-gated surface verification."""
from __future__ import annotations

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
