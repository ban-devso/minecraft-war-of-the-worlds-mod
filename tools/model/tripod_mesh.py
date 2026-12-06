"""Гладкие сетки триножника поверх костей GeckoLib.

Каждой кости контракта соответствует набор квадов в тех же координатах,
что и её кубы в geo.json (пиксели Blockbench, поза покоя). Рендерер рисует
сетку вместо кубов кости. Вершины пишутся сразу в пространство GeckoLib:
x инвертирован, единица — блок модели (px / 16), UV — доли атласа.
"""
import math
import random

import gen_tripod as g

ATLAS = g.ATLAS
TILE = 256
# Тайлы материалов в атласе (столбец, строка); (0, 0) занят образцами кубов
TILES = {
    "hull": (1, 0), "bell": (2, 0), "roof": (3, 0),
    "iron": (0, 1), "leg": (1, 1), "tentacle": (2, 1), "eye": (3, 1),
    "lens": (0, 2), "cage": (1, 2), "band": (2, 2), "wire": (3, 2), "lamp": (0, 3),
}
INSET = 1.5


class Mesh:
    """Набор квадов по частям (костям) и атлас, в тайлы которого смотрят UV."""

    def __init__(self, atlas=None, tiles=None, tile=None):
        self.parts = {}
        self.atlas = atlas or ATLAS
        self.tiles = tiles or TILES
        self.tile = tile or TILE

    def uv(self, tile, u, v):
        """u, v в [0, 1] внутри тайла → доли атласа (с отступом от краёв)."""
        col, row = self.tiles[tile]
        span = self.tile - 2 * INSET
        return ((col * self.tile + INSET + u * span) / self.atlas,
                (row * self.tile + INSET + v * span) / self.atlas)

    def quads(self, bone):
        return self.parts.setdefault(bone, [])

    def to_json(self):
        out = {}
        for bone, quads in self.parts.items():
            v, n, uv, sh, attrs = [], [], [], [], []
            shaded = False
            for quad in quads:
                for vertex in quad:
                    p, nrm, (tu, tv) = vertex[0], vertex[1], vertex[2]
                    v += [round(-p[0] / 16, 5), round(p[1] / 16, 5), round(p[2] / 16, 5)]
                    n += [round(-nrm[0], 4), round(nrm[1], 4), round(nrm[2], 4)]
                    uv += [round(tu, 6), round(tv, 6)]
                    # Четвёртый элемент вершины — запечённое затенение (впадины, низ у земли)
                    shade = vertex[3] if len(vertex) > 3 else 1.0
                    shaded = shaded or shade < 0.999
                    sh.append(round(shade, 3))
                    # Пятый элемент — свои атрибуты вершины для анимации в рендерере
                    if len(vertex) > 4:
                        attrs += [round(a, 4) for a in vertex[4]]
            part = {"v": v, "n": n, "uv": uv}
            if shaded:
                part["s"] = sh
            if attrs:
                part["a"] = attrs
            out[bone] = part
        return {"atlas": self.atlas, "parts": out}

    def count(self):
        return sum(len(q) for q in self.parts.values())


# ---------- векторная мелочь ----------

def add(a, b):
    return (a[0] + b[0], a[1] + b[1], a[2] + b[2])


def sub(a, b):
    return (a[0] - b[0], a[1] - b[1], a[2] - b[2])


def mul(a, k):
    return (a[0] * k, a[1] * k, a[2] * k)


def dot(a, b):
    return a[0] * b[0] + a[1] * b[1] + a[2] * b[2]


def cross(a, b):
    return (a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0])


def norm(a):
    length = math.sqrt(dot(a, a)) or 1.0
    return mul(a, 1.0 / length)


def basis(axis):
    """Два единичных вектора, перпендикулярных оси."""
    axis = norm(axis)
    helper = (0.0, 1.0, 0.0) if abs(axis[1]) < 0.9 else (1.0, 0.0, 0.0)
    e1 = norm(cross(axis, helper))
    e2 = cross(axis, e1)
    return e1, e2


