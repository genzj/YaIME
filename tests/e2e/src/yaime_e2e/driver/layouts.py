"""Normalized [0..1] key rectangle maps mirroring YaIME's Kotlin layout definitions."""
from __future__ import annotations

from typing import Dict, Tuple

from yaime_e2e.driver.models import Rect


def _build_luanxu17_uniform_map() -> Dict[str, Rect]:
    row_h = 0.25
    col_w = 1.0 / 6.0
    m: Dict[str, Rect] = {}
    r1 = ["h", "s", "z", "b", "x", "m"]
    r2 = ["l", "d", "y", "w", "j", "n"]
    r3 = ["c", "q", "g", "f", "t", "backspace"]
    for c, k in enumerate(r1):
        m[k] = (c * col_w, 0.0, (c + 1) * col_w, row_h)
    for c, k in enumerate(r2):
        m[k] = (c * col_w, row_h, (c + 1) * col_w, 2 * row_h)
    for c, k in enumerate(r3):
        m[k] = (c * col_w, 2 * row_h, (c + 1) * col_w, 3 * row_h)
    widths = [("123", 0.14), ("sym", 0.12), ("comma", 0.12), ("space", 0.34), ("lang", 0.13), ("enter", 0.15)]
    x = 0.0
    for k, w in widths:
        m[k] = (x, 0.75, min(1.0, x + w), 1.0)
        x += w
    return m


def _build_luanxu17_split_map() -> Dict[str, Rect]:
    row_h = 0.25
    center_w = 0.11
    side_w = (1.0 - center_w) / 6.0
    right_start = 3 * side_w + center_w

    def col_bounds(col_idx: int) -> Tuple[float, float]:
        if col_idx < 3:
            return col_idx * side_w, (col_idx + 1) * side_w
        rc = col_idx - 3
        return right_start + rc * side_w, right_start + (rc + 1) * side_w

    m: Dict[str, Rect] = {}
    rows = [
        ["h", "s", "z", "b", "x", "m"],
        ["l", "d", "y", "w", "j", "n"],
        ["c", "q", "g", "f", "t", "backspace"],
    ]
    for r, keys in enumerate(rows):
        for c, k in enumerate(keys):
            left, right = col_bounds(c)
            m[k] = (left, r * row_h, right, (r + 1) * row_h)

    center_l = 3 * side_w
    center_r = center_l + center_w
    ph = 0.75 / 4.0
    for idx, name in enumerate(["p0", "p1", "p2", "p3"]):
        m[name] = (center_l, idx * ph, center_r, (idx + 1) * ph)

    widths = [("123", 0.15), ("sym", 0.13), ("space", 0.42), ("lang", 0.14), ("enter", 0.16)]
    x = 0.0
    for k, w in widths:
        m[k] = (x, 0.75, min(1.0, x + w), 1.0)
        x += w
    return m


def _build_pinyin26_map() -> Dict[str, Rect]:
    row_h = 0.25
    m: Dict[str, Rect] = {}
    for i, ch in enumerate("qwertyuiop"):
        m[ch] = (i * 0.10, 0.0, (i + 1) * 0.10, row_h)
    for i, ch in enumerate("asdfghjkl"):
        m[ch] = (0.05 + i * 0.10, row_h, 0.05 + (i + 1) * 0.10, 2 * row_h)
    m["shift"] = (0.0, 2 * row_h, 0.15, 3 * row_h)
    m["sep"] = (0.0, 2 * row_h, 0.15, 3 * row_h)
    for i, ch in enumerate("zxcvbnm"):
        m[ch] = (0.15 + i * 0.10, 2 * row_h, 0.15 + (i + 1) * 0.10, 3 * row_h)
    m["backspace"] = (0.85, 2 * row_h, 1.0, 3 * row_h)
    widths = [
        ("123", 0.14),
        ("sym", 0.12),
        ("comma", 0.12),
        ("space", 0.34),
        ("lang", 0.13),
        ("enter", 0.15),
    ]
    x = 0.0
    for k, w in widths:
        m[k] = (x, 0.75, min(1.0, x + w), 1.0)
        x += w
    return m


