"""Host-only unit tests for normalized keyboard layout geometry maps."""
from __future__ import annotations

import pytest

from yaime_e2e.driver.layouts import LAYOUT_MAPS


@pytest.mark.parametrize(
    ("layout_name", "required_keys"),
    [
        ("pinyin26", set("abcdefghijklmnopqrstuvwxyz") | {"shift", "sep", "backspace", "123", "sym", "comma", "space", "lang", "enter"}),
        ("luanxu17_uniform", {"h", "s", "z", "b", "x", "m", "backspace", "123", "sym", "comma", "space", "lang", "enter"}),
        ("luanxu17_split", {"h", "m", "p0", "p1", "p2", "p3", "backspace", "123", "sym", "space", "lang", "enter"}),
        ("en_qwerty26", set("abcdefghijklmnopqrstuvwxyz") | {"shift", "backspace", "123", "sym", "comma", "space", "period", "lang", "enter"}),
        ("en_t9", {"p0", "p1", "p2", "p3", "1", "2", "3", "4", "5", "6", "7", "8", "9", "shift", "backspace", "sym", "123", "lang", "space", "enter"}),
        ("numpad9", {"+", "-", "*", "/", ".", "0", "1", "9", "space", "backspace", "sym", "return", "enter"}),
    ],
)
def test_layout_map_keys_and_normalized_bounds(layout_name: str, required_keys: set[str]) -> None:
    layout = LAYOUT_MAPS[layout_name]
    assert required_keys.issubset(layout.keys())

    for key_name, (left, top, right, bottom) in layout.items():
        assert 0.0 <= left < right <= 1.0001, f"{layout_name}.{key_name}: bad x bounds ({left}, {right})"
        assert 0.0 <= top < bottom <= 1.0001, f"{layout_name}.{key_name}: bad y bounds ({top}, {bottom})"


def test_luanxu17_split_center_strip_sits_between_left_and_right_blocks() -> None:
    split = LAYOUT_MAPS["luanxu17_split"]
    left_block_right = split["z"][2]
    center_left = split["p0"][0]
    center_right = split["p0"][2]
    right_block_left = split["b"][0]
    assert pytest.approx(left_block_right) == center_left
    assert pytest.approx(center_right) == right_block_left
