#!/usr/bin/env python3
"""Draw the ShiftIron home-screen icons with the stdlib only."""

import struct
import zlib
from pathlib import Path


def chunk(tag: bytes, data: bytes) -> bytes:
    return struct.pack(">I", len(data)) + tag + data + struct.pack(">I", zlib.crc32(tag + data) & 0xFFFFFFFF)


def write_png(path: Path, size: int, pixel) -> None:
    raw = bytearray()
    for y in range(size):
        raw.append(0)
        for x in range(size):
            raw.extend(pixel(x, y))
    ihdr = struct.pack(">IIBBBBB", size, size, 8, 6, 0, 0, 0)
    png = b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", ihdr) + chunk(b"IDAT", zlib.compress(bytes(raw), 9)) + chunk(b"IEND", b"")
    path.write_bytes(png)


def blend(a, b, t):
    return tuple(int(a[i] + (b[i] - a[i]) * t) for i in range(4))


def icon(size: int):
    def pixel(x: int, y: int):
        nx = (x + 0.5) / size
        ny = (y + 0.5) / size
        bg = (14, 17, 22, 255)
        # Keep the mark inside the maskable safe zone.
        if not (0.16 < nx < 0.84 and 0.40 < ny < 0.60):
            plate = False
        else:
            plate = False
        color = bg
        # Collar plates
        if 0.20 < nx < 0.30 and 0.40 < ny < 0.60:
            color = (143, 180, 212, 255)
            plate = True
        if 0.70 < nx < 0.80 and 0.40 < ny < 0.60:
            color = (143, 180, 212, 255)
            plate = True
        # Inner plates
        if 0.30 < nx < 0.38 and 0.43 < ny < 0.57:
            color = (0, 212, 255, 255)
        if 0.62 < nx < 0.70 and 0.43 < ny < 0.57:
            color = (0, 212, 255, 255)
        # Bar
        if 0.22 < nx < 0.78 and 0.475 < ny < 0.525:
            color = (0, 212, 255, 255)
        if plate and (nx < 0.215 or nx > 0.785 or ny < 0.41 or ny > 0.59):
            color = bg
        return color

    return pixel


def main() -> None:
    public = Path(__file__).resolve().parents[1] / "public"
    write_png(public / "icon-192.png", 192, icon(192))
    write_png(public / "icon-512.png", 512, icon(512))


if __name__ == "__main__":
    main()
