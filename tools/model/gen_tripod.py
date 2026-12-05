"""Генератор модели триножника по иллюстрациям Корреа (1906).

Кинематика ног задаётся здесь и должна совпадать с TripodGeometry.java.
Координаты — пиксели Blockbench (16 px = 1 блок модели), модель 1:3.
Запуск: python3 tools/model/gen_tripod.py src/main/resources/assets/wotw
"""
import json
import math
import os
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
# Две ноги спереди (±60° от курса), одна сзади: впереди под машиной ничего не заслоняет
LEG_YAWS = (180, 300, 60)
LEG_THICKNESS = 3.0
TENTACLES = 6
TENTACLE_SEGMENTS = 8
TENTACLE_SEG_LEN = 8.0
WIRES = 28

# Знаки поворота куба вокруг X и Y в Blockbench (проверено загрузкой в Blockbench)
ROT_X_SIGN = -1.0
ROT_Y_SIGN = 1.0
ARM_SEGMENTS = 10
ARM_SEG_LEN = 4.5

TEX = 256
# Текстура — атлас: образцы кубов в левом верхнем углу TEX×TEX, остальное — тайлы
# материалов сеток (tools/model/tripod_mesh.py, mesh_textures.py)
ATLAS = 1024
SWATCH = 32
POLY_SIDES = 16
# Шаг по высоте между перекрывающимися полосами многоугольника: убирает мерцание граней
STRIP_LIFT = 0.02

MATERIALS = {
    "hull": (198, 201, 207), "hull_dark": (108, 112, 119), "brass": (112, 116, 123),
    "brass_dark": (78, 81, 88), "steel": (86, 90, 99), "joint": (54, 56, 61),
    "tentacle": (92, 84, 76), "cage": (72, 72, 77), "wire": (44, 42, 40),
}
SHADED = ("side", "band", "top", "bottom", "rod_u", "rod_v")
DECALS = ("eye_l", "eye_r", "lens")


