#!/usr/bin/env python3
"""Марсианин-гуманоид: высокий и тонкий, с крупной головой и большими
тёмными миндалевидными глазами, мягкой улыбкой и длинными трёхпалыми руками.
По просьбе пользователя — приветливый, вместо книжной туши.

Пиксели Blockbench (16 px = 1 блок), лицо на север (-Z), рост около 2,4 блока.
Части и их шарниры (PIVOTS, координаты до отражения x в to_json):
body (туловище и шея), head (голова, шея), arm_l/arm_r (плечо), forearm_l/forearm_r
(локоть, с кистью), leg_l/leg_r (бедро), shin_l/shin_r (колено, со стопой).
Запуск: python3 tools/model/gen_martian.py src/main/resources/assets/wotw
"""
import json
import math
import os
import sys

import gen_field_gun as gun
import mesh_textures as mt
import tripod_mesh as tm

ATLAS = 512
TILE = 256
TILES = {"skin": (0, 0), "eye": (1, 0), "mouth": (0, 1), "nail": (1, 1)}

NECK = (0.0, 30.0, 0.2)
HEAD = (0.0, 36.0, -0.4)
SHOULDER = (4.2, 27.4, 0.2)
ELBOW = (4.9, 19.6, 0.6)
WRIST = (5.1, 12.4, -0.2)
HIP = (2.2, 16.0, 0.2)
KNEE = (2.4, 8.6, -0.5)
ANKLE = (2.4, 1.4, 0.4)


def ellipsoid(mesh, part, tile, centre, radii, rows=12, cols=20, axes=None, warp=None, shade=None):
    """Эллипсоид по осям axes (по умолчанию x, y, z). warp(t, a, p) правит точку в
    локальных координатах до поворота: t — от низа (0) к верху (1), a — угол."""
    ex, ey, ez = axes or ((1.0, 0.0, 0.0), (0.0, 1.0, 0.0), (0.0, 0.0, 1.0))

    def position(i, j):
        t = i / (rows - 1)
        a = 2 * math.pi * j / cols
        phi = math.pi * t
        s = math.sin(phi)
        p = (radii[0] * s * math.sin(a), -radii[1] * math.cos(phi), -radii[2] * s * math.cos(a))
        if warp:
            p = warp(t, a, p)
        return tm.add(centre, tm.add(tm.add(tm.mul(ex, p[0]), tm.mul(ey, p[1])), tm.mul(ez, p[2])))

    tm.surface(mesh, part, tile, rows, cols, position, shade=shade)


def limb(mesh, part, start, end, r0, r1, sides=12):
    """Конечность: труба со скруглёнными концами-суставами."""
    tm.tube(mesh, part, "skin", start, end, r0, r1, sides=sides, caps=False, bulge=0.12 * r0)
    tm.sphere(mesh, part, "skin", start, r0 * 1.02, sides=sides, rings=6)
    tm.sphere(mesh, part, "skin", end, r1 * 1.02, sides=sides, rings=6)


def torso(mesh):
    bottom, top = 13.6, 29.0

    def half_width(t):
        # Таз → узкая талия → грудь → покатые плечи
        return 3.1 - 0.9 * math.sin(math.pi * min(1.0, t / 0.6)) + 1.3 * mt.smooth(0.35, 0.8, t)

    def position(i, j):
        t = i / 27
        a = 2 * math.pi * j / 36
        y = bottom + (top - bottom) * t
        w = half_width(t)
        d = w * (0.62 + 0.08 * mt.smooth(0.5, 0.8, t))
        # Скругление низа и верха
        cap = math.sin(math.pi * 0.5 * min(1.0, t / 0.08)) * math.sin(math.pi * 0.5 * min(1.0, (1 - t) / 0.16))
        cap = max(cap, 0.0) ** 0.6
        shoulder = 1.0 + 0.12 * mt.smooth(0.7, 0.88, t) * abs(math.sin(a))
        x = w * cap * shoulder * math.sin(a)
        z = -d * cap * math.cos(a)
        # Чуть сутулая спина, грудь вперёд
        z += 0.5 * mt.smooth(0.5, 0.9, t)
        return (x, y, z)

    def shade(i, j, p):
        t = i / 27
        return 0.72 + 0.28 * mt.smooth(0.0, 0.5, t)

    tm.surface(mesh, "body", "skin", 28, 36, position, shade=shade)
    limb(mesh, "body", (0.0, 27.5, 0.4), NECK, 1.15, 1.0)
    # Ключицы
    for side in (1, -1):
        tm.tube(mesh, "body", "skin", (0.4 * side, 27.8, -1.6), (3.6 * side, 27.6, -0.6), 0.45, 0.4, sides=8)


