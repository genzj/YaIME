"""Host-only unit tests for deterministic wait_until polling helpers."""
from __future__ import annotations

import pytest

from yaime_e2e.helpers.wait import wait_for_activity, wait_for_text, wait_until


def test_wait_until_returns_immediately_when_truthy() -> None:
    assert wait_until(lambda: "ok", timeout_s=0.5, poll_s=0.01) == "ok"


def test_wait_until_retries_until_condition_succeeds() -> None:
    attempts = {"n": 0}

    def pred():
        attempts["n"] += 1
        return "ready" if attempts["n"] >= 3 else ""

    assert wait_until(pred, timeout_s=1.0, poll_s=0.01, desc="ready") == "ready"
    assert attempts["n"] == 3


def test_wait_until_raises_timeout_error_with_description() -> None:
    with pytest.raises(TimeoutError, match="custom widget"):
        wait_until(lambda: False, timeout_s=0.05, poll_s=0.01, desc="custom widget")


class _FakeDriver:
    def __init__(self, texts: list[str], activities: list[str]):
        self._texts = list(texts)
        self._activities = list(activities)

    def query_state(self):
        t = self._texts.pop(0) if len(self._texts) > 1 else self._texts[0]
        return type("S", (), {"text": t})()

    def top_resumed_activity(self) -> str:
        return self._activities.pop(0) if len(self._activities) > 1 else self._activities[0]


def test_wait_for_text_and_activity() -> None:
    drv = _FakeDriver(["", "中", "中国"], ["Launcher", "SettingsActivity"])
    st = wait_for_text(drv, "中国", timeout_s=0.5, poll_s=0.01)  # type: ignore[arg-type]
    assert st.text == "中国"

    act = wait_for_activity(drv, "SettingsActivity", timeout_s=0.5, poll_s=0.01)  # type: ignore[arg-type]
    assert act == "SettingsActivity"