def _build_en26_map() -> Dict[str, Rect]:
    row_h = 0.25
    m: Dict[str, Rect] = {}
    for i, ch in enumerate("qwertyuiop"):
        m[ch] = (i * 0.10, 0.0, (i + 1) * 0.10, row_h)
    for i, ch in enumerate("asdfghjkl"):
        m[ch] = (0.05 + i * 0.10, row_h, 0.05 + (i + 1) * 0.10, 2 * row_h)
    m["shift"] = (0.0, 2 * row_h, 0.15, 3 * row_h)
    for i, ch in enumerate("zxcvbnm"):
        m[ch] = (0.15 + i * 0.10, 2 * row_h, 0.15 + (i + 1) * 0.10, 3 * row_h)
    m["backspace"] = (0.85, 2 * row_h, 1.0, 3 * row_h)
    widths = [("123", 0.13), ("sym", 0.10), ("comma", 0.09), ("space", 0.32), ("period", 0.09), ("lang", 0.12), ("enter", 0.15)]
    x = 0.0
    for k, w in widths:
        m[k] = (x, 0.75, min(1.0, x + w), 1.0)
        x += w
    return m


def _build_en_t9_map() -> Dict[str, Rect]:
    row_h = 0.25
    left_w = 0.16
    right_w = 0.18
    mid_w = (1.0 - left_w - right_w) / 3.0
    m: Dict[str, Rect] = {}
    ph = 0.75 / 4.0
    for i in range(4):
        m[f"p{i}"] = (0.0, i * ph, left_w, (i + 1) * ph)
    digits = ["1", "2", "3", "4", "5", "6", "7", "8", "9"]
    for idx, d in enumerate(digits):
        r, c = divmod(idx, 3)
        left = left_w + c * mid_w
        m[d] = (left, r * row_h, left + mid_w, (r + 1) * row_h)
    right_l = 1.0 - right_w
    m["backspace"] = (right_l, 0.0, 1.0, row_h)
    m["shift"] = (right_l, row_h, 1.0, 2 * row_h)
    m["sym"] = (right_l, 2 * row_h, 1.0, 3 * row_h)
    m["123"] = (0.0, 0.75, 0.16, 1.0)
    m["lang"] = (0.16, 0.75, 0.32, 1.0)
    m["space"] = (0.32, 0.75, 0.82, 1.0)
    m["enter"] = (0.82, 0.75, 1.0, 1.0)
    return m


def _build_numpad9_map() -> Dict[str, Rect]:
    row_h = 0.25
    left_w = 0.18
    right_w = 0.20
    col_w = (1.0 - left_w - right_w) / 3.0
    m: Dict[str, Rect] = {}
    for i, op in enumerate(["+", "-", "*", "/"]):
        m[op] = (0.0, i * row_h, left_w, (i + 1) * row_h)
    for idx, d in enumerate("123456789"):
        r, c = divmod(idx, 3)
        left = left_w + c * col_w
        m[d] = (left, r * row_h, left + col_w, (r + 1) * row_h)
    m["."] = (left_w, 0.75, left_w + col_w, 1.0)
    m["0"] = (left_w + col_w, 0.75, left_w + 2 * col_w, 1.0)
    m["space"] = (left_w + 2 * col_w, 0.75, 1.0 - right_w, 1.0)
    rl = 1.0 - right_w
    m["backspace"] = (rl, 0.0, 1.0, row_h)
    m["sym"] = (rl, row_h, 1.0, 2 * row_h)
    m["return"] = (rl, 2 * row_h, 1.0, 3 * row_h)
    m["enter"] = (rl, 3 * row_h, 1.0, 1.0)
    return m


LAYOUT_MAPS: Dict[str, Dict[str, Rect]] = {
    "pinyin26": _build_pinyin26_map(),
    "luanxu17_uniform": _build_luanxu17_uniform_map(),
    "luanxu17_split": _build_luanxu17_split_map(),
    "en_qwerty26": _build_en26_map(),
    "en_t9": _build_en_t9_map(),
    "numpad9": _build_numpad9_map(),
}
