"""Extract the 17 animated player sprites from the round-screen firmware's PlayerSprites.h.

The header holds, per frame, a 48x48 RGB565 colour table and an 8-bit alpha table.
Each frame is written as an RGBA PNG so the watch can draw the same vehicle marker.

Usage: python -I extract_player_sprites.py <PlayerSprites.h> <output_dir>
"""
import os
import re
import struct
import sys
import zlib

SIZE = 48
COUNT = 17


def parse_header(path):
    src = open(path, encoding="utf-8").read()
    tables = {}
    # Colours are written as 0x.. RGB565 hex, alpha as plain decimal bytes.
    patterns = {"rgb": r"0x([0-9A-Fa-f]+)", "alpha": r"(\d+)"}
    for kind in ("rgb", "alpha"):
        pattern = r"static const uint(?:16|8)_t PROGMEM ps_%s_(\d+)\[2304\] = \{(.*?)\};" % kind
        for m in re.finditer(pattern, src, re.S):
            values = [int(v, 16 if kind == "rgb" else 10) for v in re.findall(patterns[kind], m.group(2))]
            if len(values) != SIZE * SIZE:
                raise ValueError("ps_%s_%s has %d values" % (kind, m.group(1), len(values)))
            tables[(kind, int(m.group(1)))] = values
    return tables


def rgb565_to_rgb(v):
    r5 = (v >> 11) & 0x1F
    g6 = (v >> 5) & 0x3F
    b5 = v & 0x1F
    return ((r5 << 3) | (r5 >> 2), (g6 << 2) | (g6 >> 4), (b5 << 3) | (b5 >> 2))


def chunk(tag, payload):
    body = tag + payload
    return struct.pack(">I", len(payload)) + body + struct.pack(">I", zlib.crc32(body) & 0xFFFFFFFF)


def write_png(path, rgba_rows):
    raw = b"".join(b"\x00" + row for row in rgba_rows)
    png = b"\x89PNG\r\n\x1a\n"
    png += chunk(b"IHDR", struct.pack(">IIBBBBB", SIZE, SIZE, 8, 6, 0, 0, 0))
    png += chunk(b"IDAT", zlib.compress(raw, 9))
    png += chunk(b"IEND", b"")
    with open(path, "wb") as f:
        f.write(png)


def main():
    if len(sys.argv) != 3:
        sys.exit(__doc__)
    tables = parse_header(sys.argv[1])
    os.makedirs(sys.argv[2], exist_ok=True)
    for i in range(COUNT):
        rgb = tables[("rgb", i)]
        alpha = tables[("alpha", i)]
        rows = []
        for y in range(SIZE):
            row = bytearray()
            for x in range(SIZE):
                r, g, b = rgb565_to_rgb(rgb[y * SIZE + x])
                row += bytes((r, g, b, alpha[y * SIZE + x]))
            rows.append(bytes(row))
        write_png(os.path.join(sys.argv[2], "player_%d.png" % i), rows)
        print("player_%d.png" % i)


if __name__ == "__main__":
    main()
