#!/usr/bin/env python3
"""Камера на щупальце триножника: круглая выпуклая красная линза в серой
кольцевой оправе с зубцами по краю, тёмный корпус сзади (по рисунку пользователя,
без антенн). Отдельно — звено щупальца длиной 1 блок вдоль +Y, рендерер
растягивает и ставит звенья вдоль изгиба.

Пиксели Blockbench (16 px = 1 блок). Линза смотрит на +Z, центр головы в нуле.
Части: head, segment; для ручного щупальца — claw_palm (гнездо клешни) и
claw_finger (один палец в плоскости +Y; рендерер ставит три через 120° и сводит их
вокруг шарнира FINGER_PIVOT по оси X). Атлас 256: металл оправы, корпус, линза, звено.
Запуск: python3 tools/model/gen_probe.py src/main/resources/assets/wotw
"""
import json
import math
import os
import sys

import gen_field_gun as gun
import mesh_textures as mt
import tripod_mesh as tm

ATLAS = 256
TILE = 128
TILES = {"steel": (0, 0), "housing": (1, 0), "lens": (0, 1), "segment": (1, 1)}
AXIS = (0.0, 0.0, 1.0)

RIM_R = 5.0
LENS_R = 4.2
TEETH = 11
SEGMENT_R = 2.4


def head(mesh):
    housing = [(0.0, -4.6), (1.8, -4.5), (3.4, -3.8), (4.5, -2.6), (5.0, -1.2), (5.1, 0.0)]
    tm.lathe(mesh, "head", "housing", housing, axis=AXIS, sides=32)
    rim = [(5.1, 0.0), (5.7, 0.25), (6.0, 0.9), (6.0, 1.6), (5.7, 2.1), (5.0, 2.3), (LENS_R, 2.2)]
    tm.lathe(mesh, "head", "steel", rim, axis=AXIS, sides=32)
    lens = [(LENS_R * math.cos(a), 2.2 + 1.7 * math.sin(a))
            for a in (math.pi / 2 * k / 8 for k in range(9))]
    tm.lathe(mesh, "head", "lens", lens, axis=AXIS, sides=32)
    # Зубцы по краю оправы, как на рисунке: по верху и боку, внизу гладко
    for k in range(TEETH):
        a = math.radians(-25 + 230 * k / (TEETH - 1))
        width = 1.1 if k % 3 else 1.5
        tooth(mesh, a, width)
    # Гнездо щупальца сзади
    tm.tube(mesh, "head", "housing", (0.0, 0.0, -6.4), (0.0, 0.0, -4.2), 1.9, 2.4, sides=16)


def tooth(mesh, angle, width):
    """Прямоугольный зубец на ободе: радиально наружу, по оси от передней кромки назад."""
    radial = (math.cos(angle), math.sin(angle), 0.0)
    side = (-math.sin(angle), math.cos(angle), 0.0)
    inner, outer = 5.6, 7.0
    z0, z1 = 0.3, 1.9
    corners = {}
    for r_name, r in (("i", inner), ("o", outer)):
        for s_name, s in (("l", -width / 2), ("r", width / 2)):
            for z_name, z in (("b", z0), ("f", z1)):
                corners[r_name + s_name + z_name] = (radial[0] * r + side[0] * s, radial[1] * r + side[1] * s, z)
    faces = [
        (("olb", "orb", "orf", "olf"), radial),
        (("ilf", "irf", "irb", "ilb"), tm.mul(radial, -1)),
        (("olf", "orf", "irf", "ilf"), (0.0, 0.0, 1.0)),
        (("ilb", "irb", "orb", "olb"), (0.0, 0.0, -1.0)),
        (("ilb", "olb", "olf", "ilf"), tm.mul(side, -1)),
        (("irf", "orf", "orb", "irb"), side),
    ]
    quads = mesh.quads("head")
    uvs = ((0.1, 0.1), (0.3, 0.1), (0.3, 0.3), (0.1, 0.3))
    for names, normal in faces:
        quads.append([(corners[n], normal, mesh.uv("steel", *uv)) for n, uv in zip(names, uvs)])


