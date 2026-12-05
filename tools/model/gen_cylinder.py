#!/usr/bin/env python3
"""Марсианский цилиндр по роману: «покрыт толстой чешуйчатой коркой тускло-серого
шлака», под отвалившейся коркой — светлый металл, торец отвинчивается.

Пиксели Blockbench (16 px = 1 блок), ось цилиндра вдоль Z, крышка на -Z.
Части: hull (корпус: кольца, рёбра, корка шлака с отслоениями), seams (швы колец —
светятся, пока цилиндр раскалён), lid (крышка: концентрические кольца, ступица,
болты, резьба), hole (тёмное нутро за крышкой). Длина и радиус — в CylinderEntity.
Отслоения корки в геометрии и в текстуре считаются одной функцией crust(u, v).
Запуск: python3 tools/model/gen_cylinder.py src/main/resources/assets/wotw
"""
import json
import math
import os
import sys

import gen_field_gun as gun
import mesh_textures as mt
import tripod_mesh as tm

ATLAS = 1024
TILE = 256
TILES = {"clinker": (0, 0), "metal": (1, 0), "thread": (2, 0), "dark": (3, 0), "lid": (0, 1), "seam": (1, 1)}

RADIUS = 64.0
HALF_LENGTH = 96.0
LID_DEPTH = 6.0
ROWS = 64
COLS = 112
BAND_STEP = 26.0
RIBS = 12


def crust(u, v):
    """Толщина шлака 0…1 (0 — корка отвалилась, виден металл). u — по кругу, v — вдоль."""
    lumps = mt.fbm(u, v * 2.0, 601, base=5)
    flake = mt.smooth(0.32, 0.42, mt.fbm(u, v * 2.0, 602, base=4))
    return flake * (0.55 + 0.45 * lumps)


def hull(mesh):
    z0, z1 = -HALF_LENGTH + LID_DEPTH, HALF_LENGTH - 10.0

    def band(z):
        d = abs(((z - z0) % BAND_STEP) - BAND_STEP * 0.5) / (BAND_STEP * 0.5)
        return mt.smooth(0.82, 0.95, d)

    def position(i, j):
        v = i / (ROWS - 1)
        u = j / COLS
        theta = 2 * math.pi * u
        z = z0 + (z1 - z0) * v
        rib = 0.7 * mt.smooth(0.9, 0.98, abs((u * RIBS) % 1.0 - 0.5) * 2)
        r = RADIUS + 1.4 * band(z) + rib + 3.2 * crust(u, v) - 0.6
        return (r * math.cos(theta), r * math.sin(theta), z)

    def shade(i, j, p):
        v = i / (ROWS - 1)
        u = j / COLS
        c = crust(u, v)
        # Края отслоений и кромки колец — в тени
        edge = 1.0 - 0.45 * mt.smooth(0.05, 0.3, c) * mt.smooth(0.6, 0.3, c)
        return max(0.35, 0.72 + 0.28 * c) * edge

    tm.surface(mesh, "hull", "clinker", ROWS, COLS, position, shade=shade)
    # Задний торец: скруглённый, в той же корке
    dome = [(RADIUS + 2.0, 0.0), (RADIUS - 2.0, 4.0), (RADIUS - 14.0, 8.0), (RADIUS - 32.0, 10.5), (0.0, 12.0)]
    tm.lathe(mesh, "hull", "clinker", dome, center=(0.0, 0.0, z1), axis=(0, 0, 1), sides=56)
    # Светлый металл обода, куда входит крышка
    rim = [(RADIUS + 1.6, 0.0), (RADIUS, -1.0), (RADIUS - 3.0, -1.4), (RADIUS - 8.0, -1.4), (RADIUS - 8.0, 0.0)]
    tm.lathe(mesh, "hull", "metal", rim, center=(0.0, 0.0, z0), axis=(0, 0, 1), sides=72)
    # Швы колец: тонкие стыки, светятся раскалёнными
    z = z0 + BAND_STEP * 0.5
    while z < z1:
        tm.torus(mesh, "seams", "seam", (0.0, 0.0, z), (0, 0, 1), RADIUS + 1.9, 0.45, sides=72, ring_sides=5)
        z += BAND_STEP
    tm.disc(mesh, "hole", "dark", (0.0, 0.0, z0 + 14.0), (0, 0, -1), RADIUS - 8.0, sides=56, rings=4)
    inner = [(RADIUS - 8.0, 0.0), (RADIUS - 8.0, 14.0)]
    tm.lathe(mesh, "hole", "thread", inner, center=(0.0, 0.0, z0), axis=(0, 0, 1), sides=56)
    for k in range(3):
        tm.torus(mesh, "hole", "metal", (0.0, 0.0, z0 + 4.0 + k * 4.0), (0, 0, 1), RADIUS - 8.6, 0.4, sides=56,
                 ring_sides=4)