def _layout():
    names = [f"{m}:{v}" for m in MATERIALS for v in SHADED] + list(DECALS)
    per_row = TEX // SWATCH
    return {n: ((i % per_row) * SWATCH, (i // per_row) * SWATCH) for i, n in enumerate(names)}


SW_POS = _layout()
FACE_AXES = {"north": (0, 1, 2), "south": (0, 1, 2), "east": (2, 1, 0), "west": (2, 1, 0),
             "up": (0, 2, 1), "down": (0, 2, 1)}


def r1(v):
    return round(v, 4)


def face_variant(face, size, panel):
    """Вариант раскраски грани: стенка, верх (и торец цилиндра), низ, цилиндр."""
    longest = max(range(3), key=lambda i: size[i])
    others = [size[i] for i in range(3) if i != longest]
    rod = not panel and size[longest] >= 2.5 * max(others)
    u_axis, v_axis, normal = FACE_AXES[face]
    if rod:
        if normal == longest:
            return "top"
        return "rod_v" if u_axis == longest else "rod_u"
    if face == "up":
        return "top"
    if face == "down":
        return "bottom"
    return "side"


def cube(origin, size, mat, rotation=None, pivot=None, faces=None, panel=False, band=None, decal=None):
    """Куб с UV на свою область текстуры.

    faces — какие грани рисовать (остальные GeckoLib пропускает);
    band — (v0, v1) доля высоты общего вертикального градиента для боковых граней;
    decal — рисунок с прозрачностью на всех гранях (глаз, линза).
    """
    uv = {}
    for f in faces or ("north", "south", "east", "west", "up", "down"):
        if decal:
            u, v = SW_POS[decal]
            uv[f] = {"uv": [u, v], "uv_size": [SWATCH, SWATCH]}
            continue
        variant = face_variant(f, size, panel)
        if band and variant == "side":
            u, v = SW_POS[f"{mat}:band"]
            uv[f] = {"uv": [u, r1(v + band[0] * SWATCH)], "uv_size": [SWATCH, r1((band[1] - band[0]) * SWATCH)]}
        else:
            u, v = SW_POS[f"{mat}:{variant}"]
            uv[f] = {"uv": [u, v], "uv_size": [SWATCH, SWATCH]}
    c = {"origin": [r1(x) for x in origin], "size": [r1(x) for x in size], "uv": uv}
    if rotation and any(rotation):
        c["rotation"] = [r1(x) for x in rotation]
        c["pivot"] = [r1(x) for x in pivot]
    return c


def centered(center, size, mat, **kw):
    return cube([center[i] - size[i] / 2 for i in range(3)], size, mat, **kw)


def polygon(y0, y1, w, mat, band=None, sides=POLY_SIDES, x=0.0, z=0.0):
    """Правильная призма с sides гранями шириной w между гранями.

    Собрана из sides/2 полос «грань — противоположная грань»: каждая полоса даёт
    две грани многоугольника. Длинные стороны полос внутри и не рисуются.
    """
    count = sides // 2
    narrow = w * math.tan(math.pi / sides)
    cy, h = (y0 + y1) / 2, y1 - y0
    center = [x, cy, z]
    return [centered(center, [w, h + k * STRIP_LIFT, narrow], mat,
                     rotation=[0, 180.0 / count * k, 0], pivot=center,
                     faces=("east", "west", "up", "down"), panel=True, band=band)
            for k in range(count)]


def octagon(y0, y1, w, mat):
    return polygon(y0, y1, w, mat)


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


def ring(center, outer, height, mat):
    """Круглая муфта сустава на тонкой ноге."""
    return polygon(center[1] - height / 2, center[1] + height / 2, outer, mat, sides=12,
                   x=center[0], z=center[2])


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
        bone(f"{p}_hip", hip, p, ring(hip, 6, 5, "joint") + [rod_along(hip, knee, LEG_THICKNESS, "steel")]),
        bone(f"vent_{i}_hip", [0, hip[1] + 3, hip[2]], f"{p}_hip"),
        bone(f"{p}_knee", knee, f"{p}_hip", ring(knee, 5, 4, "joint")
             + ring([0, knee[1] - 3.5, knee[2]], 4, 1.5, "brass_dark")),
        bone(f"vent_{i}_knee", [0, knee[1] + 3, knee[2]], f"{p}_knee"),
        bone(f"{p}_shin", knee, f"{p}_knee", [rod_along(knee, ankle, LEG_THICKNESS, "steel")]),
        bone(f"{p}_foot", ankle, f"{p}_shin", ring([0, ANKLE + 2, ankle[2]], 4, 2, "joint")
             + ring([0, 0.5, ankle[2]], 6, 1, "hull_dark") + ring([0, 2.5, ankle[2]], 7.5, 3, "hull_dark")
             + ring([0, 4.5, ankle[2]], 5.5, 1.2, "hull_dark")),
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
    """Круглый глаз-иллюминатор на передне-боковой грани барабана; side = +1 слева.

    Квадратная пластина с круглым рисунком: прозрачные углы отсекает cutout-рендер.
    """
    angle = 45.0 * side
    rad = math.radians(angle)
    dx, dz = math.sin(rad), -math.cos(rad)
    rot = [0, -angle * ROT_Y_SIGN, 0]
    center = [dx * 14.25, 131, dz * 14.25]
    decal = "eye_l" if side > 0 else "eye_r"
    return [centered(center, [11, 11, 0.4], "hull", rotation=rot, pivot=center,
                     faces=("north",), decal=decal)]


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
        centered([cam[0], cam[1] - 0.5, cam[2] - 7.2], [4.4, 4.4, 0.4], "hull", faces=("north",), decal="lens")]))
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
    # Клетка висит на колпаке: поворачивается вместе с ним и у пилота всегда за спиной
    bones = [bone("cage", [cx, 128, cz], "hood", cubes)]
    for s, (sx, sz) in enumerate(((-3.5, -3.5), (3.5, -3.5), (-3.5, 3.5), (3.5, 3.5))):
        bones.append(bone(f"seat_{s}", [cx + sx, y0 + 1, cz + sz], "cage"))
    return bones