# ---------- примитивы ----------

def lathe(mesh, bone, tile, profile, center=(0.0, 0.0, 0.0), axis=(0.0, 1.0, 0.0), sides=32,
          u_repeat=1.0, v_range=(0.0, 1.0), phase=0.0):
    """Тело вращения: profile — точки (радиус, смещение вдоль оси).

    Нормали гладкие: считаются по касательной к профилю. v идёт по длине дуги.
    """
    axis = norm(axis)
    e1, e2 = basis(axis)
    lengths = [0.0]
    for (r0, h0), (r1, h1) in zip(profile, profile[1:]):
        lengths.append(lengths[-1] + math.hypot(r1 - r0, h1 - h0))
    total = lengths[-1] or 1.0
    count = len(profile)
    tangents = []
    for i in range(count):
        a = profile[max(0, i - 1)]
        b = profile[min(count - 1, i + 1)]
        tangents.append((b[0] - a[0], b[1] - a[1]))
    quads = mesh.quads(bone)
    for s in range(sides):
        a0 = 2 * math.pi * s / sides + phase
        a1 = 2 * math.pi * (s + 1) / sides + phase
        for i in range(count - 1):
            ring = []
            for (k, ang) in ((i, a0), (i, a1), (i + 1, a1), (i + 1, a0)):
                r, h = profile[k]
                radial = add(mul(e1, math.cos(ang)), mul(e2, math.sin(ang)))
                pos = add(add(center, mul(axis, h)), mul(radial, r))
                dr, dh = tangents[k]
                nrm = norm(add(mul(radial, dh), mul(axis, -dr)))
                u = (ang - phase) / (2 * math.pi) * u_repeat
                u = u - math.floor(u) if u_repeat > 1 else u
                if u_repeat > 1 and ang == a1 and u == 0.0:
                    u = 1.0
                v = v_range[0] + (v_range[1] - v_range[0]) * lengths[k] / total
                ring.append((pos, nrm, mesh.uv(tile, min(u, 1.0), v)))
            quads.append(ring)


def tube(mesh, bone, tile, start, end, r0, r1=None, sides=16, caps=True, bulge=0.0):
    """Труба от start до end, радиус от r0 до r1, по желанию чуть бочкой."""
    r1 = r0 if r1 is None else r1
    axis = sub(end, start)
    length = math.sqrt(dot(axis, axis))
    steps = 6 if bulge else 1
    profile = []
    if caps:
        profile.append((0.0, 0.0))
    for i in range(steps + 1):
        t = i / steps
        profile.append((r0 + (r1 - r0) * t + bulge * math.sin(math.pi * t), length * t))
    if caps:
        profile.append((0.0, length))
    lathe(mesh, bone, tile, profile, center=start, axis=axis, sides=sides)


def sphere(mesh, bone, tile, center, radius, sides=16, rings=8):
    profile = [(radius * math.sin(math.pi * i / rings), -radius * math.cos(math.pi * i / rings))
               for i in range(rings + 1)]
    lathe(mesh, bone, tile, profile, center=center, sides=sides)


def collar(mesh, bone, tile, center, axis, radius, width, sides=16):
    """Муфта со скруглёнными краями."""
    w = width / 2
    profile = [(radius - 0.4, -w), (radius - 0.05, -w + 0.1), (radius, -w + 0.4),
               (radius, w - 0.4), (radius - 0.05, w - 0.1), (radius - 0.4, w)]
    lathe(mesh, bone, tile, profile, center=center, axis=axis, sides=sides)