def lid(mesh):
    b = "lid"
    z = -HALF_LENGTH + LID_DEPTH
    # Ступенчатые концентрические кольца торца, к центру — выпуклая ступица
    face = [(0.0, -9.0), (5.0, -9.0), (8.0, -8.0), (10.0, -6.0), (18.0, -5.5), (20.0, -4.5), (34.0, -4.0),
            (36.0, -3.0), (48.0, -2.6), (50.0, -1.8), (RADIUS - 9.0, -1.6), (RADIUS - 8.5, 0.0),
            (RADIUS - 8.5, 6.0), (0.0, 6.0)]
    tm.lathe(mesh, b, "lid", face, center=(0.0, 0.0, z - 2.0), axis=(0, 0, -1), sides=72)
    for k in range(6):
        tm.torus(mesh, b, "thread", (0.0, 0.0, z - 1.0 + k * 1.2), (0, 0, 1), RADIUS - 8.4, 0.45, sides=64,
                 ring_sides=5)
    # Болты по кольцам и радиальные спицы
    for ring_r, count in ((14.0, 8), (28.0, 12), (43.0, 16)):
        for k in range(count):
            a = 2 * math.pi * (k + 0.5) / count
            p = (ring_r * math.cos(a), ring_r * math.sin(a), z - 2.0 - (6.2 if ring_r < 20 else 5.0 if ring_r < 35
                                                                          else 3.7))
            tm.sphere(mesh, b, "metal", p, 1.0, sides=8, rings=4)
    for k in range(8):
        a = 2 * math.pi * k / 8
        start = (10.0 * math.cos(a), 10.0 * math.sin(a), z - 2.0 - 6.6)
        end = (50.0 * math.cos(a), 50.0 * math.sin(a), z - 2.0 - 3.2)
        tm.tube(mesh, b, "metal", start, end, 0.9, 0.7, sides=6)


# ---------- текстуры ----------

def clinker(u, v):
    """Корка шлака там, где crust > 0; где отвалилась — светлый исцарапанный металл."""
    c = crust(u, v)
    slag = mt.scale((104, 96, 86), 0.62 + 0.45 * mt.fbm(u, v * 2.0, 603, base=10))
    crack = mt.smooth(0.94, 0.99, abs(mt.fbm(u, v * 2.0, 604, base=14) - 0.5) * 2)
    slag = mt.mix(slag, (34, 30, 26), 0.55 * (1 - crack))
    ash = mt.smooth(0.6, 0.85, mt.fbm(u, v * 2.0, 605, base=20))
    slag = mt.mix(slag, (150, 144, 134), 0.35 * ash)
    metal_c = mt.weathered(mt.scale((176, 180, 186), 0.85 + 0.15 * mt.value_noise(u * 240, v * 8, 606,
                                                                                    period_x=240)), u, v, 607,
                           scratch=0.3)
    # Опалённая кромка вокруг отслоения
    burn = mt.smooth(0.0, 0.25, c) * mt.smooth(0.45, 0.2, c)
    out = mt.mix(metal_c, slag, mt.smooth(0.08, 0.2, c))
    return mt.mix(out, (40, 30, 24), 0.6 * burn)


def metal(u, v):
    c = mt.scale((196, 200, 206), 0.85 + 0.15 * mt.value_noise(u * 240, v * 6, 311, period_x=240))
    return mt.weathered(c, u, v, 312, scratch=0.3)


def thread(u, v):
    ridge = 0.5 + 0.5 * math.sin(v * math.pi * 24)
    return mt.scale((170, 174, 180), 0.55 + 0.45 * ridge)


def dark(u, v):
    r = math.hypot(u - 0.5, v - 0.5) * 2
    return mt.mix((4, 6, 5), (36, 40, 36), mt.smooth(0.5, 1.0, r))


def lid_tex(u, v):
    """Торец крышки: точёные кольца и шлак, налипший к краю."""
    groove = 0.5 + 0.5 * math.sin(v * math.pi * 60)
    c = mt.scale((168, 170, 174), 0.75 + 0.2 * groove)
    c = mt.weathered(c, u, v, 621, scratch=0.4)
    slag = mt.smooth(0.55, 0.75, mt.fbm(u, v, 622, base=6)) * mt.smooth(0.4, 0.9, v)
    return mt.mix(c, (92, 84, 74), 0.7 * slag)


def seam(u, v):
    return mt.scale((150, 152, 156), 0.8 + 0.2 * mt.fbm(u, v, 631, base=10))


PAINTERS = {"clinker": clinker, "metal": metal, "thread": thread, "dark": dark, "lid": lid_tex, "seam": seam}


def main(assets):
    mesh = tm.Mesh(atlas=ATLAS, tiles=TILES, tile=TILE)
    hull(mesh)
    lid(mesh)
    os.makedirs(f"{assets}/mesh", exist_ok=True)
    with open(f"{assets}/mesh/cylinder.json", "w") as f:
        json.dump(mesh.to_json(), f, separators=(",", ":"))
    pixels = [[(0, 0, 0, 0)] * ATLAS for _ in range(ATLAS)]
    mt.paint(pixels, TILES, PAINTERS, TILE)
    with open(f"{assets}/textures/entity/cylinder.png", "wb") as f:
        f.write(gun.png(pixels))
    print(f"cylinder: {mesh.count()} quads")


if __name__ == "__main__":
    main(sys.argv[1])
