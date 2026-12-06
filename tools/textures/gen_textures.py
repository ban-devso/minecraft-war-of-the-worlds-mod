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


def shell(band):
    """Артиллерийский выстрел: латунная гильза снизу, стальной снаряд с цветным пояском."""
    px = [[(0, 0, 0, 0)] * SIZE for _ in range(SIZE)]
    for y in range(SIZE):
        for x in range(SIZE):
            # Снаряд идёт по диагонали снизу-слева вверх-вправо
            t = (x + (SIZE - 1 - y)) / (2 * (SIZE - 1))
            d = abs(x - (SIZE - 1 - y)) / 2
            radius = 2.6 if t < 0.82 else 2.6 * (1 - (t - 0.82) / 0.18) + 0.3
            if d > radius or t < 0.08 or t > 0.98:
                continue
            shade = 1.0 - 0.35 * d / max(radius, 0.1)
            if t < 0.45:
                c = (196, 150, 72)
            elif 0.5 < t < 0.56:
                c = band
            else:
                c = (92, 96, 104)
            n = 1 + 0.08 * (noise(x, y, 5) - 0.5)
            px[y][x] = tuple(min(255, int(ch * shade * n)) for ch in c) + (255,)
    return px


def field_gun():
    """Иконка полевой пушки: колесо и ствол."""
    px = [[(0, 0, 0, 0)] * SIZE for _ in range(SIZE)]
    cx, cy, r = 5.5, 10.5, 4.6
    for y in range(SIZE):
        for x in range(SIZE):
            d = math.hypot(x - cx, y - cy)
            if abs(d - r) < 0.8:
                px[y][x] = (110, 78, 46, 255)
            elif d < 1.3:
                px[y][x] = (60, 62, 66, 255)
            elif d < r and (abs(x - cx) < 0.5 or abs(y - cy) < 0.5):
                px[y][x] = (128, 92, 56, 255)
    for i in range(12):
        x, y = 4 + i, 9 - i * 0.55
        for w in range(-1, 2):
            yy = int(round(y + w * 0.6))
            if 0 <= yy < SIZE and x < SIZE:
                px[yy][x] = (70, 73, 80, 255) if w else (104, 108, 116, 255)
    for i in range(7):
        x, y = 7 + i, 11 + i * 0.5
        if int(y) < SIZE:
            px[int(y)][x] = (84, 90, 86, 255)
    return px


def joint_assembly():
    """Суставной узел: шар шарнира в обойме с двумя проушинами."""
    px = [[(0, 0, 0, 0)] * SIZE for _ in range(SIZE)]
    for y in range(SIZE):
        for x in range(SIZE):
            d = math.hypot(x - 7.5, y - 7.5)
            if d < 3.6:
                k = 1.15 - 0.12 * math.hypot(x - 6.3, y - 6.3)
                px[y][x] = tuple(min(255, int(c * k)) for c in (150, 154, 160)) + (255,)
            elif d < 5.2:
                px[y][x] = (70, 73, 80, 255)
            elif abs(x - y) < 1.6 and d < 7.6:
                px[y][x] = (96, 100, 108, 255)
    return px


def armor_plate():
    """Бронеплита: выпуклый лист с заклёпками по краю."""
    px = [[(0, 0, 0, 0)] * SIZE for _ in range(SIZE)]
    for y in range(2, 14):
        for x in range(1, 15):
            edge = min(x - 1, 14 - x, y - 2, 13 - y)
            k = 0.75 + 0.06 * edge + 0.05 * (noise(x, y, 11) - 0.5)
            c = (126, 130, 137)
            if edge == 0:
                c = (64, 66, 72)
            elif edge == 1 and (x + y) % 3 == 0:
                c = (180, 184, 190)
            px[y][x] = tuple(min(255, int(ch * k)) for ch in c) + (255,)
    return px


