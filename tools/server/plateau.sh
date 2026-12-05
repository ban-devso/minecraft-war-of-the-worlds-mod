#!/bin/bash
# Плато для проверки кратера в плоском мире: plateau.sh X Z [R=40] [верх=-40].
# Камень от -60 до верх-3, земля, сверху трава. В плоском мире до бедрока 3 блока — кратер иначе мелкий.
ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
X="$1"; Z="$2"; R="${3:-40}"; TOP="${4:--40}"
r() { python3 -I "$ROOT/tools/server/rcon.py" "$@" > /dev/null; }
r "forceload add $((X - R - 32)) $((Z - R - 32)) $((X + R + 32)) $((Z + R + 32))"
for x in $(seq $((X - R)) 24 $((X + R))); do
  for z in $(seq $((Z - R)) 24 $((Z + R))); do
    x2=$((x + 23 > X + R ? X + R : x + 23)); z2=$((z + 23 > Z + R ? Z + R : z + 23))
    r "fill $x -60 $z $x2 $((TOP - 3)) $z2 stone" "fill $x $((TOP - 2)) $z $x2 $((TOP - 1)) $z2 dirt" \
      "fill $x $TOP $z $x2 $TOP $z2 grass_block" "fill $x $((TOP + 1)) $z $x2 $((TOP + 20)) $z2 air"
  done
done
