#!/usr/bin/env python3
"""Марсианин по роману: огромная голова-туша «величиной с медведя», тяжёлые
надбровные складки углом, глубоко посаженные тёмные влажные глаза, клювовидная
верхняя губа клином, веер морщин у рта, бугры и бородавки, шестнадцать узловатых
щупалец двумя пучками по восемь под ртом.

Пиксели Blockbench (16 px = 1 блок), морда на север (-Z), низ туши на y = 0.
Части: body (туша, глаза, клюв, губы, бородавки), lid_l / lid_r (верхние веки,
моргают), tentacles_l / tentacles_r (щупальца, гнутся волной в рендерере).
У вершин щупалец есть атрибут «a»: номер щупальца, доля длины, расстояние от корня
(блоки). В «extras»: веко — центр глаза и ось, вокруг которой оно опускается;
щупальце — корень и горизонтальное направление выноса. Всё в пространстве сетки
мода (x отражён, блоки); поворот вокруг отражённой оси — с обратным знаком.
Рельеф лица задан полями в «лицевых» координатах X, Y (px по поверхности,
X — вбок от середины морды, Y — вверх от экватора); те же поля рисуют текстуру,
поэтому складки сетки и тени текстуры совпадают.
Запуск: python3 tools/model/gen_martian.py src/main/resources/assets/wotw
"""
import json
import math
import os
import random
import sys

import gen_field_gun as gun
import mesh_textures as mt
import tripod_mesh as tm

ATLAS = 1024
# Тайлы: (x0, y0, размер) в пикселях атласа
TILES = {
    "skin": (0, 0, 512),
    "whip": (512, 0, 512),
    "eye": (0, 512, 256),
    "beak": (256, 512, 256),
    "flesh": (0, 768, 256),
}
INSET = 1.5

R0 = 19.0
RY = 19.5
YC = 19.8
ROWS = 112
COLS = 176
# Доля плотности сетки: 1 — полная модель, меньше — облегчённая для дальних марсиан
LOD = 1.0
WARP = 0.55
MERIDIAN = math.pi * 19.2
# Морда ниже экватора: над ней высокий купол черепа
FACE_DROP = 4.5

EYE_X, EYE_Y = 8.4, 0.8
EYE_R = 4.0


def dense(count, least=3):
    """Число делений с учётом уровня детализации."""
    return max(least, round(count * LOD))


class AtlasMesh(tm.Mesh):
    """Сетка с тайлами разного размера, атрибутами вершин и именованными точками."""

    def __init__(self, **kwargs):
        super().__init__(**kwargs)
        self.extras = {}

    def uv(self, tile, u, v):
        x0, y0, size = self.tiles[tile]
        span = size - 2 * INSET
        return (x0 + INSET + u * span) / self.atlas, (y0 + INSET + v * span) / self.atlas

    def to_json(self):
        out = {}
        for bone, quads in self.parts.items():
            v, n, uv, sh, attrs = [], [], [], [], []
            for quad in quads:
                for vertex in quad:
                    p, nrm, (tu, tv) = vertex[0], vertex[1], vertex[2]
                    v += [round(-p[0] / 16, 4), round(p[1] / 16, 4), round(p[2] / 16, 4)]
                    n += [round(-nrm[0], 3), round(nrm[1], 3), round(nrm[2], 3)]
                    uv += [round(tu, 5), round(tv, 5)]
                    sh.append(round(vertex[3] if len(vertex) > 3 else 1.0, 2))
                    if len(vertex) > 4 and vertex[4] is not None:
                        attrs += [round(a, 3) for a in vertex[4]]
            part = {"v": v, "n": n, "uv": uv, "s": sh}
            if attrs:
                part["a"] = attrs
            out[bone] = part
        return {"atlas": self.atlas, "parts": out, "extras": self.extras}


def mirrored(p):
    """Точка генератора → пространство сетки мода (x отражён, блоки)."""
    return [round(-p[0] / 16, 4), round(p[1] / 16, 4), round(p[2] / 16, 4)]


# ---------- форма и поля рельефа ----------

def theta_of(s):
    """Угол вокруг вертикали по доле окружности: столбцы гуще спереди."""
    return 2 * math.pi * s - WARP * math.sin(2 * math.pi * s)


def wrap(a):
    return (a + math.pi) % (2 * math.pi) - math.pi


