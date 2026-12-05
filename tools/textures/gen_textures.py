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
    size = len(pixels)
    rows = [bytes([0]) + b"".join(bytes(p) for p in row) for row in pixels]

    def chunk(tag, data):
        return struct.pack(">I", len(data)) + tag + data + struct.pack(">I", zlib.crc32(tag + data) & 0xFFFFFFFF)

    return (b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", struct.pack(">IIBBBBB", size, size, 8, 6, 0, 0, 0))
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


STEAM_SIZE = 32
STEAM_FRAMES = 8


def smooth_noise(x, y, seed, cell):
    """Билинейный шум с ячейкой cell пикселей."""
    gx, gy = x / cell, y / cell
    x0, y0 = int(math.floor(gx)), int(math.floor(gy))
    fx, fy = gx - x0, gy - y0
    fx, fy = fx * fx * (3 - 2 * fx), fy * fy * (3 - 2 * fy)
    a = noise(x0, y0, seed) * (1 - fx) + noise(x0 + 1, y0, seed) * fx
    b = noise(x0, y0 + 1, seed) * (1 - fx) + noise(x0 + 1, y0 + 1, seed) * fx
    return a * (1 - fy) + b * fy


def steam_frame(frame):
    """Мягкий клуб пара: белый, края размыты шумом; к концу жизни рвётся и редеет."""
    t = frame / (STEAM_FRAMES - 1)
    c = (STEAM_SIZE - 1) / 2
    px = []
    for y in range(STEAM_SIZE):
        row = []
        for x in range(STEAM_SIZE):
            r = math.hypot(x - c, y - c) / c
            n = 0.6 * smooth_noise(x, y, 7 + frame, 6) + 0.4 * smooth_noise(x, y, 31 + frame, 3)
            edge = 1.0 - r * (0.9 + 0.5 * t) + (n - 0.5) * (0.5 + 0.6 * t)
            a = max(0.0, min(1.0, edge * 1.6)) * (1.0 - 0.45 * t) * (0.75 + 0.25 * n)
            row.append((255, 255, 255, int(a * 255)))
        px.append(row)
    return px


def main(assets):
    os.makedirs(f"{assets}/textures/particle", exist_ok=True)
    for frame in range(STEAM_FRAMES):
        with open(f"{assets}/textures/particle/steam_{frame}.png", "wb") as f:
            f.write(png(steam_frame(frame)))
    for folder, name, fn in (("block", "black_powder", black_powder), ("item", "smoke_canister", smoke_canister)):
        os.makedirs(f"{assets}/textures/{folder}", exist_ok=True)
        with open(f"{assets}/textures/{folder}/{name}.png", "wb") as f:
            f.write(png(fn()))


if __name__ == "__main__":
    main(sys.argv[1])
