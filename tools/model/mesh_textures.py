"""Тайлы материалов сеток триножника в атласе 1024×1024 (по 256 px).

u — вокруг оси детали (бесшовно по кругу), v — вдоль профиля.
Всё процедурное: шум, швы, заклёпки, потёки, патина.
"""
import math

import tripod_mesh as tm

T = tm.TILE


def _hash(x, y, seed):
    h = (x * 374761393 + y * 668265263 + seed * 2147483647) & 0xFFFFFFFF
    h = ((h ^ (h >> 13)) * 1274126177) & 0xFFFFFFFF
    return ((h ^ (h >> 16)) & 0xFFFF) / 65535.0


def value_noise(x, y, seed, period_x=None):
    """Билинейный шум; period_x делает его бесшовным по x."""
    x0, y0 = math.floor(x), math.floor(y)
    fx, fy = x - x0, y - y0
    fx, fy = fx * fx * (3 - 2 * fx), fy * fy * (3 - 2 * fy)
    x1 = x0 + 1
    if period_x:
        x0, x1 = x0 % period_x, x1 % period_x
    a = _hash(x0, y0, seed) * (1 - fx) + _hash(x1, y0, seed) * fx
    b = _hash(x0, y0 + 1, seed) * (1 - fx) + _hash(x1, y0 + 1, seed) * fx
    return a * (1 - fy) + b * fy


def fbm(u, v, seed, base=6, octaves=4):
    """Фрактальный шум в [0, 1], бесшовный по u."""
    total, amp, norm = 0.0, 1.0, 0.0
    freq = base
    for o in range(octaves):
        total += amp * value_noise(u * freq, v * freq, seed + o * 17, period_x=freq)
        norm += amp
        amp *= 0.5
        freq *= 2
    return total / norm


def smooth(e0, e1, x):
    t = min(1.0, max(0.0, (x - e0) / (e1 - e0)))
    return t * t * (3 - 2 * t)


def seam(coord, count, width):
    """Расстояние до ближайшего шва в долях ячейки → 1 на шве, 0 вдали."""
    d = abs((coord * count) % 1.0 - 0.5) * 2  # 1 на шве, 0 в центре ячейки
    return smooth(1.0 - width, 1.0, d)


def rivet(u, v, count_u, rows, radius):
    """Заклёпки на строках rows (по v) с шагом 1/count_u: (рельеф, есть ли)."""
    best = 0.0
    for row in rows:
        du = ((u * count_u) % 1.0 - 0.5) / count_u
        dv = v - row
        r = math.hypot(du, dv * 1.0)
        if r < radius:
            # Блик сверху-слева, тень снизу-справа
            best = 1.0 + 0.6 * (-(du + dv) / radius)
    return best


def mix(a, b, t):
    return tuple(a[i] + (b[i] - a[i]) * t for i in range(3))


def scale(c, k):
    return tuple(c[i] * k for i in range(3))


# ---------- материалы ----------
# Вся машина — сталь разных оттенков: без латуни и жёлтого, с царапинами,
# потёртостями у швов, пятнами и копотью. Светлое и тёмное — пятнами.

def scratches(u, v, seed, cells=10, density=0.16, width=0.005):
    """Светлые прямые царапины: в части ячеек сетки — отрезок со случайным наклоном."""
    cu, cv = u * cells, v * cells
    best = 0.0
    for dx in (-1, 0, 1):
        for dy in (-1, 0, 1):
            ix, iy = math.floor(cu) + dx, math.floor(cv) + dy
            h = _hash(ix % cells, iy, seed)
            if h > density:
                continue
            a = _hash(ix % cells, iy, seed + 1) * math.pi
            length = 0.3 + 0.9 * _hash(ix % cells, iy, seed + 2)
            ox = ix + _hash(ix % cells, iy, seed + 3)
            oy = iy + _hash(ix % cells, iy, seed + 4)
            px, py = cu - ox, cv - oy
            ex, ey = math.cos(a), math.sin(a)
            t = max(-length / 2, min(length / 2, px * ex + py * ey))
            d = math.hypot(px - ex * t, py - ey * t) / cells
            if d < width:
                best = max(best, (1 - d / width) * (0.5 + 0.5 * _hash(ix % cells, iy, seed + 5)))
    return best


