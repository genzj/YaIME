"""Pure-stdlib PNG luminance helpers for theme and visual verification."""
from __future__ import annotations

import struct
import zlib
from pathlib import Path
from typing import List


def png_bytes_region_mean_luma(
    data: bytes,
    x0: int,
    y0: int,
    x1: int,
    y1: int,
    step_x: int = 4,
) -> float:
    """Decode an 8-bit RGB/RGBA PNG from bytes and return mean relative luma [0..255] in [x0:x1, y0:y1]."""
    assert data[:8] == b"\x89PNG\r\n\x1a\n", "Invalid PNG header"
    pos = 8
    width = height = bit_depth = color_type = 0
    idat_chunks: List[bytes] = []
    while pos < len(data):
        length, ctype = struct.unpack(">I4s", data[pos : pos + 8])
        chunk = data[pos + 8 : pos + 8 + length]
        pos += 12 + length
        if ctype == b"IHDR":
            width, height, bit_depth, color_type = struct.unpack(">IIBB", chunk[:10])
        elif ctype == b"IDAT":
            idat_chunks.append(chunk)
        elif ctype == b"IEND":
            break
    assert bit_depth == 8 and color_type in (2, 6), (
        f"Unsupported PNG format depth={bit_depth} color={color_type}"
    )
    bpp = 4 if color_type == 6 else 3
    stride = width * bpp
    raw = zlib.decompress(b"".join(idat_chunks))

    rx0 = max(0, min(width - 1, x0))
    rx1 = max(rx0 + 1, min(width, x1))
    ry0 = max(0, min(height - 1, y0))
    ry1 = max(ry0 + 1, min(height, y1))

    prev = bytearray(stride)
    total_luma = 0.0
    count = 0
    offset = 0
    for y in range(ry1):
        ftype = raw[offset]
        offset += 1
        row = bytearray(raw[offset : offset + stride])
        offset += stride
        if ftype == 1:
            for i in range(bpp, stride):
                row[i] = (row[i] + row[i - bpp]) & 0xFF
        elif ftype == 2:
            for i in range(stride):
                row[i] = (row[i] + prev[i]) & 0xFF
        elif ftype == 3:
            for i in range(stride):
                left = row[i - bpp] if i >= bpp else 0
                row[i] = (row[i] + ((left + prev[i]) >> 1)) & 0xFF
        elif ftype == 4:
            for i in range(stride):
                a = row[i - bpp] if i >= bpp else 0
                b = prev[i]
                c = prev[i - bpp] if i >= bpp else 0
                p = a + b - c
                pa, pb, pc = abs(p - a), abs(p - b), abs(p - c)
                pr = a if (pa <= pb and pa <= pc) else (b if pb <= pc else c)
                row[i] = (row[i] + pr) & 0xFF
        if y >= ry0:
            for x in range(rx0, rx1, max(1, step_x)):
                idx = x * bpp
                total_luma += 0.2126 * row[idx] + 0.7152 * row[idx + 1] + 0.0722 * row[idx + 2]
                count += 1
        prev = row
    return total_luma / max(1, count)


def png_region_mean_luma(
    png_path: Path,
    x0: int,
    y0: int,
    x1: int,
    y1: int,
    step_x: int = 4,
) -> float:
    """Decode an 8-bit RGB/RGBA PNG file and return mean relative luma [0..255] in [x0:x1, y0:y1]."""
    return png_bytes_region_mean_luma(png_path.read_bytes(), x0, y0, x1, y1, step_x=step_x)
