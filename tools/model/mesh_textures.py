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

def hull(u, v, seed=1, panels=12, base=(205, 207, 212)):
    grime = fbm(u, v, seed, base=5)
    c = scale(base, 0.86 + 0.18 * grime)
    c = scale(c, 1.0 + 0.04 * (value_noise(u * 180, v * 30, seed + 9, period_x=180) - 0.5))
    vseam = seam(u + 0.5 / panels, panels, 0.06)
    hseam = max(smooth(0.012, 0.0, abs(v - 0.18)), smooth(0.012, 0.0, abs(v - 0.82)))
    line = max(vseam, hseam)
    c = scale(c, 1.0 - 0.45 * line)
    r = rivet(u, v, panels * 3, (0.15, 0.21, 0.79, 0.85), 0.011)
    if r:
        c = scale(c, 0.9 * r)
    # Потёки вниз от швов: тёмные полосы, гуще у нижнего края
    drip = value_noise(u * 90, 0.0, seed + 5, period_x=90)
    streak = smooth(0.55, 1.0, drip) * smooth(1.0, 0.1, v) * 0.22
    c = scale(c, 1.0 - streak)
    return c


def bell(u, v):
    c = hull(u, 1.0 - v, seed=3, panels=10, base=(188, 191, 197))
    soot = smooth(0.45, 1.0, v) * (0.5 + 0.5 * fbm(u, v, 11, base=4))
    return mix(c, (52, 50, 48), 0.6 * soot)


def roof(u, v):
    """Латунная пагода: 16 фальцев, чеканка, зелёная патина в потёках."""
    base = (196, 146, 64)
    ham = value_noise(u * 64, v * 40, 21, period_x=64)
    ham2 = value_noise(u * 128, v * 80, 22, period_x=128)
    c = scale(base, 0.82 + 0.22 * ham + 0.08 * ham2)
    c = scale(c, 0.9 + 0.2 * (1 - v))
    d = abs((u * 16) % 1.0 - 0.5) * 2
    ridge = smooth(0.9, 0.97, d) - 0.6 * smooth(0.97, 1.0, d)
    c = scale(c, 1.0 + 0.35 * ridge)
    patina = fbm(u, v, 31, base=6)
    drip = smooth(0.6, 1.0, value_noise(u * 70, v * 3, 33, period_x=70))
    p = smooth(0.55, 0.8, patina) * 0.7 + drip * 0.35 * smooth(0.0, 0.5, 1 - v)
    c = mix(c, (88, 140, 112), min(0.75, p * smooth(0.9, 0.0, d)))
    r = rivet(u, v, 32, (0.06,), 0.012)
    if r:
        c = scale(c, r)
    return c


def brass(u, v):
    base = (190, 140, 60)
    c = scale(base, 0.85 + 0.2 * fbm(u, v, 41, base=8))
    c = scale(c, 1.0 + 0.06 * (value_noise(u * 200, v * 8, 42, period_x=200) - 0.5))
    p = smooth(0.62, 0.85, fbm(u, v, 43, base=5))
    return mix(c, (90, 136, 108), 0.5 * p)


def iron(u, v):
    base = (74, 77, 85)
    c = scale(base, 0.8 + 0.35 * fbm(u, v, 51, base=7))
    scratch = smooth(0.985, 1.0, value_noise(u * 300, v * 6, 52, period_x=300))
    c = scale(c, 1.0 + 0.6 * scratch)
    rust = smooth(0.66, 0.8, fbm(u, v, 53, base=9))
    return mix(c, (110, 62, 36), 0.55 * rust)


def leg(u, v):
    base = (112, 116, 124)
    brushed = value_noise(u * 240, v * 4, 61, period_x=240)
    c = scale(base, 0.82 + 0.16 * brushed + 0.14 * fbm(u, v, 62, base=5))
    oil = smooth(0.7, 0.85, fbm(u, v * 3, 63, base=6))
    c = mix(c, (46, 44, 42), 0.5 * oil)
    rust = smooth(0.72, 0.82, fbm(u, v, 64, base=12))
    return mix(c, (122, 70, 40), 0.5 * rust)


def tentacle(u, v):
    base = (104, 94, 82)
    rings = 0.5 + 0.5 * math.sin(v * 2 * math.pi * 14)
    scales = value_noise(u * 24, v * 40, 71, period_x=24)
    c = scale(base, 0.7 + 0.25 * rings + 0.15 * scales)
    sheen = smooth(0.6, 0.9, fbm(u, v, 72, base=4))
    return mix(c, (150, 140, 128), 0.25 * sheen)


def eye(u, v):
    """Тёмное стекло иллюминатора: градиент к ободу, блик окна."""
    r = math.hypot(u - 0.5, v - 0.5) * 2
    c = mix((22, 28, 30), (60, 70, 72), smooth(0.2, 1.0, r))
    hx, hy = u - 0.36, v - 0.34
    if abs(hx) < 0.08 and abs(hy) < 0.11 and abs(hx + hy * 0.3) < 0.07:
        c = mix(c, (200, 215, 215), 0.7)
    glint = math.exp(-(((u - 0.62) / 0.05) ** 2 + ((v - 0.66) / 0.05) ** 2))
    return mix(c, (170, 190, 190), 0.4 * glint)


def lens(u, v):
    r = math.hypot(u - 0.5, v - 0.5) * 2
    rings = 0.5 + 0.5 * math.cos(r * 2 * math.pi * 4)
    c = mix((30, 90, 50), (150, 255, 170), max(0.0, 1 - r) ** 1.5)
    return scale(c, 0.85 + 0.2 * rings)


def cage(u, v):
    c = iron(u, v)
    return scale(c, 0.85)


def wire(u, v):
    base = (46, 44, 42)
    return scale(base, 0.8 + 0.4 * fbm(u, v, 91, base=10))


PAINTERS = {"hull": hull, "bell": bell, "roof": roof, "iron": iron, "leg": leg, "tentacle": tentacle,
            "eye": eye, "lens": lens, "cage": cage, "brass": brass, "wire": wire}


def paint(pixels):
    """Рисует все тайлы в атлас pixels[y][x] = (r, g, b, a)."""
    for name, (col, row) in tm.TILES.items():
        fn = PAINTERS[name]
        x0, y0 = col * T, row * T
        for py in range(T):
            v = min(1.0, max(0.0, (py - tm.INSET) / (T - 2 * tm.INSET)))
            line = pixels[y0 + py]
            for px in range(T):
                u = min(1.0, max(0.0, (px - tm.INSET) / (T - 2 * tm.INSET)))
                c = fn(u, v)
                line[x0 + px] = (max(0, min(255, int(c[0]))), max(0, min(255, int(c[1]))),
                                 max(0, min(255, int(c[2]))), 255)
