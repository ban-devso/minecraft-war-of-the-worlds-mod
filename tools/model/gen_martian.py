#!/usr/bin/env python3
"""Марсианин по роману: серая округлая туша размером с медведя, лоснящаяся как
мокрая кожа, два больших тёмных глаза, рот клином с заострённой верхней губой и
шестнадцать хлыстовых щупалец двумя пучками по восемь у рта.

Пиксели Blockbench (16 px = 1 блок), морда на север (-Z). Части: body (туша, глаза,
рот), tentacles_l / tentacles_r (пучки — рендерер покачивает их).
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

ATLAS = 256
TILE = 128
TILES = {"skin": (0, 0), "eye": (1, 0), "mouth": (0, 1), "whip": (1, 1)}
BODY_R = 13.0
BODY_Y = 12.0


def body(mesh):
    b = "body"
    # Туша: бугристая, обвисшая к земле, без шеи — лоснящийся мешок
    profile = []
    steps = 18
    for i in range(steps + 1):
        a = math.pi * i / steps
        sag = 1.0 + 0.28 * max(0.0, -math.cos(a))
        lump = 1.0 + 0.06 * math.sin(a * 5.0) + 0.04 * math.sin(a * 11.0)
        r = BODY_R * math.sin(a) * sag * lump
        y = -BODY_R * 0.8 * math.cos(a)
        profile.append((max(0.0, r), y))
    tm.lathe(mesh, b, "skin", profile, center=(0.0, BODY_Y, 0.0), sides=32)
    for side in (1, -1):
        centre = (5.2 * side, BODY_Y + 3.0, -BODY_R * 0.93)
        tm.disc(mesh, b, "eye", centre, (0.3 * side, 0.1, -1.0), 2.6, dome=0.3, sides=16, rings=3)
        # Тяжёлая надбровная складка нависает над глазом
        tm.tube(mesh, b, "skin", (centre[0] - 3.2 * side, centre[1] + 2.6, centre[2] + 1.2),
                (centre[0] + 2.4 * side, centre[1] + 2.0, centre[2] + 0.6), 1.5, 1.1, sides=10)
    # Рот клином: заострённая верхняя губа, нижняя отвисла
    tm.tube(mesh, b, "mouth", (0.0, BODY_Y - 2.0, -BODY_R * 0.85), (0.0, BODY_Y - 4.5, -BODY_R - 4.0), 2.6, 0.3,
            sides=8)
    tm.tube(mesh, b, "mouth", (0.0, BODY_Y - 4.5, -BODY_R * 0.85), (0.0, BODY_Y - 6.0, -BODY_R - 1.5), 2.0, 0.8,
            sides=8)


def tentacles(mesh):
    rng = random.Random(1898)
    for side, name in ((1, "tentacles_l"), (-1, "tentacles_r")):
        root = (3.0 * side, BODY_Y - 3.0, -BODY_R * 0.75)
        for k in range(8):
            angle = side * (0.2 + 0.18 * k)
            length = rng.uniform(14.0, 22.0)
            prev = root
            segs = 4
            for s in range(1, segs + 1):
                t = s / segs
                p = (root[0] + math.sin(angle) * length * t * 0.8,
                     root[1] - length * t * (0.8 + 0.2 * t) + 2.0 * math.sin(k + t * 3),
                     root[2] - length * t * 0.35 + rng.uniform(-1.0, 1.0))
                p = (p[0], max(0.6, p[1]), p[2])
                r = 0.55 * (1.0 - 0.6 * t)
                tm.tube(mesh, name, "whip", prev, p, r + 0.1, r, sides=5, caps=s == segs)
                prev = p


def skin(u, v):
    """Тёмная серо-бурая влажная кожа: морщины, бугры и жирный блеск."""
    c = mt.scale((88, 80, 72), 0.7 + 0.4 * mt.fbm(u, v, 401, base=6))
    wrinkle = mt.smooth(0.88, 0.98, abs(mt.fbm(u, v, 402, base=14) - 0.5) * 2)
    c = mt.mix(c, (38, 32, 28), 0.55 * (1 - wrinkle))
    vein = mt.smooth(0.93, 0.99, abs(mt.fbm(u, v, 404, base=9) - 0.5) * 2)
    c = mt.mix(c, (70, 40, 44), 0.35 * (1 - vein))
    sheen = mt.smooth(0.75, 0.86, mt.fbm(u, v, 403, base=18))
    return mt.mix(c, (190, 186, 176), 0.4 * sheen)


def eye(u, v):
    r = math.hypot(u - 0.5, v - 0.5) * 2
    return mt.mix((6, 4, 4), (30, 18, 14), mt.smooth(0.5, 1.0, r))


def mouth(u, v):
    return mt.scale((70, 44, 42), 0.7 + 0.4 * mt.fbm(u, v, 411, base=8))


def whip(u, v):
    rings = 0.5 + 0.5 * math.sin(v * math.pi * 20)
    return mt.scale((104, 96, 88), 0.7 + 0.3 * rings)


PAINTERS = {"skin": skin, "eye": eye, "mouth": mouth, "whip": whip}


def main(assets):
    mesh = tm.Mesh(atlas=ATLAS, tiles=TILES, tile=TILE)
    body(mesh)
    tentacles(mesh)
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
