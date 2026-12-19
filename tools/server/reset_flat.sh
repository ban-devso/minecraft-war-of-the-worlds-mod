#!/bin/bash
# Возвращает плоский мир run-mc1.20.1/flat к исходному виду в квадрате ±R блоков (по умолчанию 112):
# воздух от поверхности до y=150 (тест луча строит площадку на y=120), трава на -61, земля -63…-62. Убирает сущности мода.
ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
R="${1:-112}"
r() { python3 -I "$ROOT/tools/server/rcon.py" "$@" > /dev/null; }
# Погибший в сценарии Dev сразу возрождается, иначе остальные сценарии идут без игрока
r "gamerule doImmediateRespawn true"
r "kill @e[type=wotw:tripod]" "kill @e[type=wotw:cylinder]" "kill @e[type=wotw:martian]" "kill @e[type=item]" \
  "forceload add -$R -$R $R $R"
for x in $(seq -$R 48 $((R - 1))); do
  for z in $(seq -$R 48 $((R - 1))); do
    x2=$((x + 47)); z2=$((z + 47))
    for y in $(seq -60 14 150); do
      r "fill $x $y $z $x2 $((y + 13)) $z2 air"
    done
    r "fill $x -63 $z $x2 -62 $z2 dirt" "fill $x -61 $z $x2 -61 $z2 grass_block"
  done
done
r "kill @e[type=item]"
