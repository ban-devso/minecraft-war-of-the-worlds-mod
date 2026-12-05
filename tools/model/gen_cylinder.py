#!/usr/bin/env python3
"""Марсианский цилиндр по роману: тусклый шлак снаружи, светлый металл и резьба у крышки.

Пиксели Blockbench (16 px = 1 блок), ось цилиндра вдоль Z, крышка на -Z.
Части: hull (корпус с обугленной коркой), lid (крышка с резьбой), hole (тёмное
нутро за крышкой). Длина и радиус повторены в CylinderEntity.
Запуск: python3 tools/model/gen_cylinder.py src/main/resources/assets/wotw
"""
import json
import math
import os
import sys

import gen_field_gun as gun
import mesh_textures as mt
import tripod_mesh as tm

ATLAS = 512
TILE = 128
TILES = {"clinker": (0, 0), "metal": (1, 0), "thread": (2, 0), "dark": (3, 0)}

RADIUS = 64.0
HALF_LENGTH = 96.0
LID_DEPTH = 6.0


def hull(mesh):
    b = "hull"
    z0, z1 = -HALF_LENGTH + LID_DEPTH, HALF_LENGTH
    # Корпус: торец с крышкой открыт (там нутро и крышка), задний торец скруглён
    profile = [(RADIUS - 3.0, 0.0), (RADIUS, 2.0)]
    steps = 12
    for i in range(1, steps):
        t = i / steps
        bump = 0.6 * math.sin(t * math.pi * 7)
        profile.append((RADIUS + bump, (z1 - z0) * t))
    profile += [(RADIUS, z1 - z0 - 6.0), (RADIUS - 6.0, z1 - z0 + 1.0), (RADIUS - 20.0, z1 - z0 + 4.0),
                (0.0, z1 - z0 + 5.0)]
    tm.lathe(mesh, b, "clinker", profile, center=(0.0, 0.0, z0), axis=(0, 0, 1), sides=48)
    # Светлый металл обода, где крышка входит в корпус
    rim = [(RADIUS - 3.0, 0.0), (RADIUS - 3.4, -1.0), (RADIUS - 8.0, -1.2), (RADIUS - 8.0, 0.0)]
    tm.lathe(mesh, b, "metal", rim, center=(0.0, 0.0, z0), axis=(0, 0, 1), sides=48)
    tm.disc(mesh, "hole", "dark", (0.0, 0.0, z0 + 10.0), (0, 0, -1), RADIUS - 8.0, sides=40, rings=3)
    inner = [(RADIUS - 8.0, 0.0), (RADIUS - 8.0, 10.0)]
    tm.lathe(mesh, "hole", "thread", inner, center=(0.0, 0.0, z0), axis=(0, 0, 1), sides=40)


def lid(mesh):
    b = "lid"
    z = -HALF_LENGTH + LID_DEPTH
    face = [(0.0, -2.0), (RADIUS - 12.0, -2.0), (RADIUS - 9.0, -1.0), (RADIUS - 8.5, 0.0), (RADIUS - 8.5, 6.0),
            (0.0, 6.0)]
    tm.lathe(mesh, b, "clinker", face, center=(0.0, 0.0, z - 2.0), axis=(0, 0, -1), sides=40)
    # Резьба: витки по боку крышки
    for k in range(4):
        tm.torus(mesh, b, "thread", (0.0, 0.0, z - 1.0 + k * 1.8), (0, 0, 1), RADIUS - 8.4, 0.5, sides=40,
                 ring_sides=5)


def clinker(u, v):
    """Тусклый пепельный шлак с трещинами, сквозь которые проступает металл."""
    base = (112, 104, 92)
    c = mt.scale(base, 0.7 + 0.4 * mt.fbm(u, v, 301, base=8))
    crack = mt.smooth(0.94, 0.99, abs(mt.fbm(u, v, 302, base=12) - 0.5) * 2)
    c = mt.mix(c, (40, 36, 32), 0.5 * (1 - crack))
    flake = mt.smooth(0.7, 0.8, mt.fbm(u, v, 303, base=16))
    return mt.mix(c, (178, 180, 184), 0.45 * flake)


def metal(u, v):
    c = mt.scale((196, 200, 206), 0.85 + 0.15 * mt.value_noise(u * 200, v * 6, 311, period_x=200))
    return mt.weathered(c, u, v, 312, scratch=0.3)


def thread(u, v):
    ridge = 0.5 + 0.5 * math.sin(v * math.pi * 16)
    return mt.scale((170, 174, 180), 0.6 + 0.4 * ridge)


def dark(u, v):
    r = math.hypot(u - 0.5, v - 0.5) * 2
    return mt.mix((6, 8, 6), (40, 44, 40), mt.smooth(0.5, 1.0, r))


PAINTERS = {"clinker": clinker, "metal": metal, "thread": thread, "dark": dark}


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