def base_radius(theta, t):
    phi = math.pi * t
    r = R0 * math.sin(phi) ** 0.9
    r *= 1.0 + 0.07 * mt.smooth(0.55, 0.85, t)
    r *= 1.0 + 0.08 * max(0.0, -math.cos(theta)) * math.sin(phi)
    return r


def face_xy(theta, t):
    rr = max(1.0, R0 * math.sin(math.pi * t))
    return wrap(theta) * rr, (t - 0.5) * MERIDIAN + FACE_DROP


def gauss(dx, dy, sx, sy):
    q = (dx / sx) ** 2 + (dy / sy) ** 2
    return math.exp(-q) if q < 12 else 0.0


def segment(x, y, ax, ay, bx, by):
    """Расстояние до отрезка и положение проекции 0…1."""
    vx, vy = bx - ax, by - ay
    w = max(0.0, min(1.0, ((x - ax) * vx + (y - ay) * vy) / (vx * vx + vy * vy)))
    return math.hypot(x - ax - w * vx, y - ay - w * vy), w


def ridge(x, y, a, b, height, width):
    d, w = segment(x, y, *a, *b)
    return height(w) * math.exp(-(d / width) ** 2) if d < 3 * width else 0.0


CHEEKS = [
    # x, y, sx, sy, высота
    (13.2, -4.5, 4.4, 4.0, 4.4),
    (19.0, 2.5, 3.6, 4.4, 3.2),
    (16.5, -11.5, 4.0, 3.4, 3.0),
    (22.5, -5.5, 3.4, 4.0, 2.8),
    (8.0, -10.0, 3.2, 2.8, 2.2),
    (19.5, 10.5, 3.4, 3.2, 2.0),
    (25.0, 3.0, 2.8, 3.4, 2.0),
    (11.5, -16.0, 3.2, 2.4, 1.7),
]
# Несимметричные наплывы: гроздь бугров на одной щеке, как на рисунке
LUMPS = [
    (17.0, -7.5, 2.4, 2.2, 2.2), (20.5, -1.5, 2.2, 2.4, 2.0), (23.5, -9.0, 2.0, 2.0, 1.6),
    (14.5, -15.0, 2.0, 1.8, 1.5), (-21.0, 7.0, 2.6, 2.6, 1.4), (-24.0, -6.0, 2.4, 2.8, 1.5),
]


def fields(theta, t, s):
    """Выдавливание поверхности (px) и маски для текстуры."""
    x, y = face_xy(theta, t)
    ax = abs(x)
    front = max(0.0, math.cos(theta))
    disp = 1.3 * (mt.fbm(s, t, 601, base=3) - 0.5)
    disp += 0.35 * (mt.fbm(s, t, 602, base=9) - 0.5)
    disp += 2.4 * gauss(x, y + 6.0, 10.0, 9.0)
    socket = gauss(ax - EYE_X, y - EYE_Y, 5.3, 4.6)
    disp -= 5.0 * socket
    brow = ridge(ax, y, (1.8, 3.0), (15.8, 10.2), lambda w: 4.6 * (1.0 - 0.35 * w), 2.4)
    brow += 2.0 * gauss(ax - 2.3, y - 3.0, 2.4, 2.1)
    disp += brow
    groove = ridge(ax, y, (3.2, 6.8), (7.4, 19.5), lambda w: 1.7 * (1.0 - 0.55 * w), 1.0)
    groove += ridge(ax, y, (16.5, 11.0), (21.5, 16.5), lambda w: 0.9, 1.1)
    disp -= groove
    disp += 1.9 * gauss(x, y - 10.0, 1.8, 7.0) + 1.2 * gauss(x, y - 3.6, 2.2, 1.8)
    disp -= 0.9 * gauss(x, y - 0.8, 2.4, 1.4)
    ring = math.hypot(ax - EYE_X, (y - EYE_Y) * 1.1)
    below = mt.smooth(EYE_Y - 0.5, EYE_Y - 3.0, y)
    folds = 0.0
    for k, amp in enumerate((1.3, 1.0, 0.7)):
        folds += amp * math.exp(-((ring - (5.6 + 1.7 * k)) / 0.6) ** 2)
    disp += folds * below
    cheek = 0.0
    for cx, cy, sx, sy, h in CHEEKS:
        cheek += h * gauss(ax - cx, y - cy, sx, sy)
    for cx, cy, sx, sy, h in LUMPS:
        cheek += h * gauss(x - cx, y - cy, sx, sy)
    disp += cheek
    fold = ridge(ax, y, (3.4, -1.0), (9.6, -14.0), lambda w: 1.8, 1.3)
    fold -= ridge(ax, y, (5.8, -1.0), (12.2, -13.0), lambda w: 1.1, 0.9)
    disp += fold
    rho = math.hypot(x, y + 6.0)
    alpha = math.atan2(y + 6.0, x)
    fan = mt.smooth(3.0, 6.0, rho) * mt.smooth(17.0, 10.0, rho) * mt.smooth(3.0, -2.0, y)
    wrinkle = fan * math.sin(alpha * 13.0 + 2.5 * mt.fbm(s, t, 603, base=7))
    disp += 0.75 * wrinkle
    slit_y = -15.0 + 0.07 * x * x
    slit = math.exp(-((y - slit_y) / 0.9) ** 2) * mt.smooth(8.5, 5.0, ax)
    disp -= 1.9 * slit
    disp += 1.8 * gauss(x, y + 17.4, 6.0, 2.0)
    under = mt.smooth(-15.0, -20.0, y) * front
    disp += under * 1.2 * (mt.fbm(s * 3, t * 3, 604, base=8) - 0.5)
    back = max(0.0, -math.cos(theta)) * mt.smooth(0.12, 0.2, t) * mt.smooth(0.42, 0.3, t)
    disp += back * 0.6 * math.sin(t * 70.0 + 3.0 * mt.fbm(s, t, 605, base=5))
    mask = {
        "socket": socket, "brow": brow, "groove": groove, "cheek": cheek, "folds": folds * below,
        "fan": fan, "slit": slit, "x": x, "y": y, "ax": ax, "front": front,
    }
    return disp, mask


