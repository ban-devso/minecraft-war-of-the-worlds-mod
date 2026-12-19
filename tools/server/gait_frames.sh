#!/bin/bash
# Серия кадров походки сбоку: машина идёт с z=-50 к z=70, камера сбоку.
# gait_frames.sh [префикс] [кадров] [через кадров рендера] [дистанция камеры]
ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
P="${1:-gait}"; N="${2:-24}"; K="${3:-6}"; D="${4:-70}"
r() { python3 -I "$ROOT/tools/server/rcon.py" "$@" > /dev/null; }
r "time set day" "weather clear" "gamerule doDaylightCycle false" "gamerule mobGriefing false" \
  "kill @e[type=wotw:tripod]" "kill @e[type=wotw:martian]" "gamemode spectator Dev" \
  "forceload add -120 -120 119 119" "summon wotw:tripod 0 -60 -50" "tp Dev $D -46 0 facing 0 -46 0"
sleep 3
r "wotw debug walk 0 70"; sleep 5
rm -f "$ROOT/run-client-mc1.20.1/screenshots/${P}"*.png
"$ROOT/tools/server/shot.sh" "$P" 60 "nogui $N $K" > /dev/null
python3 -I "$ROOT/tools/server/rcon.py" "wotw debug tripods" | grep -oE 'pos=[^ ]+ [^ ]+ [^ ]+|speed=[^ ]+|stretch=[^ ]+'