def head(mesh):
    def warp(t, a, p):
        x, y, z = p
        # Большой свод черепа, к подбородку голова сужается клином
        narrow = 0.48 + 0.52 * mt.smooth(0.05, 0.6, t)
        x *= narrow
        z *= 0.6 + 0.4 * mt.smooth(0.0, 0.5, t)
        if z < 0:
            # Лицо площе затылка
            z *= 0.88
        # Подбородок чуть вперёд
        z -= 0.8 * (1 - mt.smooth(0.0, 0.35, t))
        return (x, y, z)

    def shade(i, j, p):
        t = i / 29
        return 0.8 + 0.2 * mt.smooth(0.1, 0.5, t)

    ellipsoid(mesh, "head", "skin", HEAD, (4.4, 5.4, 4.8), rows=30, cols=40, warp=warp, shade=shade)
    limb(mesh, "head", NECK, tm.add(HEAD, (0.0, -3.0, 0.4)), 1.0, 1.1)
    # Большие миндалевидные глаза, приподнятые к вискам
    for side in (1, -1):
        tilt = math.radians(30.0) * side
        face = tm.norm((0.42 * side, 0.08, -1.0))
        long_axis = tm.norm((math.cos(tilt), math.sin(abs(tilt)) * 0.9, 0.38 * side))
        up = tm.norm(tm.cross(face, long_axis)) if side > 0 else tm.norm(tm.cross(long_axis, face))
        centre = tm.add(HEAD, (1.75 * side, -0.6, -3.55))
        ellipsoid(mesh, "head", "eye", centre, (1.85, 1.1, 0.6), rows=10, cols=20,
                  axes=(long_axis, up, tm.mul(face, -1.0)))
        # Мягкая надбровная складка
        brow = tm.add(centre, tm.add(tm.mul(up, 1.05), tm.mul(face, -0.15)))
        tm.tube(mesh, "head", "skin", tm.add(brow, tm.mul(long_axis, -1.5)), tm.add(brow, tm.mul(long_axis, 1.4)),
                0.32, 0.22, sides=8)
    # Маленький нос — два бугорка с ноздрями
    for side in (1, -1):
        tm.sphere(mesh, "head", "skin", tm.add(HEAD, (0.35 * side, -2.4, -4.5)), 0.32, sides=8, rings=4)
    # Улыбка: дуга уголками вверх
    prev = None
    for k in range(9):
        s = k / 8 * 2 - 1
        p = tm.add(HEAD, (1.15 * s, -3.45 + 0.35 * s * s, -4.05 + 0.45 * s * s))
        if prev:
            tm.tube(mesh, "head", "mouth", prev, p, 0.16, 0.16, sides=6, caps=False)
        prev = p


def arm(mesh, side):
    suffix = "l" if side > 0 else "r"
    sh = (SHOULDER[0] * side, SHOULDER[1], SHOULDER[2])
    el = (ELBOW[0] * side, ELBOW[1], ELBOW[2])
    wr = (WRIST[0] * side, WRIST[1], WRIST[2])
    limb(mesh, f"arm_{suffix}", sh, el, 1.0, 0.72)
    fore = f"forearm_{suffix}"
    limb(mesh, fore, el, wr, 0.7, 0.52)
    # Узкая ладонь и три длинных пальца с округлыми подушечками
    palm = tm.add(wr, (0.1 * side, -1.1, -0.2))
    ellipsoid(mesh, fore, "skin", palm, (0.55, 1.2, 0.85), rows=8, cols=12)
    for k, spread in enumerate((-0.32, 0.0, 0.32)):
        base = tm.add(palm, (0.15 * side, -0.9, spread * 2.0 - 0.2))
        mid = tm.add(base, (0.15 * side, -1.6, spread * 1.2 - 0.25))
        tip = tm.add(mid, (-0.05 * side, -1.4, spread * 0.6 - 0.35))
        tm.tube(mesh, fore, "skin", base, mid, 0.26, 0.22, sides=7, caps=False)
        tm.tube(mesh, fore, "skin", mid, tip, 0.22, 0.17, sides=7, caps=False)
        tm.sphere(mesh, fore, "nail", tip, 0.24, sides=7, rings=4)
        tm.sphere(mesh, fore, "skin", mid, 0.25, sides=7, rings=4)
    thumb = tm.add(palm, (-0.3 * side, -0.2, -0.8))
    tm.tube(mesh, fore, "skin", thumb, tm.add(thumb, (-0.2 * side, -1.3, -0.9)), 0.26, 0.2, sides=7)