def direction(theta, t):
    phi = math.pi * t
    return tm.norm((math.sin(theta) * math.sin(phi), -math.cos(phi) * R0 / RY, -math.cos(theta) * math.sin(phi)))


def point(theta, t, s, extra=0.0):
    r = base_radius(theta, t)
    y = YC - RY * math.cos(math.pi * t)
    p = (r * math.sin(theta), y, -r * math.cos(theta))
    d, _ = fields(theta, t, s)
    p = tm.add(p, tm.mul(direction(theta, t), d + extra))
    return (p[0], max(0.2, p[1]), p[2])


def locate(x, y, extra=0.0):
    """Точка поверхности по лицевым координатам и нормаль к ней."""
    t = 0.5 + (y - FACE_DROP) / MERIDIAN
    rr = max(1.0, R0 * math.sin(math.pi * t))
    theta = x / rr
    s = (theta / (2 * math.pi)) % 1.0
    for _ in range(4):
        s -= (theta_of(s) - theta) / (2 * math.pi * (1 - WARP * math.cos(2 * math.pi * s)))
    p = point(theta, t, s % 1.0, extra)
    e = 0.05
    dx = tm.sub(point(theta + e, t, s, extra), point(theta - e, t, s, extra))
    dy = tm.sub(point(theta, t + e / 10, s, extra), point(theta, t - e / 10, s, extra))
    n = tm.norm(tm.cross(dy, dx))
    if tm.dot(n, direction(theta, t)) < 0:
        n = tm.mul(n, -1)
    return p, n


def body(mesh):
    rows, cols = dense(ROWS, 24), dense(COLS, 36)

    def position(i, j):
        s = j / cols
        return point(theta_of(s), i / (rows - 1), s)

    def shade(i, j, p):
        s = j / cols
        t = i / (rows - 1)
        theta = theta_of(s)
        d, m = fields(theta, t, s)
        around = 0.0
        for di, dj in ((-2, 0), (2, 0), (0, -2), (0, 2)):
            ii = max(0, min(rows - 1, i + di))
            ss = ((j + dj) % cols) / cols
            around += fields(theta_of(ss), ii / (rows - 1), ss)[0]
        cavity = around / 4 - d
        ao = 1.0 - 0.16 * max(0.0, cavity) + 0.05 * max(0.0, -cavity)
        ao *= 1.0 - 0.35 * m["socket"] - 0.3 * m["slit"]
        ground = 0.5 + 0.5 * mt.smooth(0.02, 0.3, t)
        return max(0.2, min(1.0, ao * ground))

    tm.surface(mesh, "body", "skin", rows, cols, position, shade=shade)


# ---------- детали морды ----------