def ray_generator():
    """Генератор луча: цилиндр-камера с зелёной линзой."""
    px = [[(0, 0, 0, 0)] * SIZE for _ in range(SIZE)]
    for y in range(3, 13):
        for x in range(2, 11):
            k = 0.7 + 0.5 * math.sin(math.pi * (y - 3) / 9)
            px[y][x] = tuple(min(255, int(c * k)) for c in (120, 124, 130)) + (255,)
    for y in range(SIZE):
        for x in range(SIZE):
            d = math.hypot(x - 11.5, y - 7.5)
            if d < 3.2:
                g = 1 - d / 3.2
                px[y][x] = (int(40 + 150 * g), int(140 + 115 * g), int(70 + 130 * g), 255)
            elif d < 4.2 and x > 9:
                px[y][x] = (56, 58, 63, 255)
    return px


def bleach(px):
    """Трава, убитая микробами: белёсая, с серым налётом."""
    out = []
    for row in px:
        line = []
        for (r, g, b, a) in row:
            if a == 0:
                line.append((0, 0, 0, 0))
            else:
                v = min(255, int(200 + (r - 100) * 0.25))
                line.append((v, v - 6, v - 10, a))
        out.append(line)
    return out


def red_weed():
    """Красная трава: тонкие мясистые побеги кроваво-красного цвета, крестом."""
    px = [[(0, 0, 0, 0)] * SIZE for _ in range(SIZE)]
    stems = [(3, 12, -0.25), (7, 15, 0.1), (11, 13, 0.3), (5, 9, -0.05), (13, 8, 0.2), (9, 11, -0.3)]
    for x0, height, lean in stems:
        for t in range(height):
            y = SIZE - 1 - t
            x = int(round(x0 + lean * t + 0.6 * math.sin(t * 0.9 + x0)))
            if 0 <= x < SIZE:
                k = 0.6 + 0.4 * t / height
                px[y][x] = (int(150 * k + 40), int(22 * k), int(26 * k), 255)
                if t % 3 == 2 and 0 <= x + 1 < SIZE:
                    px[y][x + 1] = (int(190 * k), int(40 * k), int(36 * k), 255)
    return px


def red_weed_mat():
    """Красная тина: спутанный ковёр побегов на воде, с просветами."""
    px = [[(0, 0, 0, 0)] * SIZE for _ in range(SIZE)]
    for y in range(SIZE):
        for x in range(SIZE):
            n = noise(x, y, 77)
            if n > 0.28:
                k = 0.6 + 0.5 * noise(x * 3, y * 3, 78)
                px[y][x] = (min(255, int(160 * k)), int(28 * k), int(30 * k), 255)
    return px


# ---------- марсианский сплав: иконки ----------
# Маски 16×16: H — металл сплава, h — его тень, w — дерево рукояти, k — тёмная кромка
ALLOY = (186, 196, 194)
ALLOY_DARK = (104, 116, 116)
WOOD = (110, 78, 44)
EDGE = (52, 58, 60)