def torus(mesh, bone, tile, center, axis, major, minor, sides=24, ring_sides=8):
    """Тор вокруг оси axis через центр."""
    axis = norm(axis)
    e1, e2 = basis(axis)
    quads = mesh.quads(bone)

    def point(a, b):
        radial = add(mul(e1, math.cos(a)), mul(e2, math.sin(a)))
        nrm = add(mul(radial, math.cos(b)), mul(axis, math.sin(b)))
        pos = add(add(center, mul(radial, major)), mul(nrm, minor))
        return pos, nrm, mesh.uv(tile, a / (2 * math.pi), b / (2 * math.pi))

    for i in range(sides):
        a0, a1 = 2 * math.pi * i / sides, 2 * math.pi * (i + 1) / sides
        for j in range(ring_sides):
            b0, b1 = 2 * math.pi * j / ring_sides, 2 * math.pi * (j + 1) / ring_sides
            quads.append([point(a0, b0), point(a1, b0), point(a1, b1), point(a0, b1)])


def disc(mesh, bone, tile, center, axis, radius, dome=0.0, sides=24, rings=4):
    """Круглая пластина (слегка выпуклая) с планарной UV по всему тайлу."""
    axis = norm(axis)
    e1, e2 = basis(axis)
    quads = mesh.quads(bone)

    def point(a, t):
        r = radius * t
        h = dome * (1 - t * t)
        pos = add(add(center, mul(axis, h)), add(mul(e1, r * math.cos(a)), mul(e2, r * math.sin(a))))
        slope = 2 * dome * t / radius if radius else 0.0
        radial = add(mul(e1, math.cos(a)), mul(e2, math.sin(a)))
        nrm = norm(add(axis, mul(radial, slope)))
        return pos, nrm, mesh.uv(tile, 0.5 + 0.5 * t * math.cos(a), 0.5 + 0.5 * t * math.sin(a))

    for i in range(sides):
        a0, a1 = 2 * math.pi * i / sides, 2 * math.pi * (i + 1) / sides
        for k in range(rings):
            t0, t1 = k / rings, (k + 1) / rings
            quads.append([point(a0, t0), point(a1, t0), point(a1, t1), point(a0, t1)])


def box(mesh, bone, tile, center, size):
    cx, cy, cz = center
    hx, hy, hz = size[0] / 2, size[1] / 2, size[2] / 2
    quads = mesh.quads(bone)
    faces = (((1, 0, 0), (0, 1, 0), (0, 0, 1)), ((-1, 0, 0), (0, 1, 0), (0, 0, -1)),
             ((0, 1, 0), (1, 0, 0), (0, 0, -1)), ((0, -1, 0), (1, 0, 0), (0, 0, 1)),
             ((0, 0, 1), (1, 0, 0), (0, 1, 0)), ((0, 0, -1), (-1, 0, 0), (0, 1, 0)))
    half = (hx, hy, hz)
    for nrm, a, b in faces:
        c = (cx + nrm[0] * hx, cy + nrm[1] * hy, cz + nrm[2] * hz)
        ea = mul(a, abs(dot(a, half)))
        eb = mul(b, abs(dot(b, half)))
        corners = [sub(sub(c, ea), eb), sub(add(c, ea), eb), add(add(c, ea), eb), add(sub(c, ea), eb)]
        uvs = ((0, 1), (1, 1), (1, 0), (0, 0))
        quads.append([(p, nrm, mesh.uv(tile, u, v)) for p, (u, v) in zip(corners, uvs)])


# ---------- детали триножника ----------

DRUM_R = 14.4
EYE_ANGLE = 45.0
EYE_Y = 131.0