def oriented_sphere(mesh, bone, tile, center, radius, axis, sides=28, rings=16):
    profile = [(radius * math.sin(math.pi * i / rings), -radius * math.cos(math.pi * i / rings))
               for i in range(rings + 1)]
    tm.lathe(mesh, bone, tile, profile, center=center, axis=axis, sides=sides)


def ellipsoid(mesh, bone, tile, center, radii, rows=10, cols=16):
    def position(i, j):
        phi = math.pi * i / (rows - 1)
        a = 2 * math.pi * j / cols
        return (center[0] + radii[0] * math.sin(phi) * math.sin(a), center[1] - radii[1] * math.cos(phi),
                center[2] - radii[2] * math.sin(phi) * math.cos(a))

    tm.surface(mesh, bone, tile, rows, cols, position)


def eyes(mesh):
    for side in (1, -1):
        p, n = locate(side * EYE_X, EYE_Y)
        centre = tm.add(p, tm.mul(n, EYE_R - 3.0))
        oriented_sphere(mesh, "body", "eye", centre, EYE_R, n, sides=dense(28, 10), rings=dense(16, 6))
        tm.torus(mesh, "body", "flesh", tm.add(centre, tm.mul(n, 1.4)), n, EYE_R - 0.4, 0.9,
                 sides=dense(32, 12), ring_sides=dense(10, 5))
        eyelid(mesh, centre, n, side)


def eyelid(mesh, centre, fwd, side):
    """Тяжёлое верхнее веко, срезанное углом к переносице, — злой взгляд."""
    up = tm.norm(tm.sub((0.0, 1.0, 0.0), tm.mul(fwd, fwd[1])))
    out = tm.norm(tm.cross(up, fwd))
    if out[0] * side < 0:
        out = tm.mul(out, -1)
    rows, cols = dense(12, 5), dense(26, 9)
    radius = EYE_R + 0.35

    def edge(hz):
        return 0.05 + 0.26 * (hz / 1.45)

    def direction_at(i, j):
        hz = -1.45 + 2.9 * j / (cols - 1)
        el0 = edge(hz)
        el = 1.5 - (1.5 - el0) * (i / (rows - 1))
        return tm.add(tm.add(tm.mul(fwd, math.cos(el) * math.cos(hz)), tm.mul(out, math.cos(el) * math.sin(hz))),
                      tm.mul(up, math.sin(el)))

    def position(i, j):
        bulge = 0.35 * math.sin(math.pi * i / (rows - 1))
        return tm.add(centre, tm.mul(direction_at(i, j), radius + bulge))

    def shade(i, j, p):
        return 0.55 + 0.45 * (i / (rows - 1))

    part = "lid_l" if side > 0 else "lid_r"
    tm.surface(mesh, part, "flesh", rows, cols, position, shade=shade, closed_u=False)
    rim = [tm.add(centre, tm.mul(direction_at(rows - 1, j), radius + 0.15)) for j in range(cols)]
    sweep(mesh, part, "flesh", rim, lambda f, d: 0.6 * (0.55 + 0.45 * math.sin(math.pi * f)), sides=dense(8, 5), v_len=40.0)
    # Положительный поворот вокруг up × fwd ведёт верх века вперёд и вниз — веко закрывается
    axis = tm.norm(tm.cross(up, fwd))
    mesh.extras[part] = mirrored(centre) + [round(-axis[0], 4), round(axis[1], 4), round(axis[2], 4)]


def beak(mesh):
    root, _ = locate(0.0, -2.2, -2.2)
    mid, _ = locate(0.0, -7.0, 2.4)
    tip, _ = locate(0.0, -14.2, 4.0)
    rows, cols = dense(30, 10), dense(28, 10)
    centers = []
    for i in range(rows):
        w = i / (rows - 1)
        centers.append(tm.add(tm.add(tm.mul(root, (1 - w) ** 2), tm.mul(mid, 2 * w * (1 - w))), tm.mul(tip, w * w)))

    def frame(i):
        a = centers[max(0, i - 1)]
        b = centers[min(rows - 1, i + 1)]
        tangent = tm.norm(tm.sub(b, a))
        side = (1.0, 0.0, 0.0)
        fwd = tm.norm(tm.cross(side, tangent))
        if fwd[2] > 0:
            fwd = tm.mul(fwd, -1)
        return side, fwd

    def position(i, j):
        w = i / (rows - 1)
        # Клюв идёт сверху вниз, голова — снизу вверх: обход по кругу обратный, иначе грани смотрят внутрь
        a = -2 * math.pi * j / cols
        half = 3.6 * (1 - w) ** 0.7 + 0.12
        depth = 3.4 * (1 - w) ** 0.55 + 0.12
        c = math.cos(a)
        f = depth * c + 0.9 * depth * max(0.0, c) ** 8 if c > 0 else 1.6 * depth * c
        lat = half * math.sin(a) * (1.0 - 0.15 * max(0.0, c))
        side, fwd = frame(i)
        return tm.add(centers[i], tm.add(tm.mul(side, lat), tm.mul(fwd, f)))

    def shade(i, j, p):
        a = 2 * math.pi * j / cols
        return 0.7 + 0.3 * max(0.0, math.cos(a))

    tm.surface(mesh, "body", "beak", rows, cols, position, shade=shade)


