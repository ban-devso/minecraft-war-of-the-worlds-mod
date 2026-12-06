#!/usr/bin/env python3
"""Выгрузка сетки мода (assets/wotw/mesh/*.json) в OBJ + MTL для просмотра.

Каждая часть — отдельная группа OBJ, координаты в блоках, поза покоя. Текстура
подключается через MTL по пути, переданному вторым аргументом.
Запуск: python3 tools/model/mesh_to_obj.py <mesh.json> <texture.png> <out_dir>
"""
import json
import os
import shutil
import sys


def export(mesh_path, texture_path, out_dir):
    name = os.path.splitext(os.path.basename(mesh_path))[0]
    os.makedirs(out_dir, exist_ok=True)
    texture = os.path.basename(texture_path)
    shutil.copyfile(texture_path, os.path.join(out_dir, texture))
    with open(os.path.join(out_dir, f"{name}.mtl"), "w") as f:
        f.write(f"newmtl {name}\nKd 1 1 1\nmap_Kd {texture}\n")
    with open(mesh_path) as f:
        parts = json.load(f)["parts"]
    quads = 0
    with open(os.path.join(out_dir, f"{name}.obj"), "w") as out:
        out.write(f"mtllib {name}.mtl\nusemtl {name}\n")
        base = 1
        for part, data in parts.items():
            v, n, uv = data["v"], data["n"], data["uv"]
            count = len(v) // 3
            out.write(f"g {part}\n")
            for i in range(count):
                out.write(f"v {v[3 * i]:.5f} {v[3 * i + 1]:.5f} {v[3 * i + 2]:.5f}\n")
            for i in range(count):
                out.write(f"vt {uv[2 * i]:.5f} {1 - uv[2 * i + 1]:.5f}\n")
            for i in range(count):
                out.write(f"vn {n[3 * i]:.4f} {n[3 * i + 1]:.4f} {n[3 * i + 2]:.4f}\n")
            for q in range(count // 4):
                ids = [base + 4 * q + k for k in range(4)]
                out.write("f " + " ".join(f"{i}/{i}/{i}" for i in ids) + "\n")
            base += count
            quads += count // 4
    print(f"{name}: {len(parts)} частей, {quads} квадов → {out_dir}/{name}.obj")


if __name__ == "__main__":
    export(*sys.argv[1:4])