def hood(mesh):
    b = "hood"
    drum = [(15.2, 124.0), (15.4, 124.6), (15.4, 125.4), (14.6, 125.8)]
    for i in range(9):
        t = i / 8
        drum.append((DRUM_R + 0.35 * math.sin(math.pi * t), 126.0 + 10.5 * t))
    drum += [(15.0, 136.7), (15.3, 137.0), (15.3, 137.8)]
    lathe(mesh, b, "hull", drum, sides=48, v_range=(0.0, 1.0))
    # Поля шляпы: снизу почти плоские, край отогнут вверх
    brim = [(15.3, 137.8), (20.0, 138.0), (24.5, 138.3), (27.2, 138.7), (27.9, 139.4),
            (28.1, 140.3), (27.6, 140.6), (26.2, 140.2)]
    lathe(mesh, b, "band", brim, sides=64)
    roof = []
    steps = 16
    for i in range(steps + 1):
        t = i / steps
        roof.append((1.6 + 24.6 * (1 - t) ** 2.4, 140.2 + 21.0 * t))
    lathe(mesh, b, "roof", roof, sides=64)
    finial = [(0.0, 160.8), (2.2, 161.2), (2.6, 162.4), (2.0, 163.6), (0.9, 164.0), (0.55, 164.4),
              (0.4, 169.6), (1.1, 169.9), (1.3, 170.6), (1.0, 171.3), (0.0, 171.6)]
    lathe(mesh, b, "iron", finial, sides=16)
    for side in (1, -1):
        rad = math.radians(EYE_ANGLE * side)
        out = (math.sin(rad), 0.0, -math.cos(rad))
        centre = (out[0] * (DRUM_R + 0.3), EYE_Y, out[2] * (DRUM_R + 0.3))
        torus(mesh, b, "iron", centre, out, 5.2, 0.75, sides=32)
        # Стекло глаза — отдельные части: днём тёмное, ночью горящий фонарь
        disc(mesh, b + "#eye", "eye", add(centre, mul(out, 0.1)), out, 4.7, dome=0.9)
        disc(mesh, b + "#lamp", "lamp", add(centre, mul(out, 0.1)), out, 4.7, dome=0.9)
        # Заклёпки по ободу
        e1, e2 = basis(out)
        for k in range(10):
            a = 2 * math.pi * k / 10
            p = add(add(centre, mul(out, 0.55)), add(mul(e1, 5.2 * math.cos(a)), mul(e2, 5.2 * math.sin(a))))
            sphere(mesh, b, "iron", p, 0.35, sides=6, rings=3)


# Рея по рисункам Корреа: тонкая труба с колпака вперёд и чуть вверх, трос от шпиля
# держит её конец, как мачта; с реи свисают нити-водоросли.
BOOM_ROOT = (0.0, 150.6, -6.5)
BOOM_TIP = (0.0, 165.0, -57.5)
SPIRE_TOP = (0.0, 170.4, 0.0)
THREADS = 26


def boom(mesh):
    b = "hood"
    tube(mesh, b, "iron", BOOM_ROOT, BOOM_TIP, 0.8, 0.45, sides=10)
    axis = norm(sub(BOOM_TIP, BOOM_ROOT))
    # Хомут у корня, муфты по длине и шарик на конце
    collar(mesh, b, "band", add(BOOM_ROOT, mul(axis, 1.2)), axis, 1.5, 1.6, sides=12)
    tube(mesh, b, "iron", sub(BOOM_ROOT, (0.0, 1.4, -0.6)), add(BOOM_ROOT, mul(axis, 1.2)), 0.9, 0.9, sides=8)
    for t in (0.33, 0.66):
        collar(mesh, b, "band", lerp3(BOOM_ROOT, BOOM_TIP, t), axis, 0.95 - 0.25 * t, 0.7, sides=10)
    sphere(mesh, b, "iron", BOOM_TIP, 0.75, sides=10, rings=5)
    # Тросы от шпиля: к концу реи и к её середине
    tube(mesh, b, "wire", SPIRE_TOP, BOOM_TIP, 0.2, 0.2, sides=5)
    tube(mesh, b, "wire", SPIRE_TOP, lerp3(BOOM_ROOT, BOOM_TIP, 0.55), 0.18, 0.18, sides=5)
    sphere(mesh, b, "iron", SPIRE_TOP, 0.6, sides=8, rings=4)

    rng = random.Random(1898)
    for k in range(THREADS):
        t = 0.22 + 0.78 * (k + rng.uniform(-0.3, 0.3)) / (THREADS - 1)
        t = min(max(t, 0.18), 1.0)
        top = lerp3(BOOM_ROOT, BOOM_TIP, t)
        top = (top[0] + rng.uniform(-0.3, 0.3), top[1] - 0.4, top[2])
        # Ближе к концу нити длиннее: висят до бёдер машины
        length = rng.uniform(10, 26) + 26 * t * rng.uniform(0.4, 1.0)
        phase = rng.uniform(0, 2 * math.pi)
        thread(mesh, top, length, phase, rng)
        if rng.random() < 0.4:
            fork = (top[0], top[1] - length * rng.uniform(0.25, 0.5), top[2])
            thread(mesh, fork, length * rng.uniform(0.3, 0.6), phase + 0.7, rng, start_hang=top[1] - fork[1])