def lips(mesh):
    for side in (1, -1):
        p, n = locate(side * 3.9, -17.0, -0.3)
        ellipsoid(mesh, "body", "flesh", p, (3.3, 1.9, 2.3))
    p, n = locate(0.0, -18.4, -0.6)
    ellipsoid(mesh, "body", "flesh", p, (2.6, 1.5, 2.0))


WARTS = [
    (-17.5, 9.0, 1.3), (-19.0, 12.5, 0.9), (-15.0, 13.0, 0.7), (-21.0, 6.5, 0.8), (-12.5, 5.6, 1.4),
    (15.5, 15.5, 1.5), (6.5, 7.8, 0.9), (-10.5, 7.5, 0.8), (-23.0, -1.0, 1.0), (21.0, -9.5, 0.8),
    (-7.0, 21.0, 0.7), (25.5, 9.0, 0.9), (-26.0, 3.0, 0.7), (12.5, -14.5, 0.6), (-4.5, -6.5, 0.5),
]


def warts(mesh):
    for x, y, r in WARTS:
        p, n = locate(x, y)
        oriented_sphere(mesh, "body", "flesh", tm.add(p, tm.mul(n, r * 0.35)), r, n, sides=dense(12, 6),
                        rings=dense(7, 4))


# ---------- щупальца ----------

def catmull(points, steps):
    out = []
    pts = [points[0]] + points + [points[-1]]
    for k in range(1, len(pts) - 2):
        p0, p1, p2, p3 = pts[k - 1], pts[k], pts[k + 1], pts[k + 2]
        for s in range(steps):
            t = s / steps
            t2, t3 = t * t, t * t * t
            out.append(tuple(0.5 * ((2 * p1[i]) + (-p0[i] + p2[i]) * t + (2 * p0[i] - 5 * p1[i] + 4 * p2[i] - p3[i]) * t2
                                    + (-p0[i] + 3 * p1[i] - 3 * p2[i] + p3[i]) * t3) for i in range(3)))
    out.append(points[-1])
    return out


def sweep(mesh, bone, tile, path, radius, sides=9, v_len=64.0, index=None):
    """Труба по ломаной с параллельным переносом рамки; radius(доля длины, длина px)."""
    lengths = [0.0]
    for a, b in zip(path, path[1:]):
        lengths.append(lengths[-1] + math.dist(a, b))
    total = lengths[-1]
    tangents = []
    for k in range(len(path)):
        a = path[max(0, k - 1)]
        b = path[min(len(path) - 1, k + 1)]
        tangents.append(tm.norm(tm.sub(b, a)))
    e1, _ = tm.basis(tangents[0])
    frames = []
    for tng in tangents:
        e1 = tm.norm(tm.sub(e1, tm.mul(tng, tm.dot(e1, tng))))
        frames.append((e1, tm.cross(tng, e1)))
    rings = []
    for k, p in enumerate(path):
        f1, f2 = frames[k]
        r = radius(lengths[k] / total, lengths[k])
        ring = []
        for j in range(sides + 1):
            a = 2 * math.pi * j / sides
            radial = tm.add(tm.mul(f1, math.cos(a)), tm.mul(f2, math.sin(a)))
            ring.append((tm.add(p, tm.mul(radial, r)), radial, (j / sides, min(1.0, lengths[k] / v_len))))
        rings.append(ring)
    quads = mesh.quads(bone)
    for k in range(len(rings) - 1):
        shade_a = 0.7 + 0.3 * mt.smooth(0.0, 0.25, lengths[k] / total)
        shade_b = 0.7 + 0.3 * mt.smooth(0.0, 0.25, lengths[k + 1] / total)
        for j in range(sides):
            quad = []
            for (kk, jj, sh) in ((k, j, shade_a), (k, j + 1, shade_a), (k + 1, j + 1, shade_b), (k + 1, j, shade_b)):
                pos, nrm, (u, v) = rings[kk][jj]
                attr = None if index is None else (index, lengths[kk] / total, lengths[kk] / 16)
                quad.append((pos, nrm, mesh.uv(tile, u, v), sh, attr))
            quads.append(quad)
    tip = path[-1]
    return total, tip


