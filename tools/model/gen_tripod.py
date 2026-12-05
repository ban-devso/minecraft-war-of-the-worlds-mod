"""Генератор модели триножника по иллюстрациям Корреа (1906).

Кинематика ног задаётся здесь и должна совпадать с TripodGeometry.java.
Координаты — пиксели Blockbench (16 px = 1 блок модели), модель 1:3.
Запуск: python3 tools/model/gen_tripod.py src/main/resources/assets/wotw
"""
import json
import math
import random
import struct
import sys
import zlib

HIP_RADIUS = 14.0
HIP_HEIGHT = 120.0
THIGH = 72.0
SHIN = 72.0
ANKLE = 4.0
REST_FOOT_RADIUS = 60.0
LEG_YAWS = (0, 120, 240)
LEG_THICKNESS = 3.0
TENTACLES = 6
TENTACLE_SEGMENTS = 8
TENTACLE_SEG_LEN = 6.0
WIRES = 28

# Знаки поворота куба вокруг X и Y в Blockbench (проверено загрузкой в Blockbench)
ROT_X_SIGN = -1.0
ROT_Y_SIGN = 1.0
ARM_SEGMENTS = 10
ARM_SEG_LEN = 4.5

TEX = 64
SWATCHES = {
    "hull": (196, 199, 204), "hull_dark": (112, 116, 122), "brass": (176, 132, 56),
    "brass_dark": (120, 88, 38), "steel": (74, 78, 86), "joint": (48, 50, 54),
    "lens": (70, 210, 100), "tentacle": (82, 76, 70), "cage": (66, 66, 70), "slit": (16, 16, 18),
    "eye": (236, 232, 218), "wire": (40, 38, 36),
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


OCTAGON_FACE = math.tan(math.radians(22.5))


def octagon(y0, y1, w, sw):
    """Правильная восьмигранная призма шириной w между гранями.

    Собрана из четырёх полос «грань — противоположная грань»: две по осям
    и две под 45°. Два квадрата дали бы восьмиконечную звезду.
    """
    cy, h = (y0 + y1) / 2, y1 - y0
    narrow = w * OCTAGON_FACE
    center = [0, cy, 0]
    return [centered(center, [w, h, narrow], sw),
            centered(center, [narrow, h, w], sw),
            centered(center, [w, h, narrow], sw, rotation=[0, 45, 0], pivot=center),
            centered(center, [narrow, h, w], sw, rotation=[0, 45, 0], pivot=center)]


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
    angle = math.degrees(math.atan2(dy / length, -dz / length)) * ROT_X_SIGN
    origin = [start[0] - thickness / 2, start[1] - thickness / 2, start[2] - length]
    return cube(origin, [thickness, thickness, length], sw,
                rotation=[angle, 0, 0], pivot=start)


def ring(center, outer, height, sw):
    """Кольцо-бандаж сустава: два креста, читается как муфта на тонкой ноге."""
    return [centered(center, [outer, height, outer], sw),
            centered(center, [outer, height, outer], sw, rotation=[0, 45, 0], pivot=center)]


def solve_knee():
    """Колено в покое: двузвенная IK в плоскости ноги, изгиб наружу и вверх."""
    hr, hy = HIP_RADIUS, HIP_HEIGHT
    fr, fy = REST_FOOT_RADIUS, ANKLE
    dr, dy = fr - hr, fy - hy
    d = math.hypot(dr, dy)
    a = (THIGH ** 2 - SHIN ** 2 + d ** 2) / (2 * d)
    h = math.sqrt(THIGH ** 2 - a ** 2)
    ur, uy = dr / d, dy / d
    nr, ny = -uy, ur
    if nr < 0:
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
        bone(f"{p}_hip", hip, p, [centered(hip, [5, 5, 5], "joint"),
                                  rod_along(hip, knee, LEG_THICKNESS, "steel")]),
        bone(f"vent_{i}_hip", [0, hip[1] + 3, hip[2]], f"{p}_hip"),
        bone(f"{p}_knee", knee, f"{p}_hip", ring(knee, 5, 4, "joint")
             + ring([0, knee[1] - 3.5, knee[2]], 4, 1.5, "brass_dark")),
        bone(f"vent_{i}_knee", [0, knee[1] + 3, knee[2]], f"{p}_knee"),
        bone(f"{p}_shin", knee, f"{p}_knee", [rod_along(knee, ankle, LEG_THICKNESS, "steel")]),
        bone(f"{p}_foot", ankle, f"{p}_shin", ring([0, ANKLE + 2, ankle[2]], 4, 2, "joint")
             + [centered([0, 2.5, ankle[2]], [6, 5, 6], "hull_dark"),
                centered([0, 2.5, ankle[2]], [7, 3, 7], "hull_dark")]),
    ]


