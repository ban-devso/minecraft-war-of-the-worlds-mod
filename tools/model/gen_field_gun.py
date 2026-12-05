#!/usr/bin/env python3
"""Полевая пушка британской артиллерии 1890-х (как у Уэллса): сетка и текстура.

Пиксели Blockbench (16 px = 1 блок), масштаб 1:1, ствол смотрит на север (-Z).
Части: carriage (лафет и колёса, поворачивается с пушкой) и barrel (ствол,
наклоняется вокруг цапф). Константы цапф и ствола повторены в FieldGunEntity.
Запуск: python3 tools/model/gen_field_gun.py src/main/resources/assets/wotw
"""
import json
import math
import os
import struct
import sys
import zlib

import mesh_textures as mt
import tripod_mesh as tm

ATLAS = 512
TILE = 128
TILES = {"wood": (0, 0), "paint": (1, 0), "barrel": (2, 0), "iron": (3, 0), "tyre": (0, 1), "bore": (1, 1)}

WHEEL_R = 12.0
WHEEL_X = 13.0
TRUNNION = (0.0, 14.0, 0.0)
BREECH_Z = 9.0
MUZZLE_Z = -28.0
TRAIL_END = (0.0, 1.0, 40.0)


def wheel(mesh, side):
    b = "carriage"
    x = WHEEL_X * side
    axis = (1, 0, 0)
    centre = (x, WHEEL_R, 0.0)
    # Обод с железной шиной и ступица
    tm.torus(mesh, b, "tyre", centre, axis, WHEEL_R - 0.6, 0.75, sides=32, ring_sides=8)
    tm.torus(mesh, b, "wood", centre, axis, WHEEL_R - 1.9, 0.75, sides=32, ring_sides=6)
    hub = [(0.0, -2.2), (1.4, -2.2), (1.9, -1.4), (2.0, 1.4), (1.4, 2.2), (0.0, 2.2)]
    tm.lathe(mesh, b, "iron", hub, center=centre, axis=axis, sides=16)
    for k in range(12):
        a = 2 * math.pi * k / 12
        tip = (x, WHEEL_R + (WHEEL_R - 2.2) * math.sin(a), (WHEEL_R - 2.2) * math.cos(a))
        root = (x, WHEEL_R + 1.8 * math.sin(a), 1.8 * math.cos(a))
        tm.tube(mesh, b, "wood", root, tip, 0.55, 0.45, sides=6, caps=False)


def carriage(mesh):
    b = "carriage"
    wheel(mesh, 1)
    wheel(mesh, -1)
    tm.tube(mesh, b, "iron", (-WHEEL_X - 2.4, WHEEL_R, 0), (WHEEL_X + 2.4, WHEEL_R, 0), 1.1, sides=12)
    # Щёки лафета: от цапф назад к хоботу, сходятся к сошнику
    for side in (1, -1):
        top = (4.2 * side, TRUNNION[1], 0.0)
        mid = (3.4 * side, 9.0, 16.0)
        end = (1.6 * side, 2.2, TRAIL_END[2] - 1.0)
        tm.tube(mesh, b, "paint", (4.2 * side, WHEEL_R - 1.0, 2.0), top, 1.2, 1.0, sides=8)
        tm.tube(mesh, b, "paint", top, mid, 1.1, 0.95, sides=8)
        tm.tube(mesh, b, "paint", mid, end, 0.95, 0.8, sides=8)
        tm.sphere(mesh, b, "iron", top, 1.3, sides=10, rings=5)
        # Сиденья расчёта на оси
        tm.box(mesh, b, "wood", (8.0 * side, WHEEL_R + 1.8, 0.5), (3.2, 0.6, 3.0))
        tm.tube(mesh, b, "iron", (8.0 * side, WHEEL_R + 1.1, 0.5), (8.0 * side, WHEEL_R + 1.5, 0.5), 0.6,
                sides=6)
    for z, y in ((9.0, 10.5), (22.0, 7.2), (33.0, 3.8)):
        tm.tube(mesh, b, "paint", (-3.4, y, z), (3.4, y, z), 0.55, sides=6)
    # Сошник и рым на конце хобота
    tm.box(mesh, b, "iron", (0.0, 1.4, TRAIL_END[2]), (4.6, 2.8, 1.2))
    tm.box(mesh, b, "iron", (0.0, 0.0, TRAIL_END[2] + 0.4), (5.0, 1.6, 0.6))
    tm.torus(mesh, b, "iron", (0.0, 3.6, TRAIL_END[2] - 0.6), (0, 0, 1), 1.0, 0.25, sides=12, ring_sides=5)
    # Подъёмный винт под казёнником
    tm.tube(mesh, b, "iron", (0.0, 5.0, 8.0), (0.0, 11.5, 8.0), 0.45, sides=8)
    tm.torus(mesh, b, "iron", (0.0, 7.0, 8.0), (0, 1, 0), 1.6, 0.25, sides=12, ring_sides=5)