def tentacles(mesh):
    rng = random.Random(1898)
    for side, name in ((1, "tentacles_l"), (-1, "tentacles_r")):
        for k in range(8):
            rx = side * (2.8 + 1.6 * k)
            ry = -17.0 + 0.55 * k + rng.uniform(-0.6, 0.6)
            root, n = locate(rx, ry, -0.6)
            kind = ("hang", "ground", "hang", "ground", "arch", "ground", "arch", "arch")[k]
            if kind == "arch":
                psi = side * rng.uniform(1.35, 2.3)
            elif kind == "ground":
                psi = side * (0.35 + 0.22 * k + rng.uniform(-0.1, 0.1))
            else:
                psi = side * (0.15 + 0.1 * k)
            out = (math.sin(psi), 0.0, -math.cos(psi))
            perp = (-out[2] * side, 0.0, out[0] * side)

            def at(dist, height, lateral=0.0, root=root, out=out, perp=perp):
                return (root[0] + out[0] * dist + perp[0] * lateral, height,
                        root[2] + out[2] * dist + perp[2] * lateral)

            wob = rng.choice((-1, 1))
            if kind == "hang":
                pts = [root, at(2.0, root[1] - 2.5), at(4.5, 1.3, 1.2 * wob), at(8.0, 0.9, -1.6 * wob),
                       at(11.5, 1.0, 1.4 * wob), at(13.5, 2.4, 0.4 * wob), at(12.4, 3.4, -0.7 * wob)]
            elif kind == "ground":
                reach = rng.uniform(22, 32)
                pts = [root, at(3.0, root[1] - 2.2), at(6.5, 1.2, 1.4 * wob), at(reach * 0.45, 0.9, -2.4 * wob),
                       at(reach * 0.7, 1.0, 2.2 * wob), at(reach * 0.92, 1.1, -1.2 * wob), at(reach, 2.8, 0.8 * wob),
                       at(reach * 0.95, 4.4, 2.2 * wob), at(reach * 0.88, 3.6, 1.6 * wob)]
            else:
                top = rng.uniform(26, 40)
                reach = rng.uniform(14, 20)
                pts = [root, at(2.5, root[1] - 1.5), at(7.0, root[1] + 1.0, 0.8 * wob), at(reach * 0.75, top * 0.6, -0.8 * wob),
                       at(reach * 0.95, top, 0.4 * wob), at(reach * 1.2, top * 0.93, 1.6 * wob),
                       at(reach * 1.45, top * 0.6, 0.8 * wob), at(reach * 1.6, top * 0.25, -0.8 * wob),
                       at(reach * 1.75, 1.6, 0.4 * wob), at(reach * 1.95, 0.9, 1.8 * wob),
                       at(reach * 2.1, 2.4, 1.0 * wob), at(reach * 2.03, 3.6, -0.3 * wob)]
            path = catmull(pts, dense(7, 3))
            r0 = 1.35 if kind == "arch" else 1.2
            seed = 900 + k + (0 if side > 0 else 50)

            def radius(f, dist, r0=r0, seed=seed):
                core = r0 * (1.0 - f) ** 0.8 + 0.2
                knot = 1.0 + 0.22 * (mt.value_noise(dist * 0.7, 0.5, seed) - 0.5) \
                    + 0.12 * (mt.value_noise(dist * 2.3, 1.5, seed) - 0.5)
                return core * knot

            index = k + (0 if side > 0 else 8)
            sweep(mesh, name, "whip", path, radius, sides=dense(9, 5), v_len=90.0, index=index)
            mesh.extras[f"tentacle_{index}"] = mirrored(root) + [round(-out[0], 4), round(out[2], 4)]


# ---------- текстуры ----------