def thread(mesh, top, length, phase, rng, start_hang=0.0):
    """Нить: ломаная вниз с лёгким завитком; у вершин атрибуты (висит ниже реи на, фаза)."""
    segs = 6
    curl = (rng.uniform(-2.5, 2.5), rng.uniform(-2.5, 2.5))
    points = []
    for i in range(segs + 1):
        f = i / segs
        wave = math.sin(f * math.pi * 1.5 + phase)
        points.append((top[0] + curl[0] * f * f + 0.6 * wave * f, top[1] - length * f,
                       top[2] + curl[1] * f * f + 0.6 * math.cos(f * 2.0 + phase) * f))
    quads = mesh.quads("hood#threads")
    for i in range(segs):
        f = i / segs
        r0 = 0.32 - 0.18 * f
        r1 = 0.32 - 0.18 * (i + 1) / segs
        start = len(quads)
        tube(mesh, "hood#threads", "wire", points[i], points[i + 1], r0, r1, sides=4, caps=False)
        for q in range(start, len(quads)):
            quads[q] = [(p, n_, uv, 1.0, ((start_hang + top[1] - p[1]) / 16.0, phase)) for p, n_, uv, *_ in quads[q]]


def lerp3(a, b, t):
    return (a[0] + (b[0] - a[0]) * t, a[1] + (b[1] - a[1]) * t, a[2] + (b[2] - a[2]) * t)


def body(mesh):
    b = "body"
    collar_profile = [(13.0, 117.4), (15.8, 117.6), (16.3, 118.2), (16.3, 121.6), (15.8, 122.0),
                      (15.2, 122.2), (15.2, 123.8), (14.6, 124.0)]
    lathe(mesh, b, "iron", collar_profile, sides=48)
    bell = []
    top, bottom = 117.6, 93.0
    steps = 50
    for i in range(steps + 1):
        y = top - (top - bottom) * i / steps
        t = (y - bottom) / (top - bottom)
        r = 2.0 + 11.4 * t ** 0.75
        rib = 0.6 * max(0.0, math.cos((y - bottom) / 4.0 * 2 * math.pi)) ** 8
        bell.append((r + rib, y))
    bell.append((0.0, bottom - 0.6))
    lathe(mesh, b, "bell", bell, sides=40)
    rng = random.Random(1906)
    for _ in range(g.WIRES):
        angle = rng.uniform(0, 2 * math.pi)
        radius = rng.uniform(4, 11)
        x, z = radius * math.sin(angle), -radius * math.cos(angle)
        top_y = rng.uniform(100, 110)
        length = rng.uniform(26, 60)
        sway = (rng.uniform(-8, 8), rng.uniform(-8, 8))
        prev = (x, top_y, z)
        segs = 4
        for s in range(1, segs + 1):
            t = s / segs
            p = (x + sway[0] * t * t, top_y - length * t, z + sway[1] * t * t)
            # Провода — отдельная часть: у сбитой машины рендерер свешивает их по гравитации
            tube(mesh, b + "#wires", "wire", prev, p, 0.35 - 0.06 * t, 0.35 - 0.06 * t, sides=5, caps=s == segs)
            prev = p
    for side in (1, -1):
        name = "smoke_tube_l" if side > 0 else "smoke_tube_r"
        x = 15.0 * side
        tube(mesh, name, "leg", (x, 119, -6), (x, 119, -15), 1.5, 1.4, sides=12)
        collar(mesh, name, "iron", (x, 119, -15.4), (0, 0, -1), 2.0, 1.4, sides=12)
        collar(mesh, name, "iron", (x, 119, -7), (0, 0, -1), 1.9, 1.0, sides=12)


