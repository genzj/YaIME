"""High-level keyboard typing & commit helpers built on AvdImeDriver."""
from __future__ import annotations

import time
from typing import Optional, Sequence

from yaime_e2e.driver.client import AvdImeDriver
from yaime_e2e.driver.models import HarnessState


class KeyboardHelper:
    """Convenience wrapper for common multi-key compose + commit patterns."""

    def __init__(self, driver: AvdImeDriver):
        self.driver = driver

    def type_and_commit(
        self,
        layout_name: str,
        keys: Sequence[str],
        state: Optional[HarnessState] = None,
        commit_key: str = "space",
        pause_before_commit_s: float = 0.2,
        pause_after_commit_s: float = 0.2,
    ) -> HarnessState:
        s = state or self.driver.query_state()
        self.driver.tap_keys(layout_name, list(keys), state=s)
        if pause_before_commit_s > 0:
            time.sleep(pause_before_commit_s)
        self.driver.tap_key(layout_name, commit_key, state=s, pause_s=pause_after_commit_s)
        return self.driver.query_state()
