"""Host-only unit tests for stdlib PNG luminance decoding across filter types."""
from __future__ import annotations

import struct
import zlib
from pathlib import Path

import pytest

from yaime_e2e.helpers.image import png_bytes_region_mean_luma, png_region_mean_luma


def _make_solid_png(width: int, height: int, rgb: tuple[int, int, int], rgba: bool = False, ftype: int = 0) -> bytes:
    color_type = 6 if rgba else 2
    bpp = 4 if rgba else 3
    pixel = bytes((*rgb, 255)) if rgba else bytes(rgb)
    raw_row = pixel * width
    prev = bytes(len(raw_row))

    rows = bytearray()
    for _ in range(height):
        rows.append(ftype)
        if ftype == 0:
            rows.extend(raw_row)
        elif ftype == 1:
            for i, val in enumerate(raw_row):
                left = raw_row[i - bpp] if i >= bpp else 0
                rows.append((val - left) & 0xFF)
        elif ftype == 2:
            for i, val in enumerate(raw_row):
                rows.append((val - prev[i]) & 0xFF)
        elif ftype == 3:
            for i, val in enumerate(raw_row):
                left = raw_row[i - bpp] if i >= bpp else 0
                rows.append((val - ((left + prev[i]) >> 1)) & 0xFF)
        elif ftype == 4:
            for i, val in enumerate(raw_row):
                a = raw_row[i - bpp] if i >= bpp else 0
                b = prev[i]
                c = prev[i - bpp] if i >= bpp else 0
                p = a + b - c
                pa, pb, pc = abs(p - a), abs(p - b), abs(p - c)
                pr = a if (pa <= pb and pa <= pc) else (b if pb <= pc else c)
                rows.append((val - pr) & 0xFF)
        prev = raw_row

    def chunk(ctype: bytes, payload: bytes) -> bytes:
        crc = zlib.crc32(ctype + payload) & 0xFFFFFFFF
        return struct.pack(">I4s", len(payload), ctype) + payload + struct.pack(">I", crc)

    ihdr = struct.pack(">IIBBBBB", width, height, 8, color_type, 0, 0, 0)
    idat = zlib.compress(bytes(rows))
    return b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", ihdr) + chunk(b"IDAT", idat) + chunk(b"IEND", b"")


@pytest.mark.parametrize("ftype", [0, 1, 2, 3, 4])
@pytest.mark.parametrize("rgba", [False, True])
def test_png_luma_decodes_all_filters_rgb_and_rgba(ftype: int, rgba: bool) -> None:
    rgb = (100, 150, 200)
    expected = 0.2126 * 100 + 0.7152 * 150 + 0.0722 * 200
    data = _make_solid_png(16, 12, rgb, rgba=rgba, ftype=ftype)
    luma = png_bytes_region_mean_luma(data, 0, 0, 16, 12, step_x=1)
    assert luma == pytest.approx(expected, abs=0.01)


def test_png_region_mean_luma_reads_file_and_clamps_bounds(tmp_path: Path) -> None:
    p = tmp_path / "white.png"
    p.write_bytes(_make_solid_png(8, 8, (255, 255, 255)))
    assert png_region_mean_luma(p, -10, -10, 999, 999) == pytest.approx(255.0, abs=0.01)