def legs(mesh):
    kr, ky = g.solve_knee()
    for i in range(len(g.LEG_YAWS)):
        p = f"leg_{i}"
        hip = (0.0, g.HIP_HEIGHT, -g.HIP_RADIUS)
        knee = (0.0, ky, -kr)
        ankle = (0.0, g.ANKLE, -g.REST_FOOT_RADIUS)
        thigh = sub(knee, hip)
        shin = sub(ankle, knee)

        sphere(mesh, f"{p}_hip", "iron", hip, 3.4, sides=20, rings=10)
        collar(mesh, f"{p}_hip", "band", hip, (1, 0, 0), 3.6, 1.2, sides=20)
        tube(mesh, f"{p}_hip", "leg", add(hip, mul(norm(thigh), 2.5)), knee, 1.7, 1.35, sides=16)
        # Гидравлический шток вдоль бедра
        off = mul(norm(cross(thigh, (1, 0, 0))), 2.3)
        tube(mesh, f"{p}_hip", "iron", add(add(hip, mul(thigh, 0.12)), off),
             add(add(hip, mul(thigh, 0.8)), off), 0.55, 0.45, sides=8)
        for t in (0.12, 0.8):
            tube(mesh, f"{p}_hip", "iron", add(hip, mul(thigh, t)), add(add(hip, mul(thigh, t)), off),
                 0.35, sides=6)
        for t in (0.33, 0.66):
            collar(mesh, f"{p}_hip", "iron", add(hip, mul(thigh, t)), thigh, 1.95, 1.1)

        sphere(mesh, f"{p}_knee", "iron", knee, 2.9, sides=20, rings=10)
        torus(mesh, f"{p}_knee", "band", knee, (1, 0, 0), 2.9, 0.55, sides=24)
        collar(mesh, f"{p}_knee", "iron", add(knee, (0, -3.2, 0)), (0, 1, 0), 2.2, 1.4)

        tube(mesh, f"{p}_shin", "leg", add(knee, mul(norm(shin), 2.4)), add(ankle, (0, 2.5, 0)),
             1.45, 1.05, sides=16)
        off = mul(norm(cross(shin, (1, 0, 0))), -1.9)
        tube(mesh, f"{p}_shin", "iron", add(add(knee, mul(shin, 0.1)), off),
             add(add(knee, mul(shin, 0.55)), off), 0.45, 0.4, sides=8)
        for t in (0.1, 0.55):
            tube(mesh, f"{p}_shin", "iron", add(knee, mul(shin, t)), add(add(knee, mul(shin, t)), off),
                 0.3, sides=6)
        for t in (0.3, 0.55, 0.8):
            collar(mesh, f"{p}_shin", "iron", add(knee, mul(shin, t)), shin, 1.6 - 0.25 * t, 1.0)

        foot = (0.0, 0.0, ankle[2])
        sphere(mesh, f"{p}_foot", "iron", add(ankle, (0, 2.2, 0)), 2.1, sides=16, rings=8)
        pad = [(0.0, 0.2), (3.9, 0.2), (4.2, 0.6), (4.2, 1.3), (3.5, 2.2), (2.4, 3.3), (2.0, 4.4), (0.0, 4.6)]
        lathe(mesh, f"{p}_foot", "iron", pad, center=foot, sides=24)
        for k in range(3):
            a = math.radians(120 * k + 60)
            claw = add(foot, (4.6 * math.sin(a), 0.4, 4.6 * math.cos(a)))
            tube(mesh, f"{p}_foot", "iron", add(foot, (2.6 * math.sin(a), 1.4, 2.6 * math.cos(a))), claw,
                 0.7, 0.35, sides=8)