def leg(mesh, side):
    suffix = "l" if side > 0 else "r"
    hip = (HIP[0] * side, HIP[1], HIP[2])
    knee = (KNEE[0] * side, KNEE[1], KNEE[2])
    ankle = (ANKLE[0] * side, ANKLE[1], ANKLE[2])
    limb(mesh, f"leg_{suffix}", hip, knee, 1.45, 0.95)
    shin = f"shin_{suffix}"
    limb(mesh, shin, knee, ankle, 0.9, 0.6)
    # Длинная узкая стопа
    heel = tm.add(ankle, (0.0, -0.75, 0.5))
    toe = tm.add(ankle, (0.05 * side, -0.85, -3.4))
    tm.tube(mesh, shin, "skin", heel, toe, 0.7, 0.55, sides=10, bulge=0.15)


# ---------- текстуры ----------

def skin(u, v):
    """Гладкая серо-голубая кожа с тёплым отливом, мелкими крапинками и мягким блеском."""
    base = mt.scale((158, 170, 172), 0.86 + 0.18 * mt.fbm(u, v, 401, base=4))
    warm = mt.smooth(0.5, 0.8, mt.fbm(u, v, 405, base=7))
    c = mt.mix(base, (176, 168, 170), 0.35 * warm)
    freckle = mt.smooth(0.86, 0.93, mt.value_noise(u * 70, v * 70, 406, period_x=70))
    c = mt.mix(c, (118, 130, 136), 0.35 * freckle)
    sheen = mt.smooth(0.7, 0.9, mt.fbm(u, v, 403, base=10))
    return mt.mix(c, (222, 230, 232), 0.22 * sheen)


def eye(u, v):
    """Глубокие тёмные глаза с тёплым отливом и крупными бликами — живой, добрый взгляд.

    u — по кругу эллипсоида (0,5 — вперёд), v — снизу вверх."""
    c = mt.mix((24, 22, 34), (52, 46, 70), mt.smooth(0.25, 0.8, v))
    dx = (u + 0.5) % 1.0 - 0.5
    glint = math.exp(-((dx + 0.06) ** 2 + (v - 0.68) ** 2) / 0.0025)
    small = math.exp(-((dx - 0.07) ** 2 + (v - 0.42) ** 2) / 0.0006)
    c = mt.mix(c, (236, 240, 246), min(1.0, 0.95 * glint + 0.8 * small))
    return c


def mouth_tex(u, v):
    return mt.scale((96, 82, 92), 0.85 + 0.2 * mt.fbm(u, v, 411, base=8))


def nail(u, v):
    return mt.mix((128, 138, 146), (182, 190, 196), mt.fbm(u, v, 421, base=6))


PAINTERS = {"skin": skin, "eye": eye, "mouth": mouth_tex, "nail": nail}


def main(assets):
    mesh = tm.Mesh(atlas=ATLAS, tiles=TILES, tile=TILE)
    torso(mesh)
    head(mesh)
    for side in (1, -1):
        arm(mesh, side)
        leg(mesh, side)
    os.makedirs(f"{assets}/mesh", exist_ok=True)
    with open(f"{assets}/mesh/martian.json", "w") as f:
        json.dump(mesh.to_json(), f, separators=(",", ":"))
    pixels = [[(0, 0, 0, 0)] * ATLAS for _ in range(ATLAS)]
    mt.paint(pixels, TILES, PAINTERS, TILE)
    with open(f"{assets}/textures/entity/martian.png", "wb") as f:
        f.write(gun.png(pixels))
    print(f"martian: {mesh.count()} quads")


if __name__ == "__main__":
    main(sys.argv[1])
