"""Deterministic polling helpers to replace brittle fixed sleeps."""
from __future__ import annotations

import time
from typing import TYPE_CHECKING, Callable, TypeVar

if TYPE_CHECKING:
    from yaime_e2e.driver.client import AvdImeDriver
    from yaime_e2e.driver.models import HarnessState

T = TypeVar("T")


def wait_until(
    predicate: Callable[[], T],
    timeout_s: float = 5.0,
    poll_s: float = 0.15,
    desc: str = "condition",
) -> T:
    """Polls predicate() until it returns a truthy value, or raises TimeoutError."""
    deadline = time.monotonic() + timeout_s
    last_val = None
    while True:
        last_val = predicate()
        if last_val:
            return last_val
        if time.monotonic() >= deadline:
            raise TimeoutError(f"Timed out after {timeout_s:.1f}s waiting for {desc} (last={last_val!r})")
        time.sleep(poll_s)


def wait_for_text(
    driver: "AvdImeDriver",
    expected: str,
    timeout_s: float = 2.5,
    poll_s: float = 0.15,
) -> "HarnessState":
    """Polls driver.query_state() until state.text == expected."""
    deadline = time.monotonic() + timeout_s
    state = driver.query_state()
    while state.text != expected and time.monotonic() < deadline:
        time.sleep(poll_s)
        state = driver.query_state()
    return state


def wait_for_activity(
    driver: "AvdImeDriver",
    activity_substr: str,
    timeout_s: float = 5.0,
    poll_s: float = 0.2,
) -> str:
    """Polls top_resumed_activity() until it contains activity_substr."""
    return wait_until(
        lambda: act if activity_substr in (act := driver.top_resumed_activity()) else "",
        timeout_s=timeout_s,
        poll_s=poll_s,
        desc=f"activity containing {activity_substr!r}",
    )
