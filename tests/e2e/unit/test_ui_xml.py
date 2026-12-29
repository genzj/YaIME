"""Host-only unit tests for ElementTree uiautomator XML parsing and scrolling taps."""
from __future__ import annotations

from yaime_e2e.driver.ui_xml import UiHierarchy, find_node_by_text, parse_ui_nodes

SAMPLE_XML = """<?xml version='1.0' encoding='UTF-8' standalone='yes' ?>
<hierarchy rotation="0">
  <node index="0" text="" bounds="[0,0][1080,2400]">
    <node index="1" bounds="[40,300][1040,420]" text="外观主题" resource-id="info.genzj.yaime:id/theme_row" content-desc="theme" />
    <node index="2" text="重新部署 RIME 词库" bounds="[60,1800][1020,1920]" />
    <node index="3" text="剪贴板保留 30 天" bounds="[60,1200][1020,1300]" />
    <node index="4" text="invalid_bounds_node" bounds="bad" />
  </node>
</hierarchy>
"""


def test_parse_ui_nodes_handles_attribute_order_and_ignores_invalid_bounds() -> None:
    nodes = parse_ui_nodes(SAMPLE_XML)
    texts = [n.text for n in nodes]
    assert "外观主题" in texts
    assert "重新部署 RIME 词库" in texts
    assert "invalid_bounds_node" not in texts


def test_find_node_by_text_exact_and_substring_and_center() -> None:
    node = find_node_by_text(SAMPLE_XML, "外观主题", exact=True)
    assert node is not None
    assert node.center == (540, 360)

    sub = find_node_by_text(SAMPLE_XML, "保留 30 天", exact=False)
    assert sub is not None
    assert sub.text == "剪贴板保留 30 天"
    assert find_node_by_text(SAMPLE_XML, "不存在", exact=True) is None


def test_parse_ui_nodes_resilient_to_leading_noise_and_bad_xml() -> None:
    noisy = "UI hierchary dumped to: /sdcard/yaime_ui.xml\n" + SAMPLE_XML
    assert find_node_by_text(noisy, "重新部署 RIME 词库") is not None
    assert parse_ui_nodes("") == []
    assert parse_ui_nodes("<hierarchy><unclosed>") == []


class _FakeAdb:
    def __init__(self, xml_pages: list[str]):
        self._pages = list(xml_pages)
        self._idx = 0
        self.calls: list[tuple[str, ...]] = []

    def shell(self, *args: str, check: bool = True, timeout: int = 60) -> str:
        self.calls.append(args)
        if args and args[0] == "cat":
            page = self._pages[min(self._idx, len(self._pages) - 1)]
            return page
        if args[:2] == ("input", "swipe"):
            self._idx += 1
        return ""


def test_ui_hierarchy_tap_scrolling_swipes_until_found() -> None:
    adb = _FakeAdb(
        [
            '<hierarchy><node text="TopItem" bounds="[0,0][100,100]" /></hierarchy>',
            '<hierarchy><node text="30天" bounds="[100,500][300,600]" /></hierarchy>',
        ]
    )
    ui = UiHierarchy(adb)  # type: ignore[arg-type]
    assert ui.tap_scrolling("30天", max_swipes=3, pause_s=0.0) is True
    assert ("input", "tap", "200", "550") in adb.calls
    assert any(c[:2] == ("input", "swipe") for c in adb.calls)