def tentacles(mesh):
    for i in range(g.TENTACLES):
        angle = math.radians(60 * i + 30)
        x, z = 13 * math.sin(angle), -13 * math.cos(angle)
        top = 116.0
        for s in range(g.TENTACLE_SEGMENTS):
            y = top - s * g.TENTACLE_SEG_LEN
            r = (2.8 - s * 0.18) / 2
            name = f"tentacle_{i}_seg_{s}"
            tube(mesh, name, "tentacle", (x, y + 0.2, z), (x, y - g.TENTACLE_SEG_LEN - 0.2, z),
                 r, r * 0.92, sides=12, bulge=0.25)
            collar(mesh, name, "iron", (x, y - 0.4, z), (0, 1, 0), r + 0.3, 0.9, sides=12)
            if s == g.TENTACLE_SEGMENTS - 1:
                tip = (x, y - g.TENTACLE_SEG_LEN - 0.2, z)
                tube(mesh, name, "iron", tip, add(tip, (0, -2.2, 0)), r * 0.9, 0.15, sides=10)


def chain(mesh, root, prefix, side, count, length):
    x0, y, z = g.SHOULDER[0] * side, g.SHOULDER[1], g.SHOULDER[2]
    sphere(mesh, root, "iron", (x0, y, z), 2.7, sides=16, rings=8)
    collar(mesh, root, "band", (x0, y, z), (1, 0, 0), 2.9, 1.0)
    x = x0 + 2.0 * side
    for s in range(count):
        r = (3.2 - s * (1.4 / count)) / 2
        name = f"{prefix}{s}"
        start, end = (x, y, z), (x + length * side, y, z)
        tube(mesh, name, "tentacle", start, end, r, r * 0.94, sides=12, bulge=0.2)
        collar(mesh, name, "iron", add(start, (0.5 * side, 0, 0)), (1, 0, 0), r + 0.32, 0.9, sides=12)
        x += length * side
    return (x, y, z)


def arms(mesh):
    chain(mesh, "arm_l", "arm_l_seg_", 1, g.ARM_SEGMENTS, g.ARM_SEG_LEN)
    tip = chain(mesh, "heatray_shoulder", "heatray_seg_", -1, g.HEATRAY_SEGMENTS, g.HEATRAY_SEG_LEN)
    sphere(mesh, "heatray_elbow", "iron", tip, 2.0, sides=14, rings=7)
    tx, ty, tz = tip
    cam = (tx - 3, ty + 1, tz)
    b = "heatray_camera"
    # Генератор: цилиндрический «фотоаппарат» дулом вперёд (-Z)
    body_profile = [(0.0, -4.2), (3.0, -4.2), (3.6, -3.6), (3.8, -2.0), (3.8, 2.6), (3.5, 3.2), (2.8, 3.6)]
    lathe(mesh, b, "hull", body_profile, center=cam, axis=(0, 0, -1), sides=24)
    hood_profile = [(2.8, 3.6), (2.9, 5.6), (3.3, 6.4), (3.3, 7.0), (2.6, 7.1)]
    lathe(mesh, b, "iron", hood_profile, center=(cam[0], cam[1] - 0.5, cam[2]), axis=(0, 0, -1), sides=24)
    disc(mesh, b, "lens", (cam[0], cam[1] - 0.5, cam[2] - 6.6), (0, 0, -1), 2.6, dome=0.5)
    for k in range(4):
        z = cam[2] + 2.4 - 1.5 * k
        torus(mesh, b, "band", (cam[0], cam[1], z), (0, 0, 1), 3.85, 0.25, sides=24, ring_sides=6)
    tube(mesh, b, "iron", (cam[0], cam[1] + 3.6, cam[2] + 1), (cam[0], cam[1] + 5.6, cam[2] + 1), 1.0, 0.8,
         sides=10)


