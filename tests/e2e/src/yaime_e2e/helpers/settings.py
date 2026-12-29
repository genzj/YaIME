"""High-level Settings screen navigation and uiautomator XML assertions."""
from __future__ import annotations

from typing import Optional

from yaime_e2e.driver.client import AvdImeDriver


class SettingsNavigator:
    """Navigates YaIME Settings screens using ElementTree uiautomator hierarchy lookups."""

    def __init__(self, driver: AvdImeDriver, screen_w: int = 1080, screen_h: int = 2400):
        self.driver = driver
        self.screen_w = screen_w
        self.screen_h = screen_h

    def dump_xml(self) -> str:
        return self.driver.ui.dump_xml()

    def has_text(self, label: str, exact: bool = False, xml: Optional[str] = None) -> bool:
        return self.driver.ui.has_text(label, exact=exact, xml=xml)

    def tap_text(self, label: str, pause_s: float = 0.8, exact: bool = True) -> bool:
        return self.driver.ui.tap_text(label, pause_s=pause_s, exact=exact)

    def tap_scrolling(
        self,
        label: str,
        max_swipes: int = 5,
        pause_s: float = 0.8,
        exact: bool = True,
    ) -> bool:
        return self.driver.ui.tap_scrolling(
            label,
            screen_w=self.screen_w,
            screen_h=self.screen_h,
            max_swipes=max_swipes,
            pause_s=pause_s,
            exact=exact,
        )

    def require_tap_scrolling(
        self,
        label: str,
        max_swipes: int = 5,
        pause_s: float = 0.8,
        exact: bool = True,
    ) -> None:
        ok = self.tap_scrolling(label, max_swipes=max_swipes, pause_s=pause_s, exact=exact)
        assert ok, f"Could not find UI button with text {label!r}"

    def assert_top_activity(self, expected_substr: str, msg: Optional[str] = None) -> str:
        top = self.driver.top_resumed_activity()
        assert expected_substr in top, msg or f"Expected activity containing {expected_substr!r}, got {top!r}"
        return top