MASKS = {
    "martian_alloy_sword": [
        "..............kk", ".............kHk", "............kHhk", "...........kHhk.",
        "..........kHhk..", ".........kHhk...", "........kHhk....", ".......kHhk.....",
        "..kk..kHhk......", "..kHkkHhk.......", "...kHHhk........", "...kwHk.........",
        "..kwkkHk........", ".kwk..kk........", "kwk.............", "kk.............."],
    "martian_alloy_pickaxe": [
        "....kkkkkk......", "..kkHHHHHHkk....", ".kHHhhhhhhHHk...", ".kHhk...kkwhHk..",
        "..kk....kwk.kHk.", "........kwk..kHk", ".......kwk...kHk", "......kwk.....kk",
        ".....kwk........", "....kwk.........", "...kwk..........", "..kwk...........",
        ".kwk............", "kwk.............", "kk..............", "................"],
    "martian_alloy_axe": [
        ".....kkk........", "....kHHHk.......", "...kHHhHHk......", "..kHHhhkwk......",
        "..kHhhkwk.......", "...kkkwk........", ".....kwk........", "....kwk.........",
        "...kwk..........", "..kwk...........", ".kwk............", "kwk.............",
        "kk..............", "................", "................", "................"],
    "martian_alloy_shovel": [
        "...........kkk..", "..........kHHHk.", ".........kHHhHk.", "........kHHhhk..",
        "........kHhhk...", ".......kwkkk....", "......kwk.......", ".....kwk........",
        "....kwk.........", "...kwk..........", "..kwk...........", ".kwk............",
        "kwk.............", "kk..............", "................", "................"],
    "martian_alloy_hoe": [
        "........kkkk....", ".......kHHHHk...", "......kHhkkwk...", ".......kk.kwk...",
        "........kwk.....", ".......kwk......", "......kwk.......", ".....kwk........",
        "....kwk.........", "...kwk..........", "..kwk...........", ".kwk............",
        "kwk.............", "kk..............", "................", "................"],
    "martian_alloy_ingot": [
        "................", "................", "................", "................",
        "................", "....kkkkkkkk....", "...kHHHHHHHHk...", "..kHHHHHHHHhhk..",
        ".kHhhhhhhhhhhk..", ".kkkkkkkkkkkk...", "................", "................",
        "................", "................", "................", "................"],
    "martian_alloy_helmet": [
        "................", "................", "....kkkkkkkk....", "...kHHHHHHHHk...",
        "..kHHHHHHHHHHk..", "..kHhkkkkkkhHk..", "..kHk......kHk..", "..kHk......kHk..",
        "..kkk......kkk..", "................", "................", "................",
        "................", "................", "................", "................"],
    "martian_alloy_chestplate": [
        "................", "..kkk......kkk..", "..kHHk....kHHk..", "..kHHHkkkkHHHk..",
        "...kHHHHHHHHk...", "...kHHhHHhHHk...", "....kHHHHHHk....", "....kHhHHhHk....",
        "....kHHHHHHk....", "....kHhhhhHk....", "....kkkkkkkk....", "................",
        "................", "................", "................", "................"],
    "martian_alloy_leggings": [
        "................", "....kkkkkkkk....", "....kHHHHHHk....", "....kHhhhhHk....",
        "....kHHkkHHk....", "....kHHk.kHHk...", "....kHHk.kHHk...", "...kHHk..kHHk...",
        "...kHhk..kHhk...", "...kHhk..kHhk...", "...kkkk..kkkk...", "................",
        "................", "................", "................", "................"],
    "martian_alloy_boots": [
        "................", "................", "................", "................",
        "...kkk....kkk...", "...kHk....kHk...", "...kHk....kHk...", "...kHk....kHk...",
        "..kHHk...kHHk...", ".kHHhk..kHHhk...", ".kkkkk..kkkkk...", "................",
        "................", "................", "................", "................"],
}


def mask_icon(rows, glow=False):
    px = [[(0, 0, 0, 0)] * SIZE for _ in range(SIZE)]
    for y, row in enumerate(rows):
        for x, ch in enumerate(row):
            n = 1 + 0.06 * (noise(x, y, 91) - 0.5)
            if ch == "H":
                c = ALLOY
            elif ch == "h":
                c = ALLOY_DARK
            elif ch == "w":
                c = WOOD
            elif ch == "k":
                c = EDGE
            else:
                continue
            px[y][x] = tuple(min(255, int(v * n)) for v in c) + (255,)
    return px


def alloy_scrap():
    """Куски сплава: рваные обломки с опалёнными краями."""
    px = [[(0, 0, 0, 0)] * SIZE for _ in range(SIZE)]
    for cx, cy, r in ((5, 6, 3.4), (10, 9, 3.0), (6, 11, 2.4)):
        for y in range(SIZE):
            for x in range(SIZE):
                d = math.hypot(x - cx, y - cy) + 1.2 * (noise(x, y, 93) - 0.5)
                if d < r:
                    c = ALLOY if d < r - 1.2 else EDGE
                    k = 0.85 + 0.3 * noise(x * 3, y * 3, 94)
                    px[y][x] = tuple(min(255, int(v * k)) for v in c) + (255,)
    return px


def hand_heat_ray():
    """Ручной луч: снятый с машины генератор-камера с рукоятью и зелёной линзой."""
    px = ray_generator()
    for y in range(11, 16):
        for x in range(3, 6):
            px[y][x] = (70, 60, 50, 255)
    return px