def cage(mesh):
    cx, cz, half = 0.0, 24.0, 7.0
    y0, y1 = 112.0, 126.0
    b = "cage"
    box(mesh, b, "cage", (cx, y0 + 0.4, cz), (2 * half + 0.8, 0.8, 2 * half + 0.8))
    box(mesh, b, "cage", (cx, y1 - 0.4, cz), (2 * half + 0.8, 0.8, 2 * half + 0.8))
    tube(mesh, b, "iron", (cx, 128.5, 13), (cx, 128.5, 25), 0.8, sides=10)
    tube(mesh, b, "iron", (cx, 128.5, cz), (cx, y1, cz), 0.7, sides=8)
    steps = 7
    for i in range(steps):
        t = -half + 2 * half * i / (steps - 1)
        for px, pz in ((t, -half), (t, half), (-half, t), (half, t)):
            tube(mesh, b, "cage", (cx + px, y0 + 0.8, cz + pz), (cx + px, y1 - 0.8, cz + pz), 0.32, sides=6,
                 caps=False)
    ry = (y0 + y1) / 2
    for pz in (-half, half):
        tube(mesh, b, "cage", (cx - half, ry, cz + pz), (cx + half, ry, cz + pz), 0.38, sides=6)
    for px in (-half, half):
        tube(mesh, b, "cage", (cx + px, ry, cz - half), (cx + px, ry, cz + half), 0.38, sides=6)


def build():
    mesh = Mesh()
    hood(mesh)
    boom(mesh)
    body(mesh)
    legs(mesh)
    tentacles(mesh)
    arms(mesh)
    cage(mesh)
    return mesh


# ---------- рельефные поверхности ----------

def surface(mesh, bone, tile, rows, cols, position, shade=None, closed_u=True, u_repeat=1.0, v_repeat=1.0):
    """Сетка rows×cols точек position(i, j) (i — вдоль, j — по кругу).

    Нормали считаются по готовой (уже выдавленной) форме центральными
    разностями, поэтому рельеф освещается честно. shade(i, j, p) — запечённое
    затенение вершины 0…1. closed_u — столбцы замкнуты в кольцо.
    """
    grid = [[position(i, j) for j in range(cols)] for i in range(rows)]

    def at(i, j):
        i = max(0, min(rows - 1, i))
        j = j % cols if closed_u else max(0, min(cols - 1, j))
        return grid[i][j]

    normals = [[None] * cols for _ in range(rows)]
    for i in range(rows):
        for j in range(cols):
            du = sub(at(i, j + 1), at(i, j - 1))
            dv = sub(at(i + 1, j), at(i - 1, j))
            nrm = cross(du, dv)
            normals[i][j] = norm(nrm) if dot(nrm, nrm) > 1e-12 else (0.0, 1.0, 0.0)
    quads = mesh.quads(bone)
    jmax = cols if closed_u else cols - 1
    for i in range(rows - 1):
        for j in range(jmax):
            j1 = (j + 1) % cols
            ring = []
            for (a, b, jj) in ((i, j, j), (i, j1, j + 1), (i + 1, j1, j + 1), (i + 1, j, j)):
                u = (jj / (cols if closed_u else cols - 1)) * u_repeat
                v = (a / (rows - 1)) * v_repeat
                u = u - math.floor(u) if u_repeat > 1.0 and u > 1.0 else u
                vtx = (grid[a][b], normals[a][b], mesh.uv(tile, min(u, 1.0), min(v, 1.0)))
                if shade:
                    vtx = vtx + (shade(a, b, grid[a][b]),)
                ring.append(vtx)
            quads.append(ring)