def tentacle_bones(i):
    """Толстые сегментные щупальца у воротника, как «змеи» на иллюстрациях."""
    angle = math.radians(60 * i + 30)
    x, z = 13 * math.sin(angle), -13 * math.cos(angle)
    top = 116.0
    bones = [bone(f"tentacle_{i}", [x, top, z], "body")]
    parent = f"tentacle_{i}"
    for s in range(TENTACLE_SEGMENTS):
        y = top - s * TENTACLE_SEG_LEN
        w = 2.8 - s * 0.18
        name = f"tentacle_{i}_seg_{s}"
        bones.append(bone(name, [x, y, z], parent,
                          [cube([x - w / 2, y - TENTACLE_SEG_LEN - 0.3, z - w / 2],
                                [w, TENTACLE_SEG_LEN + 0.3, w], "tentacle")]))
        parent = name
    return bones


def wire_cubes():
    """Пучок тонких свисающих щупалец-проводов под корпусом."""
    rng = random.Random(1906)
    cubes = []
    for _ in range(WIRES):
        angle = rng.uniform(0, 2 * math.pi)
        radius = rng.uniform(4, 12)
        x, z = radius * math.sin(angle), -radius * math.cos(angle)
        top = rng.uniform(100, 112)
        length = rng.uniform(26, 60)
        tilt = [rng.uniform(-14, 14), 0, rng.uniform(-14, 14)]
        cubes.append(cube([x - 0.3, top - length, z - 0.3], [0.6, length, 0.6], "wire",
                          rotation=tilt, pivot=[x, top, z]))
    return cubes


def eye(side):
    """Глаз-иллюминатор на передне-боковой грани барабана; side = +1 слева, -1 справа."""
    angle = 45.0 * side
    rad = math.radians(angle)
    dx, dz = math.sin(rad), -math.cos(rad)
    rot = [0, -angle * ROT_Y_SIGN, 0]
    disk = [dx * 14.4, 131, dz * 14.4]
    pupil = [dx * 15.0 - dz * 1.2 * side, 130.5, dz * 15.0 + dx * 1.2 * side]
    return [centered(disk, [9, 9, 1], "eye", rotation=rot, pivot=disk),
            centered(pupil, [3.5, 3.5, 0.6], "slit", rotation=rot, pivot=pupil)]


SHOULDER = (15.0, 130.0, 3.0)
HEATRAY_SEGMENTS = 8
HEATRAY_SEG_LEN = 4.0
HEATRAY_CURL = -10.0
LEFT_DROOP = (14, 14, 14, 14, 14, -16, -16, -16, -16, -16)


def tentacle_chain(root, prefix, side, count, length, rotations, parent="hood"):
    """Сегментное щупальце от плеча на боковой грани барабана.

    side = +1 — левая сторона (+X в Blockbench), -1 — правая. Изгиб в покое
    задаётся поворотами костей, анимация добавляет к нему волну.
    Возвращает кости и точку конца прямой цепочки.
    """
    x0, y, z = SHOULDER[0] * side, SHOULDER[1], SHOULDER[2]
    bones = [bone(root, [x0, y, z], parent, [centered([x0, y, z], [4.5, 4.5, 4.5], "joint")])]
    chain_parent = root
    x = x0 + 2.0 * side
    for s in range(count):
        w = 3.2 - s * (1.4 / count)
        name = f"{prefix}{s}"
        start = x if side > 0 else x - length
        ring_x = x if side > 0 else x - 1
        bones.append(bone(name, [x, y, z], chain_parent, [
            cube([start, y - w / 2, z - w / 2], [length, w, w], "tentacle"),
            cube([ring_x, y - w / 2 - 0.35, z - w / 2 - 0.35], [1, w + 0.7, w + 0.7], "joint")],
            rotation=rotations[s]))
        chain_parent = name
        x += length * side
    return bones, chain_parent, [x, y, z]


