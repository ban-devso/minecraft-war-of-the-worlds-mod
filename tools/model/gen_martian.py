#!/usr/bin/env python3
"""Марсианин по роману: «большое сероватое округлое тело, величиной, пожалуй,
с медведя», лоснящееся, как мокрая кожа; два больших тёмных глаза; рот клином
с заострённой верхней губой, дрожащий и слюнявый; шестнадцать тонких хлыстов
двумя пучками по восемь у рта.

Пиксели Blockbench (16 px = 1 блок), морда на север (-Z). Части: body (туша, глаза,
рот, слюна), tentacles_l / tentacles_r (пучки — рендерер покачивает их).
Туша — рельефная поверхность (бугры, складки, поры) с запечённым затенением.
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

ATLAS = 512
TILE = 256
TILES = {"skin": (0, 0), "eye": (1, 0), "mouth": (0, 1), "whip": (1, 1)}
BODY_R = 13.0
BODY_Y = 11.0
ROWS = 44
COLS = 72


def relief(theta, t):
    """Выдавливание кожи в px: крупные бугры, складки у рта, мелкая зернистость."""
    u = theta / (2 * math.pi)
    lumps = 1.6 * (mt.fbm(u, t, 501, base=3) - 0.5)
    pores = 0.35 * (mt.fbm(u, t * 2.0, 502, base=14) - 0.5)
    # Морщины вокруг рта: спереди-снизу, поперёк
    front = max(0.0, math.cos(theta))
    mouth_zone = front ** 3 * mt.smooth(0.15, 0.45, t) * mt.smooth(0.75, 0.45, t)
    wrinkle = 0.7 * mouth_zone * math.sin(t * 70.0 + 4.0 * mt.fbm(u, t, 503, base=6))
    return lumps + pores + wrinkle


def body_point(theta, t):
    """Туша: обвисший мешок, тяжелее спереди-снизу, дно лежит на земле."""
    a = math.pi * t
    sag = 1.0 + 0.30 * max(0.0, -math.cos(a))
    front = 1.0 + 0.10 * max(0.0, math.cos(theta)) * math.sin(a)
    r = BODY_R * math.sin(a) * sag * front
    y = BODY_Y - BODY_R * 0.78 * math.cos(a)
    if t < 0.08:
        y = max(y, 0.6)
    d = relief(theta, t) * math.sin(a)
    r += d
    return (r * math.sin(theta), y + 0.3 * d, -r * math.cos(theta))


def body(mesh):
    def position(i, j):
        return body_point(2 * math.pi * j / COLS, i / (ROWS - 1))

    def shade(i, j, p):
        t = i / (ROWS - 1)
        theta = 2 * math.pi * j / COLS
        crevice = mt.smooth(-0.9, 0.9, relief(theta, t))
        ground = 0.55 + 0.45 * mt.smooth(0.05, 0.35, t)
        return max(0.25, min(1.0, (0.55 + 0.45 * crevice) * ground))

    tm.surface(mesh, "body", "skin", ROWS, COLS, position, shade=shade)


def eyes(mesh):
    for side in (1, -1):
        theta = side * 0.42
        t = 0.66
        base = body_point(theta, t)
        out = tm.norm((math.sin(theta), 0.15, -math.cos(theta)))
        centre = tm.add(base, tm.mul(out, 0.8))
        tm.sphere(mesh, "body", "eye", centre, 2.7, sides=20, rings=12)
        # Набрякшие веки: толстая складка кожи вокруг глаза, верхнее тяжелее
        tm.torus(mesh, "body", "skin", tm.add(centre, tm.mul(out, -0.3)), out, 2.8, 1.0, sides=24, ring_sides=8)
        brow = tm.add(centre, (0.0, 2.6, 0.0))
        tm.tube(mesh, "body", "skin", tm.add(brow, (-3.4 * side, 0.6, 1.2)), tm.add(brow, (2.6 * side, 0.0, -0.4)),
                1.6, 1.1, sides=12, bulge=0.4)


def mouth(mesh):
    tip_y = BODY_Y - 4.0
    front_z = -BODY_R * 1.08
    # Верхняя губа клином: заострённая, нависает
    tm.tube(mesh, "body", "mouth", (0.0, tip_y + 2.5, front_z + 4.0), (0.0, tip_y - 0.5, front_z - 4.5), 3.0, 0.35,
            sides=14, bulge=0.6)
    # Нижняя губа: отвисшая, короче
    tm.tube(mesh, "body", "mouth", (0.0, tip_y - 1.5, front_z + 4.0), (0.0, tip_y - 3.2, front_z - 1.8), 2.3, 0.9,
            sides=12, bulge=0.5)
    # Слюна: тонкие нити, свисающие с губ
    rng = random.Random(1898)
    for k in range(3):
        x = rng.uniform(-1.2, 1.2)
        prev = (x, tip_y - 2.0, front_z - 1.0 - rng.uniform(0.0, 1.5))
        length = rng.uniform(3.0, 6.0)
        for s in range(1, 5):
            t = s / 4
            p = (x + 0.3 * math.sin(t * 5 + k), prev[1] - length / 4, prev[2] + 0.1)
            tm.tube(mesh, "body", "mouth", prev, p, 0.18 * (1.0 - 0.5 * t) + 0.05, 0.15 * (1.0 - 0.5 * t) + 0.05,
                    sides=5, caps=s == 4)
            prev = p


def tentacles(mesh):
    rng = random.Random(1898)
    segments = 10
    for side, name in ((1, "tentacles_l"), (-1, "tentacles_r")):
        root = (3.6 * side, BODY_Y - 4.5, -BODY_R * 0.98)
        for k in range(8):
            spread = side * (0.15 + 0.17 * k)
            length = rng.uniform(16.0, 26.0)
            curl = rng.uniform(1.5, 3.0)
            r0 = 0.75 - 0.03 * k
            prev = (root[0] + rng.uniform(-0.6, 0.6), root[1] + rng.uniform(-0.6, 0.6), root[2])
            for s in range(1, segments + 1):
                t = s / segments
                # Свисает, уходит вбок-вперёд, кончик завивается
                drop = length * t * 0.85
                p = (root[0] + math.sin(spread) * length * t * 0.75 + 1.2 * math.sin(t * curl * math.pi) * side,
                     max(0.5, root[1] - drop + 1.5 * t * t * math.sin(k)),
                     root[2] - length * t * 0.28 - 1.5 * math.sin(t * curl * 2.0))
                r = r0 * (1.0 - 0.82 * t) + 0.08
                tm.tube(mesh, name, "whip", prev, p, r + 0.06, r, sides=7, caps=s == segments)
                prev = p


# ---------- текстуры ----------

def skin(u, v):
    """Серо-бурая влажная кожа: пятна, вены, поры и жирный блеск."""
    base = mt.scale((96, 88, 80), 0.68 + 0.42 * mt.fbm(u, v, 401, base=5))
    mottle = mt.smooth(0.55, 0.8, mt.fbm(u, v, 405, base=9))
    c = mt.mix(base, (74, 58, 54), 0.45 * mottle)
    vein = mt.smooth(0.94, 0.995, abs(mt.fbm(u, v, 404, base=7) - 0.5) * 2)
    c = mt.mix(c, (88, 46, 54), 0.5 * (1 - vein))
    pore = mt.smooth(0.82, 0.9, mt.value_noise(u * 90, v * 90, 406, period_x=90))
    c = mt.scale(c, 1.0 - 0.25 * pore)
    sheen = mt.smooth(0.74, 0.86, mt.fbm(u, v, 403, base=22))
    return mt.mix(c, (214, 210, 200), 0.42 * sheen)


def eye(u, v):
    """Влажное тёмное глазное яблоко с полосой отражённого неба."""
    c = mt.mix((8, 6, 6), (26, 18, 16), mt.smooth(0.2, 0.9, v))
    band = math.exp(-((v - 0.3) / 0.05) ** 2) * (0.6 + 0.4 * math.sin(u * math.pi * 2))
    return mt.mix(c, (190, 196, 196), 0.55 * max(0.0, band))


def mouth_tex(u, v):
    c = mt.scale((92, 54, 52), 0.65 + 0.4 * mt.fbm(u, v, 411, base=8))
    wet = mt.smooth(0.7, 0.85, mt.fbm(u, v, 412, base=16))
    return mt.mix(c, (200, 180, 172), 0.4 * wet)


def whip(u, v):
    rings = 0.5 + 0.5 * math.sin(v * math.pi * 34)
    c = mt.scale((98, 88, 80), 0.62 + 0.3 * rings + 0.12 * mt.fbm(u, v, 421, base=6))
    sheen = mt.smooth(0.7, 0.85, mt.fbm(u, v, 422, base=12))
    return mt.mix(c, (200, 194, 186), 0.3 * sheen)


PAINTERS = {"skin": skin, "eye": eye, "mouth": mouth_tex, "whip": whip}


def main(assets):
    mesh = tm.Mesh(atlas=ATLAS, tiles=TILES, tile=TILE)
    body(mesh)
    eyes(mesh)
    mouth(mesh)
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