def weathered(c, u, v, seed, scratch=0.35, blotch=0.22):
    """Общая «боевая» обработка: светлые и тёмные пятна, царапины."""
    spots = fbm(u, v, seed + 100, base=4)
    c = scale(c, 1.0 - blotch / 2 + blotch * spots)
    dark = smooth(0.6, 0.85, fbm(u, v, seed + 101, base=9))
    c = scale(c, 1.0 - 0.35 * dark)
    s = max(scratches(u, v, seed + 102), 0.5 * scratches(u, v, seed + 103, cells=24, density=0.1, width=0.003))
    return mix(c, scale(c, 1.0 + scratch * 1.2), s)


def hull(u, v, seed=1, panels=12, base=(146, 150, 156)):
    panel = math.floor(u * panels)
    tone = 0.86 + 0.24 * _hash(panel % panels, math.floor(v * 3), seed + 7)
    c = scale(base, tone * (0.92 + 0.12 * fbm(u, v, seed, base=5)))
    c = scale(c, 1.0 + 0.05 * (value_noise(u * 180, v * 30, seed + 9, period_x=180) - 0.5))
    vseam = seam(u + 0.5 / panels, panels, 0.06)
    hseam = max(smooth(0.012, 0.0, abs(v - 0.18)), smooth(0.012, 0.0, abs(v - 0.82)))
    line = max(vseam, hseam)
    # Потёртость вдоль швов: светлый ободок, сам шов тёмный
    wear = max(seam(u + 0.5 / panels, panels, 0.16), smooth(0.03, 0.0, abs(v - 0.18)),
               smooth(0.03, 0.0, abs(v - 0.82))) * fbm(u, v, seed + 3, base=14)
    c = scale(c, 1.0 + 0.35 * wear)
    c = scale(c, 1.0 - 0.6 * line)
    r = rivet(u, v, panels * 3, (0.15, 0.21, 0.79, 0.85), 0.011)
    if r:
        c = scale(c, 0.85 * r)
    drip = value_noise(u * 90, 0.0, seed + 5, period_x=90)
    streak = smooth(0.6, 1.0, drip) * smooth(1.0, 0.1, v) * 0.35
    c = scale(c, 1.0 - streak)
    return weathered(c, u, v, seed)


def bell(u, v):
    c = hull(u, 1.0 - v, seed=3, panels=10, base=(124, 127, 133))
    soot = smooth(0.4, 1.0, v) * (0.5 + 0.5 * fbm(u, v, 11, base=4))
    return mix(c, (34, 34, 36), 0.65 * soot)


def roof(u, v):
    """Стальная пагода: 16 фальцев с потёртыми рёбрами, чеканка, тёмные потёки."""
    base = (104, 108, 115)
    ham = value_noise(u * 64, v * 40, 21, period_x=64)
    ham2 = value_noise(u * 128, v * 80, 22, period_x=128)
    sector = math.floor(u * 16)
    tone = 0.85 + 0.25 * _hash(sector % 16, 0, 24)
    c = scale(base, tone * (0.84 + 0.2 * ham + 0.08 * ham2))
    c = scale(c, 0.85 + 0.25 * (1 - v))
    d = abs((u * 16) % 1.0 - 0.5) * 2
    ridge = smooth(0.9, 0.97, d) - 0.7 * smooth(0.97, 1.0, d)
    c = scale(c, 1.0 + 0.55 * ridge)
    drip = smooth(0.55, 1.0, value_noise(u * 70, v * 3, 33, period_x=70))
    c = scale(c, 1.0 - 0.4 * drip * smooth(0.0, 0.6, 1 - v))
    r = rivet(u, v, 32, (0.06,), 0.012)
    if r:
        c = scale(c, r)
    return weathered(c, u, v, 25, scratch=0.45)


def band(u, v):
    base = (126, 130, 137)
    c = scale(base, 0.85 + 0.2 * fbm(u, v, 41, base=8))
    c = scale(c, 1.0 + 0.08 * (value_noise(u * 200, v * 8, 42, period_x=200) - 0.5))
    return weathered(c, u, v, 43, scratch=0.5)