def arm_bones():
    """Левая рука: свисающее S-образное щупальце."""
    rotations = [[0, 0, d] for d in LEFT_DROOP]
    bones, _, _ = tentacle_chain("arm_l", "arm_l_seg_", 1, ARM_SEGMENTS, ARM_SEG_LEN, rotations)
    return bones


def heatray_bones():
    """Правая рука: такое же щупальце, загибается вперёд и держит генератор луча."""
    rotations = [[0, HEATRAY_CURL, 0]] * HEATRAY_SEGMENTS
    bones, last, tip = tentacle_chain("heatray_shoulder", "heatray_seg_", -1,
                                      HEATRAY_SEGMENTS, HEATRAY_SEG_LEN, rotations)
    bones[0]["rotation"] = [0, 0, 12]
    tx, ty, tz = tip
    # Запястье разворачивает камеру обратно вперёд
    bones.append(bone("heatray_elbow", tip, last, [centered(tip, [3.5, 3.5, 3.5], "joint")],
                      rotation=[0, -HEATRAY_CURL * HEATRAY_SEGMENTS, 0]))
    cam = [tx - 3, ty + 1, tz]
    bones.append(bone("heatray_camera", tip, "heatray_elbow", [
        centered(cam, [7, 8, 8], "hull_dark"),
        centered([cam[0], cam[1] + 4.5, cam[2]], [3, 2, 3], "joint"),
        centered([cam[0], cam[1] - 0.5, cam[2] - 5.5], [5, 5, 3], "steel"),
        centered([cam[0], cam[1] - 0.5, cam[2] - 7.3], [3.6, 3.6, 0.6], "lens")]))
    bones.append(bone("muzzle", [cam[0], cam[1] - 0.5, cam[2] - 7.6], "heatray_camera"))
    return bones


def cage_bones():
    """Клетка-решётка за корпусом, подвешена к воротнику."""
    cx, cz, half = 0.0, 24.0, 7.0
    y0, y1 = 112.0, 126.0
    bar = 0.7
    cubes = [centered([cx, y0 + 0.4, cz], [2 * half, 0.8, 2 * half], "cage"),
             centered([cx, y1 - 0.4, cz], [2 * half, 0.8, 2 * half], "cage"),
             centered([cx, 128.5, 19], [1.4, 1.4, 12], "cage"),
             centered([cx, 127, cz], [1.4, 3, 1.4], "cage")]
    steps = 6
    for i in range(steps):
        t = -half + 2 * half * i / (steps - 1)
        for px, pz in ((t, -half), (t, half), (-half, t), (half, t)):
            cubes.append(centered([cx + px, (y0 + y1) / 2, cz + pz], [bar, y1 - y0, bar], "cage"))
    for ry in ((y0 + y1) / 2,):
        for pz in (-half, half):
            cubes.append(centered([cx, ry, cz + pz], [2 * half, bar, bar], "cage"))
        for px in (-half, half):
            cubes.append(centered([cx + px, ry, cz], [bar, bar, 2 * half], "cage"))
    bones = [bone("cage", [cx, 128, cz], "body", cubes)]
    for s, (sx, sz) in enumerate(((-3.5, -3.5), (3.5, -3.5), (-3.5, 3.5), (3.5, 3.5))):
        bones.append(bone(f"seat_{s}", [cx + sx, y0 + 1, cz + sz], "cage"))
    return bones