def link_terminal():
    """Терминал связи: вырванный из машины блок с зелёным экраном и антенной."""
    px = [[(0, 0, 0, 0)] * SIZE for _ in range(SIZE)]
    for y in range(4, 15):
        for x in range(3, 13):
            edge = x in (3, 12) or y in (4, 14)
            k = 0.85 + 0.25 * noise(x, y, 97)
            c = EDGE if edge else ALLOY_DARK
            px[y][x] = tuple(min(255, int(v * k)) for v in c) + (255,)
    for y in range(6, 11):
        for x in range(5, 11):
            g = 0.75 + 0.25 * ((y % 2) == 0)
            px[y][x] = (int(60 * g), int(230 * g), int(110 * g), 255)
    for x in (5, 7, 9):
        px[12][x] = ALLOY + (255,)
    for y in range(0, 4):
        px[y][11] = EDGE + (255,)
    px[0][11] = (120, 255, 150, 255)
    return px


def armor_layer(legs):
    """Слой брони 64×32: сплав пластинами с заклёпками по всей развёртке."""
    w, h = 64, 32
    px = [[(0, 0, 0, 0)] * w for _ in range(h)]
    for y in range(h):
        for x in range(w):
            seam = (x % 8 == 0) or (y % 6 == 0)
            k = 0.82 + 0.22 * noise(x, y, 95 + legs)
            c = EDGE if seam else ALLOY
            if not seam and (x % 8 == 1 and y % 6 == 1):
                c = (220, 228, 226)
            px[y][x] = tuple(min(255, int(v * k)) for v in c) + (255,)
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


def png_wide(pixels):
    height, width = len(pixels), len(pixels[0])
    rows = [bytes([0]) + b"".join(bytes(p) for p in row) for row in pixels]

    def chunk(tag, data):
        return struct.pack(">I", len(data)) + tag + data + struct.pack(">I", zlib.crc32(tag + data) & 0xFFFFFFFF)

    return (b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", struct.pack(">IIBBBBB", width, height, 8, 6, 0, 0, 0))
            + chunk(b"IDAT", zlib.compress(b"".join(rows), 9)) + chunk(b"IEND", b""))


def main(assets):
    for name, rows in MASKS.items():
        with open(f"{assets}/textures/item/{name}.png", "wb") as f:
            f.write(png(mask_icon(rows)))
    with open(f"{assets}/textures/item/martian_alloy_scrap.png", "wb") as f:
        f.write(png(alloy_scrap()))
    with open(f"{assets}/textures/item/hand_heat_ray.png", "wb") as f:
        f.write(png(hand_heat_ray()))
    with open(f"{assets}/textures/item/link_terminal.png", "wb") as f:
        f.write(png(link_terminal()))
    os.makedirs(f"{assets}/textures/models/armor", exist_ok=True)
    for layer, legs in ((1, 0), (2, 1)):
        with open(f"{assets}/textures/models/armor/martian_alloy_layer_{layer}.png", "wb") as f:
            f.write(png_wide(armor_layer(legs)))
    os.makedirs(f"{assets}/textures/particle", exist_ok=True)
    for frame in range(STEAM_FRAMES):
        with open(f"{assets}/textures/particle/steam_{frame}.png", "wb") as f:
            f.write(png(steam_frame(frame)))
    for folder, name, fn in (("block", "black_powder", black_powder), ("block", "red_weed", red_weed),
                             ("block", "red_weed_mat", red_weed_mat),
                             ("block", "red_weed_bleached", lambda: bleach(red_weed())),
                             ("block", "red_weed_mat_bleached", lambda: bleach(red_weed_mat())), ("item", "smoke_canister", smoke_canister),
                             ("item", "he_shell", lambda: shell((200, 50, 40))),
                             ("item", "shrapnel_shell", lambda: shell((230, 210, 90))),
                             ("item", "field_gun", field_gun), ("item", "joint_assembly", joint_assembly),
                             ("item", "armor_plate", armor_plate), ("item", "ray_generator", ray_generator)):
        os.makedirs(f"{assets}/textures/{folder}", exist_ok=True)
        with open(f"{assets}/textures/{folder}/{name}.png", "wb") as f:
            f.write(png(fn()))


if __name__ == "__main__":
    main(sys.argv[1])