LIGHT = (204, 194, 164)
MID = (156, 144, 116)
DARK = (84, 72, 56)
CREVICE = (40, 32, 26)


def skin_painter():
    size = 512
    grid = [[fields(theta_of(i / size), j / (size - 1), i / size)[0] for i in range(size)] for j in range(size)]

    def sample(u, v):
        x = (u % 1.0) * size
        y = min(1.0, max(0.0, v)) * (size - 1)
        i0, j0 = int(math.floor(x)), int(min(size - 2, math.floor(y)))
        fx, fy = x - i0, y - j0
        i0 %= size
        i1 = (i0 + 1) % size
        a = grid[j0][i0] * (1 - fx) + grid[j0][i1] * fx
        b = grid[j0 + 1][i0] * (1 - fx) + grid[j0 + 1][i1] * fx
        return a * (1 - fy) + b * fy

    def paint(u, v):
        theta = theta_of(u)
        d, m = fields(theta, v, u)
        here = sample(u, v)
        cav = 0.0
        for e in (2.0 / size, 6.0 / size):
            cav += (sample(u + e, v) + sample(u - e, v) + sample(u, v + e) + sample(u, v - e)) / 4 - here
        light = 0.58 + 0.3 * mt.smooth(0.45, 0.95, v) - 0.3 * mt.smooth(0.3, 0.04, v)
        light += 0.12 * (mt.fbm(u, v, 701, base=4) - 0.5)
        light -= 0.55 * mt.smooth(0.0, 1.6, cav)
        light += 0.18 * mt.smooth(0.0, 1.2, -cav)
        c = mt.mix(DARK, MID, mt.smooth(0.05, 0.5, light))
        c = mt.mix(c, LIGHT, mt.smooth(0.5, 1.0, light))
        ink = 0.7 * mt.smooth(0.7, 2.2, cav) + 0.85 * m["socket"] ** 2 + 0.9 * m["slit"]
        c = mt.mix(c, CREVICE, min(1.0, ink))
        rho = math.hypot(m["x"], m["y"] + 6.0)
        alpha = math.atan2(m["y"] + 6.0, m["x"])
        lines = mt.smooth(0.9, 0.99, abs(math.sin(alpha * 31.0 + 5.0 * mt.fbm(u, v, 703, base=12))))
        lines *= mt.smooth(0.35, 0.65, mt.fbm(u * 2, v * 2, 709, base=10))
        c = mt.scale(c, 1.0 - 0.3 * lines * m["fan"])
        pore = mt.value_noise(u * 300, v * 300, 704, period_x=300)
        c = mt.scale(c, 0.95 + 0.08 * pore)
        speck = mt.smooth(0.93, 0.97, mt.value_noise(u * 260, v * 260, 705, period_x=260))
        c = mt.scale(c, 1.0 - 0.4 * speck * mt.smooth(0.3, 0.6, v))
        vein_zone = gauss(wrap(theta) - 1.05, (v - 0.74) * 6.0, 0.32, 0.9)
        vein = mt.smooth(0.035, 0.0, abs(mt.fbm(u, v, 707, base=10) - 0.5))
        c = mt.mix(c, (150, 70, 60), 0.8 * vein * vein_zone)
        c = mt.mix(c, (176, 122, 104), 0.25 * vein_zone)
        sheen = mt.smooth(0.7, 0.9, mt.fbm(u, v, 708, base=6)) * mt.smooth(0.45, 0.85, v)
        return mt.mix(c, (236, 230, 210), 0.35 * sheen)

    return paint


def eye(u, v):
    c = (14, 8, 7)
    iris = mt.smooth(0.62, 0.8, v) * (1 - mt.smooth(0.88, 0.95, v))
    c = mt.mix(c, (52, 18, 12), iris)
    c = mt.mix(c, (96, 34, 20), 0.4 * math.exp(-((v - 0.8) / 0.035) ** 2))
    c = mt.scale(c, 0.85 + 0.3 * mt.fbm(u, v, 711, base=12))
    du = min(abs(u - 0.56), 1 - abs(u - 0.56))
    glint = math.exp(-(du / 0.06) ** 2 - ((v - 0.9) / 0.035) ** 2)
    small = math.exp(-(min(abs(u - 0.42), 1 - abs(u - 0.42)) / 0.025) ** 2 - ((v - 0.83) / 0.018) ** 2)
    rim = 0.18 * math.exp(-((v - 0.68) / 0.03) ** 2)
    return mt.mix(c, (250, 248, 244), min(1.0, 1.5 * glint + 0.8 * small + rim))