def build_geo():
    # Корпус: воротник, к которому крепятся ноги, и плавный ребристый конус книзу
    body_cubes = polygon(118, 122, 32, "hull_dark") + polygon(122, 124, 30, "joint")
    cone_top, cone_bottom = 118.0, 93.0
    layers = int(cone_top - cone_bottom)
    for i in range(layers):
        y1 = cone_top - i
        t = (y1 - 0.5 - cone_bottom) / (cone_top - cone_bottom)
        w = 4 + 22 * t ** 0.75
        band = (i / layers, (i + 1) / layers)
        if i % 4 == 3:
            body_cubes += polygon(y1 - 1, y1, w + 1.6, "hull_dark", band=band)
        else:
            body_cubes += polygon(y1 - 1, y1, w, "hull", band=band)
    body_cubes += wire_cubes()

    # Колпак: барабан-голова с двумя глазами и вогнутая «пагода» сверху
    hood_cubes = (polygon(124, 125.5, 30, "hull_dark") + polygon(125.5, 136.5, 28, "hull", band=(0.1, 0.9))
                  + polygon(136.5, 138, 29, "hull_dark") + eye(1) + eye(-1)
                  + polygon(137.5, 138.7, 53, "brass_dark"))
    hat_bottom, hat_top = 138.7, 161.0
    layers = int(hat_top - hat_bottom)
    for i in range(layers):
        y0 = hat_bottom + i
        t = (i + 0.5) / layers
        w = 3 + 49 * (1 - t) ** 2.4
        band = (1 - (i + 1) / layers, 1 - i / layers)
        hood_cubes += polygon(y0, y0 + 1, w, "brass", band=band)
    hood_cubes += [centered([0, 162.5, 0], [4, 4, 4], "joint"),
                   centered([0, 167, 0], [0.8, 6, 0.8], "wire"),
                   centered([0, 170.5, 0], [1.6, 1.6, 1.6], "joint")]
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
        "description": {"identifier": "geometry.tripod", "texture_width": ATLAS, "texture_height": ATLAS,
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


def _smooth(e0, e1, x):
    t = min(1.0, max(0.0, (x - e0) / (e1 - e0)))
    return t * t * (3 - 2 * t)


def _noise(x, y, seed):
    h = (x * 374761393 + y * 668265263 + seed * 2147483647) & 0xFFFFFFFF
    h = ((h ^ (h >> 13)) * 1274126177) & 0xFFFFFFFF
    return ((h ^ (h >> 16)) & 0xFFFF) / 65535.0 - 0.5


def _cylinder(x):
    """Светотень цилиндра поперёк: тёмные края, блик чуть левее центра."""
    return 0.52 + 0.55 * math.sin(math.pi * x) ** 0.7 + 0.2 * math.exp(-((x - 0.33) / 0.07) ** 2)


def shade(mat, variant, u, v):
    bevel_d = min(u, 1 - u, v, 1 - v)
    bevel = 0.78 + 0.22 * _smooth(0.0, 0.14, bevel_d)
    metal = mat in ("hull", "brass", "hull_dark", "brass_dark")
    if variant == "side":
        s = (1.10 - 0.30 * v) * bevel
        if metal:
            s += 0.10 * math.exp(-((v - 0.28) / 0.09) ** 2)
    elif variant == "band":
        s = 1.12 - 0.42 * v + (0.08 * math.exp(-((v - 0.25) / 0.1) ** 2) if metal else 0)
    elif variant == "top":
        r = math.hypot(u - 0.5, v - 0.5) * 2
        s = (1.18 - 0.12 * r) * bevel
    elif variant == "bottom":
        r = math.hypot(u - 0.5, v - 0.5) * 2
        s = (0.66 + 0.08 * (1 - r)) * bevel
    else:
        across, along = (u, v) if variant == "rod_u" else (v, u)
        s = _cylinder(across)
        if mat == "tentacle":
            s *= 0.78 + 0.22 * abs(math.sin(math.pi * along * 3))
        if mat in ("steel", "joint"):
            s *= 0.94 + 0.06 * math.sin(along * 40)
    return s


def rivets(u, v):
    """Ряд заклёпок по латунным стенкам."""
    if abs(v - 0.18) > 0.07:
        return 1.0
    du = (u * 5) % 1 - 0.5
    r = math.hypot(du / 5, v - 0.18)
    if r < 0.035:
        return 1.25 if du < 0 and v < 0.18 else 0.7
    return 1.0


def paint_decal(name, u, v):
    """Круглые глаз и линза; вне круга прозрачно (рендер GeckoLib — cutout)."""
    r = math.hypot(u - 0.5, v - 0.5) * 2
    if r > 1.0:
        return (0, 0, 0, 0)
    if name == "lens":
        g = 1 - r
        return (int(40 + 170 * g ** 1.5), int(150 + 105 * g), int(70 + 150 * g ** 1.5), 255)
    if r > 0.86:
        k = 0.42 + 0.2 * _smooth(1.0, 0.86, r)
        return (int(110 * k * 1.4), int(112 * k * 1.4), int(118 * k * 1.4), 255)
    side = 1 if name == "eye_l" else -1
    pu, pv = 0.5 + 0.17 * side, 0.54
    pr = math.hypot(u - pu, v - pv) * 2
    if pr < 0.34:
        if math.hypot(u - pu + 0.06, v - pv + 0.07) * 2 < 0.09:
            return (235, 235, 230, 255)
        k = 0.06 + 0.05 * pr
        return (int(255 * k), int(255 * k), int(258 * k), 255)
    s = 1.02 - 0.22 * r ** 2 - 0.1 * _smooth(0.2, 0.9, math.hypot(u - 0.42, v - 0.38) * 2)
    return (int(min(255, 238 * s)), int(min(255, 234 * s)), int(min(255, 220 * s)), 255)


def build_texture():
    import mesh_textures
    pixels = [[(0, 0, 0, 0)] * ATLAS for _ in range(ATLAS)]
    for name, (x0, y0) in SW_POS.items():
        mat, _, variant = name.partition(":")
        for py in range(SWATCH):
            for px in range(SWATCH):
                u, v = (px + 0.5) / SWATCH, (py + 0.5) / SWATCH
                if not variant:
                    pixels[y0 + py][x0 + px] = paint_decal(mat, u, v)
                    continue
                s = shade(mat, variant, u, v)
                if mat in ("brass", "brass_dark") and variant == "side":
                    s *= rivets(u, v)
                s *= 1 + 0.05 * _noise(x0 + px, y0 + py, 7)
                r, g, b = MATERIALS[mat]
                pixels[y0 + py][x0 + px] = (min(255, int(r * s)), min(255, int(g * s)), min(255, int(b * s)), 255)
    mesh_textures.paint(pixels)
    rows = [bytes([0]) + b"".join(bytes(p) for p in row) for row in pixels]

    def chunk(tag, data):
        return struct.pack(">I", len(data)) + tag + data + struct.pack(">I", zlib.crc32(tag + data) & 0xFFFFFFFF)

    return (b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", struct.pack(">IIBBBBB", ATLAS, ATLAS, 8, 6, 0, 0, 0))
            + chunk(b"IDAT", zlib.compress(b"".join(rows), 9)) + chunk(b"IEND", b""))


def main(assets):
    with open(f"{assets}/geo/entity/tripod.geo.json", "w") as f:
        json.dump(build_geo(), f, indent=1)
    with open(f"{assets}/animations/entity/tripod.animation.json", "w") as f:
        json.dump(build_animation(), f, indent=1)
    with open(f"{assets}/textures/entity/tripod.png", "wb") as f:
        f.write(build_texture())
    import tripod_mesh
    mesh = tripod_mesh.build()
    os.makedirs(f"{assets}/mesh", exist_ok=True)
    with open(f"{assets}/mesh/tripod.json", "w") as f:
        json.dump(mesh.to_json(), f, separators=(",", ":"))
    print(f"mesh: {mesh.count()} quads in {len(mesh.parts)} bones")
    kr, ky = solve_knee()
    print(f"rest knee: r={kr:.3f} y={ky:.3f}")


if __name__ == "__main__":
    main(sys.argv[1])