def build_geo():
    # Корпус: воротник, к которому крепятся ноги, и ребристый конус книзу
    body_cubes = (octagon(118, 122, 32, "hull_dark")
                  + octagon(114, 118, 26, "hull") + octagon(111, 114, 22, "hull_dark")
                  + octagon(107, 111, 20, "hull") + octagon(105, 107, 16, "hull_dark")
                  + octagon(101, 105, 14, "hull") + octagon(99, 101, 10, "hull_dark")
                  + octagon(96, 99, 8, "hull") + octagon(93, 96, 4, "hull_dark")
                  + wire_cubes())
    # Колпак: барабан-голова с двумя иллюминаторами и широкая «пагода» сверху
    hood_cubes = (octagon(122, 125, 30, "hull_dark") + octagon(125, 138, 28, "hull")
                  + eye(1) + eye(-1)
                  + octagon(138, 140, 52, "brass") + octagon(140, 142, 40, "brass")
                  + octagon(142, 144, 30, "brass_dark") + octagon(144, 146.5, 22, "brass")
                  + octagon(146.5, 149.5, 15, "brass") + octagon(149.5, 153, 10, "brass_dark")
                  + octagon(153, 157, 6, "brass") + octagon(157, 161, 3, "brass")
                  + [centered([0, 162.5, 0], [4, 4, 4], "joint"),
                     centered([0, 167, 0], [0.8, 6, 0.8], "wire"),
                     centered([0, 170.5, 0], [1.6, 1.6, 1.6], "joint")])
    bones = [
        bone("root", [0, 0, 0]),
        bone("body", [0, HIP_HEIGHT, 0], "root", body_cubes),
        bone("hood", [0, 124, 0], "body", hood_cubes),
        bone("pilot_seat", [0, 130, 0], "hood"),
        bone("smoke_tube_l", [15, 119, -6], "body", [centered([15, 119, -11], [3, 3, 10], "steel")]),
        bone("smoke_muzzle_l", [15, 119, -16], "smoke_tube_l"),
        bone("smoke_tube_r", [-15, 119, -6], "body", [centered([-15, 119, -11], [3, 3, 10], "steel")]),
        bone("smoke_muzzle_r", [-15, 119, -16], "smoke_tube_r"),
    ]
    bones += cage_bones()
    bones += arm_bones()
    bones += heatray_bones()
    for i in range(TENTACLES):
        bones += tentacle_bones(i)
    for i, yaw in enumerate(LEG_YAWS):
        bones += leg_bones(i, yaw)
    return {"format_version": "1.12.0", "minecraft:geometry": [{
        "description": {"identifier": "geometry.tripod", "texture_width": TEX, "texture_height": TEX,
                        "visible_bounds_width": 32, "visible_bounds_height": 12,
                        "visible_bounds_offset": [0, 5, 0]},
        "bones": bones}]}


def build_animation():
    tentacle = {}
    for i in range(TENTACLES):
        for s in range(TENTACLE_SEGMENTS):
            phase = i * 60 + s * 25
            amp = 3 + s * 0.8
            tentacle[f"tentacle_{i}_seg_{s}"] = {"rotation": [
                f"math.sin(query.anim_time * 70 + {phase}) * {amp:.1f}", 0,
                f"math.cos(query.anim_time * 55 + {phase}) * {amp:.1f}"]}
    for s in range(ARM_SEGMENTS):
        tentacle[f"arm_l_seg_{s}"] = {"rotation": [
            f"math.sin(query.anim_time * 40 + {s * 30}) * 5",
            f"math.sin(query.anim_time * 50 + {s * 40}) * 8",
            f"math.sin(query.anim_time * 60 + {s * 35}) * 9"]}
    for s in range(HEATRAY_SEGMENTS):
        tentacle[f"heatray_seg_{s}"] = {"rotation": [
            f"math.sin(query.anim_time * 35 + {s * 30}) * 3",
            f"math.sin(query.anim_time * 45 + {s * 40}) * 4",
            f"math.sin(query.anim_time * 55 + {s * 35}) * 4"]}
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