def beak_tex(u, v):
    side = abs(math.sin(2 * math.pi * u))
    c = mt.mix((216, 206, 176), (150, 138, 110), 0.55 * side + 0.25 * mt.smooth(0.5, 1.0, v))
    c = mt.scale(c, 0.92 + 0.14 * mt.fbm(u, v, 721, base=8))
    lines = mt.smooth(0.93, 0.995, abs(math.sin(v * 40.0 + 3.0 * mt.fbm(u, v, 722, base=6))))
    c = mt.scale(c, 1.0 - 0.15 * lines * mt.smooth(0.5, 0.05, v))
    speck = mt.smooth(0.93, 0.97, mt.value_noise(u * 120, v * 120, 723, period_x=120))
    return mt.scale(c, 1.0 - 0.3 * speck)


def flesh(u, v):
    c = mt.mix(DARK, MID, 0.35 + 0.55 * mt.fbm(u, v, 731, base=5))
    c = mt.scale(c, 0.9 + 0.15 * mt.fbm(u, v, 732, base=24))
    sheen = mt.smooth(0.68, 0.88, mt.fbm(u, v, 733, base=9))
    return mt.mix(c, LIGHT, 0.35 * sheen)


def whip(u, v):
    dist = v * 90.0
    base = mt.fbm(u, v * 6, 741, base=5)
    c = mt.mix((104, 92, 72), (178, 166, 136), 0.3 + 0.6 * base)
    bump = mt.fbm(u, dist / 30.0, 742, base=6, octaves=3)
    c = mt.mix(c, (206, 196, 166), 0.35 * mt.smooth(0.65, 0.9, bump))
    c = mt.scale(c, 1.0 - 0.3 * mt.smooth(0.35, 0.1, bump))
    crease = mt.smooth(0.94, 0.995, abs(math.sin(dist * 2.4 + 4.0 * mt.fbm(u, v * 3, 743, base=4))))
    c = mt.scale(c, 1.0 - 0.3 * crease * mt.smooth(0.4, 0.7, mt.fbm(u, v * 5, 744, base=6)))
    speck = mt.smooth(0.9, 0.96, mt.value_noise(u * 36, v * 160, 745, period_x=36))
    c = mt.scale(c, 1.0 - 0.3 * speck)
    under = math.exp(-((min(abs(u - 0.75), 1 - abs(u - 0.75))) / 0.18) ** 2)
    return mt.scale(c, 1.0 - 0.22 * under)


def paint_atlas():
    painters = {"skin": skin_painter(), "whip": whip, "eye": eye, "beak": beak_tex, "flesh": flesh}
    pixels = [[(0, 0, 0, 0)] * ATLAS for _ in range(ATLAS)]
    for name, (x0, y0, size) in TILES.items():
        fn = painters[name]
        span = size - 2 * INSET
        for py in range(size):
            v = min(1.0, max(0.0, (py - INSET) / span))
            line = pixels[y0 + py]
            for px in range(size):
                u = min(1.0, max(0.0, (px - INSET) / span))
                c = fn(u, v)
                line[x0 + px] = (max(0, min(255, int(c[0]))), max(0, min(255, int(c[1]))),
                                 max(0, min(255, int(c[2]))), 255)
    return pixels


def build(lod):
    global LOD
    LOD = lod
    mesh = AtlasMesh(atlas=ATLAS, tiles=TILES, tile=512)
    body(mesh)
    eyes(mesh)
    beak(mesh)
    lips(mesh)
    warts(mesh)
    tentacles(mesh)
    return mesh


def main(assets):
    """Полная модель и облегчённая (дальние марсиане) — на одной текстуре."""
    os.makedirs(f"{assets}/mesh", exist_ok=True)
    for name, lod in (("martian", 1.0), ("martian_lod", 0.42)):
        mesh = build(lod)
        with open(f"{assets}/mesh/{name}.json", "w") as f:
            json.dump(mesh.to_json(), f, separators=(",", ":"))
        print(f"{name}: {mesh.count()} quads", {k: len(v) for k, v in mesh.parts.items()})
    if "--no-texture" not in sys.argv:
        with open(f"{assets}/textures/entity/martian.png", "wb") as f:
            f.write(gun.png(paint_atlas()))


if __name__ == "__main__":
    main(sys.argv[1])