FINGER_PIVOT = (0.0, 2.8, 0.5)


def claw(mesh):
    """Клешня смотрит на +Z: гнездо-втулка и крючковатый палец, загнутый к оси."""
    palm = [(0.0, -5.5), (2.4, -5.5), (2.7, -4.6), (2.7, -2.0), (3.4, -1.6), (3.6, -0.6), (3.2, 0.4),
            (2.0, 0.9), (0.0, 1.0)]
    tm.lathe(mesh, "claw_palm", "housing", palm, axis=AXIS, sides=20)
    tm.torus(mesh, "claw_palm", "steel", (0.0, 0.0, -1.1), AXIS, 3.5, 0.45, sides=20, ring_sides=6)
    points = [FINGER_PIVOT, (0.0, 4.3, 3.6), (0.0, 5.0, 7.2), (0.0, 4.3, 10.4), (0.0, 2.6, 12.4),
              (0.0, 0.9, 12.8)]
    count = len(points) - 1
    for i in range(count):
        r0 = 1.15 - 0.7 * i / count
        r1 = 1.15 - 0.7 * (i + 1) / count
        tm.tube(mesh, "claw_finger", "steel", points[i], points[i + 1], r0, r1, sides=8, caps=i in (0, count - 1))
        tm.sphere(mesh, "claw_finger", "steel", points[i], r0 * 1.05, sides=8, rings=4)


def segment(mesh):
    """Звено: труба 1 блок вдоль +Y с утолщением-муфтой посередине."""
    length = 16.0
    profile = [(SEGMENT_R * 0.92, 0.0), (SEGMENT_R, 1.5), (SEGMENT_R, 6.0), (SEGMENT_R * 1.18, 7.0),
               (SEGMENT_R * 1.18, 9.0), (SEGMENT_R, 10.0), (SEGMENT_R, 14.5), (SEGMENT_R * 0.92, length)]
    tm.lathe(mesh, "segment", "segment", profile, axis=(0.0, 1.0, 0.0), sides=12)


def red_lens(u, v):
    """Выпуклая красная линза: тёмная к ободу, светлее к середине, широкий блик."""
    c = mt.mix((70, 6, 8), (196, 22, 26), mt.smooth(0.0, 0.85, v))
    c = mt.scale(c, 0.9 + 0.12 * mt.fbm(u, v, 811, base=6))
    du = min(abs(u - 0.62), 1 - abs(u - 0.62))
    glint = math.exp(-(du / 0.07) ** 2 - ((v - 0.55) / 0.12) ** 2)
    return mt.mix(c, (255, 190, 186), 0.55 * glint)


def housing(u, v):
    return mt.scale(mt.iron(u, v), 0.45)


def steel(u, v):
    return mt.leg(u, v)


PAINTERS = {"steel": steel, "housing": housing, "lens": red_lens, "segment": mt.tentacle}


def main(assets):
    mesh = tm.Mesh(atlas=ATLAS, tiles=TILES, tile=TILE)
    head(mesh)
    segment(mesh)
    claw(mesh)
    os.makedirs(f"{assets}/mesh", exist_ok=True)
    with open(f"{assets}/mesh/probe.json", "w") as f:
        json.dump(mesh.to_json(), f, separators=(",", ":"))
    pixels = [[(0, 0, 0, 0)] * ATLAS for _ in range(ATLAS)]
    mt.paint(pixels, TILES, PAINTERS, TILE)
    os.makedirs(f"{assets}/textures/entity", exist_ok=True)
    with open(f"{assets}/textures/entity/probe.png", "wb") as f:
        f.write(gun.png(pixels))
    print(f"probe: {mesh.count()} quads")


if __name__ == "__main__":
    main(sys.argv[1])
