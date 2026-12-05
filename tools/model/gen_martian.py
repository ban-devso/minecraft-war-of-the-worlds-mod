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
    # Туша: приплюснутый шар, к низу шире — тяжело осела на земле
    profile = []
    steps = 14
    for i in range(steps + 1):
        a = math.pi * i / steps
        r = BODY_R * math.sin(a) * (1.0 + 0.12 * math.cos(a) * -1)
        y = -BODY_R * 0.85 * math.cos(a)
        profile.append((max(0.0, r), y))
    tm.lathe(mesh, b, "skin", profile, center=(0.0, BODY_Y, 0.0), sides=28)
    for side in (1, -1):
        centre = (5.0 * side, BODY_Y + 4.0, -BODY_R * 0.88)
        tm.disc(mesh, b, "eye", centre, (0.25 * side, 0.15, -1.0), 3.6, dome=1.2, sides=18, rings=3)
    # Рот клином: заострённая верхняя губа
    tm.tube(mesh, b, "mouth", (0.0, BODY_Y - 1.0, -BODY_R * 0.8), (0.0, BODY_Y - 2.5, -BODY_R - 5.0), 3.0, 0.4,
            sides=8)
    tm.tube(mesh, b, "mouth", (0.0, BODY_Y - 3.5, -BODY_R * 0.8), (0.0, BODY_Y - 4.0, -BODY_R - 2.5), 2.2, 0.6,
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
    """Серо-бурая влажная кожа с жирным блеском."""
    c = mt.scale((118, 112, 104), 0.75 + 0.35 * mt.fbm(u, v, 401, base=6))
    wrinkle = mt.smooth(0.9, 0.98, abs(mt.fbm(u, v, 402, base=14) - 0.5) * 2)
    c = mt.mix(c, (70, 64, 58), 0.4 * (1 - wrinkle))
    sheen = mt.smooth(0.72, 0.85, mt.fbm(u, v, 403, base=10))
    return mt.mix(c, (210, 204, 196), 0.35 * sheen)


def eye(u, v):
    r = math.hypot(u - 0.5, v - 0.5) * 2
    c = mt.mix((10, 8, 8), (34, 26, 22), mt.smooth(0.3, 1.0, r))
    glint = math.exp(-(((u - 0.38) / 0.07) ** 2 + ((v - 0.35) / 0.07) ** 2))
    return mt.mix(c, (220, 220, 210), 0.6 * glint)


def mouth(u, v):
    return mt.scale((96, 70, 64), 0.7 + 0.4 * mt.fbm(u, v, 411, base=8))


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
