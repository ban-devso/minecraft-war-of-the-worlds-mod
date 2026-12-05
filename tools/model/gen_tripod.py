"""Генератор модели триножника (geo.json, анимация, текстура).

Кинематика ног задаётся здесь и должна совпадать с TripodGeometry.java.
Координаты — пиксели Blockbench (16 px = 1 блок модели), модель 1:3.
Запуск: python3 tools/model/gen_tripod.py src/main/resources/assets/wotw
"""
import json
import math
import struct
import sys
import zlib

HIP_RADIUS = 12.0
HIP_HEIGHT = 112.0
THIGH = 72.0
SHIN = 96.0
ANKLE = 4.0
REST_FOOT_RADIUS = 42.0
LEG_YAWS = (0, 120, 240)
TENTACLES = 6
TENTACLE_SEGMENTS = 8
TENTACLE_SEG_LEN = 6.0

# Знак поворота куба вокруг X в Blockbench (проверено загрузкой в Blockbench)
ROT_X_SIGN = -1.0

TEX = 64
SWATCHES = {
    "hull": (196, 199, 204), "hull_dark": (128, 132, 138), "brass": (181, 137, 58),
    "brass_dark": (128, 94, 40), "steel": (92, 96, 104), "joint": (58, 60, 64),
    "lens": (70, 210, 100), "tentacle": (96, 88, 80), "cage": (66, 66, 70), "slit": (18, 18, 20),
}
SW_POS = {name: ((i % 8) * 8, (i // 8) * 8) for i, name in enumerate(SWATCHES)}


def r1(v):
    return round(v, 4)


def cube(origin, size, sw, rotation=None, pivot=None):
    u, v = SW_POS[sw]
    face = {"uv": [u, v], "uv_size": [8, 8]}
    c = {"origin": [r1(x) for x in origin], "size": [r1(x) for x in size],
         "uv": {f: dict(face) for f in ("north", "south", "east", "west", "up", "down")}}
    if rotation:
        c["rotation"] = [r1(x) for x in rotation]
        c["pivot"] = [r1(x) for x in pivot]
    return c


def centered(center, size, sw, **kw):
    return cube([center[i] - size[i] / 2 for i in range(3)], size, sw, **kw)


def octagon(cy, h, w, sw):
    """Восьмигранная призма из двух кубов, второй повёрнут на 45°."""
    return [centered([0, cy, 0], [w, h, w], sw),
            centered([0, cy, 0], [w, h, w], sw, rotation=[0, 45, 0], pivot=[0, cy, 0])]


def bone(name, pivot, parent=None, cubes=(), rotation=None):
    b = {"name": name, "pivot": [r1(x) for x in pivot]}
    if parent:
        b["parent"] = parent
    if rotation:
        b["rotation"] = rotation
    if cubes:
        b["cubes"] = list(cubes)
    return b


def rod_along(start, end, thickness, sw):
    """Брус от start до end в плоскости YZ (x = 0), повёрнутый вокруг X."""
    dy, dz = end[1] - start[1], end[2] - start[2]
    length = math.hypot(dy, dz)
    # Исходный брус направлен вдоль -Z; поворот Rx переводит (0,-1) в (sin, -cos)
    angle = math.degrees(math.atan2(dy / length, -dz / length)) * ROT_X_SIGN
    origin = [start[0] - thickness / 2, start[1] - thickness / 2, start[2] - length]
    return cube(origin, [thickness, thickness, length], sw,
                rotation=[angle, 0, 0], pivot=start)


def solve_knee():
    """Колено в покое: двузвенная IK в плоскости ноги, изгиб вверх-наружу."""
    hr, hy = HIP_RADIUS, HIP_HEIGHT
    fr, fy = REST_FOOT_RADIUS, ANKLE
    dr, dy = fr - hr, fy - hy
    d = math.hypot(dr, dy)
    a = (THIGH ** 2 - SHIN ** 2 + d ** 2) / (2 * d)
    h = math.sqrt(THIGH ** 2 - a ** 2)
    ur, uy = dr / d, dy / d
    nr, ny = -uy, ur
    if ny < 0:
        nr, ny = -nr, -ny
    return hr + a * ur + h * nr, hy + a * uy + h * ny


def leg_bones(i, yaw):
    kr, ky = solve_knee()
    p = f"leg_{i}"
    hip = [0, HIP_HEIGHT, -HIP_RADIUS]
    knee = [0, ky, -kr]
    ankle = [0, ANKLE, -REST_FOOT_RADIUS]
    return [
        bone(p, [0, HIP_HEIGHT, 0], "body", rotation=[0, yaw, 0]),
        bone(f"{p}_hip", hip, p, [centered(hip, [7, 7, 7], "joint"),
                                  rod_along(hip, knee, 5, "steel")]),
        bone(f"vent_{i}_hip", [0, hip[1] + 4, hip[2]], f"{p}_hip"),
        bone(f"{p}_knee", knee, f"{p}_hip", [centered(knee, [8, 8, 8], "joint"),
                                             centered([0, knee[1] + 5, knee[2]], [5, 3, 5], "brass_dark")]),
        bone(f"vent_{i}_knee", [0, knee[1] + 6, knee[2]], f"{p}_knee"),
        bone(f"{p}_shin", knee, f"{p}_knee", [rod_along(knee, ankle, 4, "steel")]),
        bone(f"{p}_foot", ankle, f"{p}_shin", [centered([0, ANKLE / 2, ankle[2]], [10, ANKLE, 10], "hull_dark"),
                                               centered([0, ANKLE + 1.5, ankle[2]], [6, 3, 6], "joint")]),
    ]


def tentacle_bones(i):
    angle = math.radians(30 + 360 / TENTACLES * i)
    x, z = 10 * math.sin(angle), -10 * math.cos(angle)
    top = 96.0
    bones = [bone(f"tentacle_{i}", [x, top, z], "body")]
    parent = f"tentacle_{i}"
    for s in range(TENTACLE_SEGMENTS):
        y = top - s * TENTACLE_SEG_LEN
        w = 2.4 - s * 0.15
        name = f"tentacle_{i}_seg_{s}"
        bones.append(bone(name, [x, y, z], parent,
                          [cube([x - w / 2, y - TENTACLE_SEG_LEN, z - w / 2], [w, TENTACLE_SEG_LEN, w], "tentacle")]))
        parent = name
    return bones


def build_geo():
    body_cubes = (octagon(116, 16, 36, "hull") + octagon(106, 4, 30, "hull_dark")
                  + octagon(101, 6, 22, "hull") + octagon(96, 4, 12, "hull_dark")
                  + octagon(125, 2, 38, "hull_dark"))
    hood_cubes = (octagon(131, 6, 32, "brass") + octagon(138, 8, 26, "brass")
                  + octagon(145, 6, 16, "brass_dark") + [centered([0, 149, 0], [6, 2, 6], "brass")]
                  + [centered([0, 136, -14.5], [16, 3, 2], "slit")])
    bones = [
        bone("root", [0, 0, 0]),
        bone("body", [0, HIP_HEIGHT, 0], "root", body_cubes),
        bone("hood", [0, 128, 0], "body", hood_cubes),
        bone("pilot_seat", [0, 134, 0], "hood"),
        bone("heatray_shoulder", [-10, 140, -10], "hood",
             [centered([-10, 141, -10], [4, 4, 4], "joint"), centered([-10, 146, -10], [3, 10, 3], "steel")]),
        bone("heatray_elbow", [-10, 151, -10], "heatray_shoulder",
             [centered([-10, 151, -10], [4, 4, 4], "joint"), centered([-10, 151, -18], [3, 3, 14], "steel")]),
        bone("heatray_camera", [-10, 151, -25], "heatray_elbow",
             [centered([-10, 151, -29], [8, 8, 10], "hull_dark"), centered([-10, 151, -34.5], [5, 5, 1], "lens")]),
        bone("muzzle", [-10, 151, -35], "heatray_camera"),
        bone("smoke_tube_l", [18, 112, -6], "body", [centered([18, 112, -12], [4, 4, 14], "steel")]),
        bone("smoke_muzzle_l", [18, 112, -19], "smoke_tube_l"),
        bone("smoke_tube_r", [-18, 112, -6], "body", [centered([-18, 112, -12], [4, 4, 14], "steel")]),
        bone("smoke_muzzle_r", [-18, 112, -19], "smoke_tube_r"),
        bone("cage", [0, 100, 18], "body",
             [centered([0, 99, 18], [2, 6, 2], "cage"), centered([0, 95, 22], [16, 1.5, 16], "cage"),
              centered([0, 81, 22], [16, 1.5, 16], "cage")]
             + [centered([cx, 88, 22 + cz], [1.5, 13, 1.5], "cage")
                for cx in (-7.25, 7.25) for cz in (-7.25, 7.25)]),
    ]
    for s, (sx, sz) in enumerate(((-3.5, 18.5), (3.5, 18.5), (-3.5, 25.5), (3.5, 25.5))):
        bones.append(bone(f"seat_{s}", [sx, 82, sz], "cage"))
    for i in range(TENTACLES):
        bones += tentacle_bones(i)
    for i, yaw in enumerate(LEG_YAWS):
        bones += leg_bones(i, yaw)
    return {"format_version": "1.12.0", "minecraft:geometry": [{
        "description": {"identifier": "geometry.tripod", "texture_width": TEX, "texture_height": TEX,
                        "visible_bounds_width": 24, "visible_bounds_height": 12,
                        "visible_bounds_offset": [0, 5, 0]},
        "bones": bones}]}


def build_animation():
    tentacle = {}
    for i in range(TENTACLES):
        for s in range(TENTACLE_SEGMENTS):
            phase = i * 60 + s * 25
            amp = 2 + s * 0.6
            tentacle[f"tentacle_{i}_seg_{s}"] = {"rotation": [
                f"math.sin(query.anim_time * 70 + {phase}) * {amp:.1f}", 0,
                f"math.cos(query.anim_time * 55 + {phase}) * {amp:.1f}"]}
    return {"format_version": "1.8.0", "animations": {
        "animation.tripod.idle": {"loop": True, "animation_length": 8, "bones": tentacle}}}


def build_texture():
    rows = []
    for y in range(TEX):
        row = bytearray([0])
        for x in range(TEX):
            color = (0, 0, 0, 0)
            for name, (u, v) in SW_POS.items():
                if u <= x < u + 8 and v <= y < v + 8:
                    r, g, b = SWATCHES[name]
                    shade = -10 if (x * 3 + y * 5) % 7 == 0 else 0
                    color = (max(r + shade, 0), max(g + shade, 0), max(b + shade, 0), 255)
            row += bytes(color)
        rows.append(bytes(row))

    def chunk(tag, data):
        return struct.pack(">I", len(data)) + tag + data + struct.pack(">I", zlib.crc32(tag + data) & 0xFFFFFFFF)

    return (b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", struct.pack(">IIBBBBB", TEX, TEX, 8, 6, 0, 0, 0))
            + chunk(b"IDAT", zlib.compress(b"".join(rows), 9)) + chunk(b"IEND", b""))


def main(assets):
    with open(f"{assets}/geo/entity/tripod.geo.json", "w") as f:
        json.dump(build_geo(), f, indent=1)
    with open(f"{assets}/animations/entity/tripod.animation.json", "w") as f:
        json.dump(build_animation(), f, indent=1)
    with open(f"{assets}/textures/entity/tripod.png", "wb") as f:
        f.write(build_texture())
    kr, ky = solve_knee()
    print(f"rest knee: r={kr:.3f} y={ky:.3f}")


if __name__ == "__main__":
    main(sys.argv[1])