def barrel(mesh):
    b = "barrel"
    axis = (0, 0, -1)
    start = (0.0, TRUNNION[1], BREECH_Z)
    length = BREECH_Z - MUZZLE_Z
    # Профиль ствола: казённая часть толще, кольца-скрепления, утолщение у дула
    profile = [(0.0, 0.0), (2.6, 0.0), (3.1, 0.5), (3.2, 4.0), (3.3, 4.6), (3.3, 6.2), (3.0, 6.6),
               (2.8, 12.0), (2.95, 12.4), (2.95, 13.4), (2.6, 13.8), (2.3, 26.0), (2.2, 33.5),
               (2.5, 34.6), (2.6, 36.0), (2.4, 36.6), (1.4, length), (1.2, length - 0.2)]
    tm.lathe(mesh, b, "barrel", profile, center=start, axis=axis, sides=24)
    tm.disc(mesh, b, "bore", (0.0, TRUNNION[1], MUZZLE_Z - 0.01), axis, 1.3, sides=16, rings=2)
    for side in (1, -1):
        tm.tube(mesh, b, "iron", (0.0, TRUNNION[1], 0.0), (4.3 * side, TRUNNION[1], 0.0), 1.2, sides=10)
    # Казённик с рукоятью затвора
    tm.lathe(mesh, b, "iron", [(0.0, 0.0), (2.3, 0.0), (2.5, 0.6), (2.5, 1.8), (0.0, 1.9)],
             center=(0.0, TRUNNION[1], BREECH_Z + 1.8), axis=(0, 0, -1), sides=20)
    tm.tube(mesh, b, "iron", (0.0, TRUNNION[1], BREECH_Z + 1.0), (2.8, TRUNNION[1] - 1.0, BREECH_Z + 1.6),
            0.35, sides=6)
    # Прицел на стволе
    tm.box(mesh, b, "iron", (1.9, TRUNNION[1] + 3.0, 4.0), (0.5, 1.6, 0.5))


# ---------- материалы ----------

def wood(u, v):
    grain = 0.5 + 0.5 * math.sin(v * 60 + 6 * mt.fbm(u, v, 201, base=4))
    c = mt.scale((128, 88, 52), 0.78 + 0.18 * grain + 0.1 * mt.fbm(u, v, 202, base=12))
    return mt.weathered(c, u, v, 203, scratch=0.25, blotch=0.3)


def paint(u, v):
    """Тёмно-серая армейская краска со сколами до металла."""
    c = mt.scale((86, 92, 88), 0.85 + 0.2 * mt.fbm(u, v, 211, base=6))
    chip = mt.smooth(0.72, 0.78, mt.fbm(u, v, 212, base=14))
    c = mt.mix(c, (128, 130, 134), chip)
    return mt.weathered(c, u, v, 213, scratch=0.4)


def barrel_steel(u, v):
    base = (70, 72, 78)
    c = mt.scale(base, 0.85 + 0.2 * mt.value_noise(u * 160, v * 6, 221, period_x=160))
    c = mt.scale(c, 0.9 + 0.15 * mt.fbm(u, v, 222, base=5))
    soot = mt.smooth(0.85, 1.0, v)
    c = mt.mix(c, (20, 20, 22), 0.6 * soot)
    return mt.weathered(c, u, v, 223, scratch=0.5)


def tyre(u, v):
    return mt.weathered(mt.scale((58, 58, 60), 0.85 + 0.3 * mt.fbm(u, v, 231, base=10)), u, v, 232, scratch=0.6)


def bore(u, v):
    r = math.hypot(u - 0.5, v - 0.5) * 2
    return mt.mix((8, 8, 9), (40, 40, 42), mt.smooth(0.6, 1.0, r))


PAINTERS = {"wood": wood, "paint": paint, "barrel": barrel_steel, "iron": mt.iron, "tyre": tyre, "bore": bore}


def png(pixels):
    size = len(pixels)
    rows = [bytes([0]) + b"".join(bytes(p) for p in row) for row in pixels]

    def chunk(tag, data):
        return struct.pack(">I", len(data)) + tag + data + struct.pack(">I", zlib.crc32(tag + data) & 0xFFFFFFFF)

    return (b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", struct.pack(">IIBBBBB", size, size, 8, 6, 0, 0, 0))
            + chunk(b"IDAT", zlib.compress(b"".join(rows), 9)) + chunk(b"IEND", b""))


def main(assets):
    mesh = tm.Mesh(atlas=ATLAS, tiles=TILES, tile=TILE)
    carriage(mesh)
    barrel(mesh)
    os.makedirs(f"{assets}/mesh", exist_ok=True)
    with open(f"{assets}/mesh/field_gun.json", "w") as f:
        json.dump(mesh.to_json(), f, separators=(",", ":"))
    pixels = [[(0, 0, 0, 0)] * ATLAS for _ in range(ATLAS)]
    mt.paint(pixels, TILES, PAINTERS, TILE)
    with open(f"{assets}/textures/entity/field_gun.png", "wb") as f:
        f.write(png(pixels))
    print(f"field gun: {mesh.count()} quads")


if __name__ == "__main__":
    main(sys.argv[1])