def iron(u, v):
    base = (62, 64, 70)
    c = scale(base, 0.8 + 0.35 * fbm(u, v, 51, base=7))
    rust = smooth(0.7, 0.82, fbm(u, v, 53, base=9))
    c = mix(c, (74, 60, 54), 0.4 * rust)
    return weathered(c, u, v, 54, scratch=0.7)


def leg(u, v):
    base = (116, 120, 127)
    brushed = value_noise(u * 240, v * 4, 61, period_x=240)
    c = scale(base, 0.82 + 0.16 * brushed + 0.14 * fbm(u, v, 62, base=5))
    oil = smooth(0.66, 0.85, fbm(u, v * 3, 63, base=6))
    c = mix(c, (36, 36, 38), 0.6 * oil)
    return weathered(c, u, v, 64, scratch=0.45)


def tentacle(u, v):
    base = (84, 87, 92)
    rings = 0.5 + 0.5 * math.sin(v * 2 * math.pi * 14)
    plates = value_noise(u * 24, v * 40, 71, period_x=24)
    c = scale(base, 0.68 + 0.3 * rings + 0.14 * plates)
    sheen = smooth(0.6, 0.9, fbm(u, v, 72, base=4))
    c = mix(c, (150, 154, 160), 0.2 * sheen)
    return weathered(c, u, v, 73, scratch=0.4)


def eye(u, v):
    """Тёмное стекло иллюминатора: градиент к ободу, холодный блик."""
    r = math.hypot(u - 0.5, v - 0.5) * 2
    c = mix((10, 12, 14), (44, 50, 54), smooth(0.25, 1.0, r))
    hx, hy = u - 0.36, v - 0.34
    if abs(hx) < 0.08 and abs(hy) < 0.11 and abs(hx + hy * 0.3) < 0.07:
        c = mix(c, (170, 185, 190), 0.55)
    glint = math.exp(-(((u - 0.62) / 0.05) ** 2 + ((v - 0.66) / 0.05) ** 2))
    return mix(c, (150, 165, 170), 0.35 * glint)


def lens(u, v):
    r = math.hypot(u - 0.5, v - 0.5) * 2
    rings = 0.5 + 0.5 * math.cos(r * 2 * math.pi * 4)
    c = mix((30, 90, 50), (150, 255, 170), max(0.0, 1 - r) ** 1.5)
    return scale(c, 0.85 + 0.2 * rings)


def lamp(u, v):
    """Горящий фонарь: белая середина, бледно-зелёный отражатель, тёмный край."""
    r = math.hypot(u - 0.5, v - 0.5) * 2
    rings = 0.5 + 0.5 * math.cos(r * 2 * math.pi * 5)
    c = mix((255, 255, 245), (170, 235, 190), smooth(0.15, 0.7, r))
    c = mix(c, (60, 110, 80), smooth(0.8, 1.0, r))
    return scale(c, 0.92 + 0.08 * rings)


def cage(u, v):
    return scale(iron(u, v), 0.85)


def wire(u, v):
    base = (40, 40, 42)
    return scale(base, 0.8 + 0.4 * fbm(u, v, 91, base=10))


PAINTERS = {"hull": hull, "bell": bell, "roof": roof, "iron": iron, "leg": leg, "tentacle": tentacle,
            "eye": eye, "lens": lens, "cage": cage, "band": band, "lamp": lamp, "wire": wire}


def paint(pixels, tiles=None, painters=None, tile=None):
    """Рисует тайлы в атлас pixels[y][x] = (r, g, b, a); по умолчанию — тайлы триножника."""
    tiles = tiles or tm.TILES
    painters = painters or PAINTERS
    size = tile or T
    for name, (col, row) in tiles.items():
        fn = painters[name]
        x0, y0 = col * size, row * size
        for py in range(size):
            v = min(1.0, max(0.0, (py - tm.INSET) / (size - 2 * tm.INSET)))
            line = pixels[y0 + py]
            for px in range(size):
                u = min(1.0, max(0.0, (px - tm.INSET) / (size - 2 * tm.INSET)))
                c = fn(u, v)
                line[x0 + px] = (max(0, min(255, int(c[0]))), max(0, min(255, int(c[1]))),
                                 max(0, min(255, int(c[2]))), 255)
