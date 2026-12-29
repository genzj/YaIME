"""ElementTree-based uiautomator XML hierarchy parser and Settings UI interaction helper."""
from __future__ import annotations

import re
import time
import xml.etree.ElementTree as ET
from dataclasses import dataclass
from typing import TYPE_CHECKING, List, Optional, Tuple

if TYPE_CHECKING:
    from yaime_e2e.driver.adb import AdbClient

_BOUNDS_RE = re.compile(r"^\[(\d+),(\d+)\]\[(\d+),(\d+)\]$")


@dataclass(frozen=True)
class UiNode:
    text: str
    content_desc: str
    resource_id: str
    bounds: Tuple[int, int, int, int]

    @property
    def center(self) -> Tuple[int, int]:
        x1, y1, x2, y2 = self.bounds
        return (x1 + x2) // 2, (y1 + y2) // 2


def parse_ui_nodes(xml_text: str) -> List[UiNode]:
    """Parse uiautomator dump XML into UiNode objects using stdlib ElementTree."""
    if not xml_text or "<hierarchy" not in xml_text:
        return []
    start = xml_text.find("<hierarchy")
    if start > 0:
        xml_text = xml_text[start:]
    try:
        root = ET.fromstring(xml_text)
    except ET.ParseError:
        return []

    nodes: List[UiNode] = []
    for elem in root.iter("node"):
        bounds_raw = elem.attrib.get("bounds", "")
        m = _BOUNDS_RE.match(bounds_raw)
        if not m:
            continue
        bounds = (int(m.group(1)), int(m.group(2)), int(m.group(3)), int(m.group(4)))
        nodes.append(
            UiNode(
                text=elem.attrib.get("text", ""),
                content_desc=elem.attrib.get("content-desc", ""),
                resource_id=elem.attrib.get("resource-id", ""),
                bounds=bounds,
            )
        )
    return nodes


def find_node_by_text(xml_text: str, label: str, exact: bool = True) -> Optional[UiNode]:
    """Locate the first UiNode whose text matches label (exact or substring)."""
    for node in parse_ui_nodes(xml_text):
        if exact and node.text == label:
            return node
        if not exact and label in node.text:
            return node
    return None


class UiHierarchy:
    """Queries and interacts with standard Android View hierarchies via uiautomator XML."""

    def __init__(self, adb: "AdbClient", remote_path: str = "/sdcard/yaime_ui.xml"):
        self._adb = adb
        self._remote_path = remote_path

    def dump_xml(self) -> str:
        self._adb.shell("uiautomator", "dump", self._remote_path, check=False)
        return self._adb.shell("cat", self._remote_path, check=False)

    def find_text(self, label: str, exact: bool = True, xml: Optional[str] = None) -> Optional[UiNode]:
        raw = xml if xml is not None else self.dump_xml()
        return find_node_by_text(raw, label, exact=exact)

    def has_text(self, label: str, exact: bool = False, xml: Optional[str] = None) -> bool:
        return self.find_text(label, exact=exact, xml=xml) is not None

    def tap_text(self, label: str, pause_s: float = 0.8, exact: bool = True) -> bool:
        node = self.find_text(label, exact=exact)
        if node is None:
            return False
        x, y = node.center
        self._adb.shell("input", "tap", str(x), str(y))
        if pause_s > 0:
            time.sleep(pause_s)
        return True

    def tap_scrolling(
        self,
        label: str,
        screen_w: int = 1080,
        screen_h: int = 2400,
        max_swipes: int = 5,
        pause_s: float = 0.8,
        exact: bool = True,
    ) -> bool:
        """Scrolls down a Settings screen up to max_swipes times until label is found and tapped."""
        cx = screen_w // 2
        y_from = int(screen_h * 0.78)
        y_to = int(screen_h * 0.25)
        for attempt in range(max_swipes + 1):
            if self.tap_text(label, pause_s=pause_s, exact=exact):
                return True
            if attempt < max_swipes:
                self._adb.shell("input", "swipe", str(cx), str(y_from), str(cx), str(y_to), "260")
                time.sleep(0.35)
        return False
