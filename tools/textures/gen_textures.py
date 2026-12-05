"""Текстуры блоков и предметов мода 16×16 (кроме триножника — tools/model/gen_tripod.py).

Запуск: python3 tools/textures/gen_textures.py src/main/resources/assets/wotw
"""
import math
import os
import struct
import sys
import zlib

SIZE = 16


def noise(x, y, seed):
    h = (x * 374761393 + y * 668265263 + seed * 982451653) & 0xFFFFFFFF
    h = ((h ^ (h >> 13)) * 1274126177) & 0xFFFFFFFF
    return ((h ^ (h >> 16)) & 0xFFFF) / 65535.0


def png(pixels):
    rows = [bytes([0]) + b"".join(bytes(p) for p in row) for row in pixels]

    def chunk(tag, data):
        return struct.pack(">I", len(data)) + tag + data + struct.pack(">I", zlib.crc32(tag + data) & 0xFFFFFFFF)

    return (b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", struct.pack(">IIBBBBB", SIZE, SIZE, 8, 6, 0, 0, 0))
            + chunk(b"IDAT", zlib.compress(b"".join(rows), 9)) + chunk(b"IEND", b""))


def black_powder():
    """Сажа: почти чёрная, с крупинками и редкими серыми искрами."""
    px = []
    for y in range(SIZE):
        row = []
        for x in range(SIZE):
            n = noise(x, y, 1)
            v = int(14 + 22 * n)
            if noise(x, y, 2) > 0.93:
                v = 70
            row.append((v, v, int(v * 1.05), 255))
        px.append(row)
    return px


def smoke_canister():
    """Цилиндрическая канистра: тёмный металл с латунными обручами."""
    px = [[(0, 0, 0, 0)] * SIZE for _ in range(SIZE)]
    for y in range(3, 13):
        for x in range(5, 11):
            u = (x - 5 + 0.5) / 6
            shade = 0.55 + 0.6 * math.sin(math.pi * u) ** 0.7
            base = (150, 112, 48) if y in (4, 11) else (64, 66, 72)
            px[y][x] = tuple(min(255, int(c * shade)) for c in base) + (255,)
    for x in range(6, 10):
        px[2][x] = (40, 40, 44, 255)
    return px


def main(assets):
    for folder, name, fn in (("block", "black_powder", black_powder), ("item", "smoke_canister", smoke_canister)):
        os.makedirs(f"{assets}/textures/{folder}", exist_ok=True)
        with open(f"{assets}/textures/{folder}/{name}.png", "wb") as f:
            f.write(png(fn()))


if __name__ == "__main__":
    main(sys.argv[1])
