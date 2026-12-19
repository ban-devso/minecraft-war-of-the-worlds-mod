#!/bin/bash
# Нагрузка: 10 машин и 5 марсиан в кадре. Печатает FPS клиента (из лога devshot) и
# forge tps сервера: всё вместе, только машины, только марсиане. Нужны runServer и runClientDev.
ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
P="${1:-perf}"
r() { python3 -I "$ROOT/tools/server/rcon.py" "$@" > /dev/null; }
q() { python3 -I "$ROOT/tools/server/rcon.py" "$@"; }
LOG="$ROOT/run-client-mc1.20.1/logs/latest.log"
fps() {
  "$ROOT/tools/server/shot.sh" "${P}_$1" > /dev/null
  echo "$1: $(grep -o "devshot ${P}_$1 fps=[0-9]*" "$LOG" | tail -1 | cut -d= -f2) FPS"
  q "forge tps" | grep -E 'overworld|Overall' | sed 's/^/  /'
}
r "time set day" "weather clear" "gamerule doDaylightCycle false" "kill @e[type=wotw:tripod]" \
  "kill @e[type=wotw:martian]" "gamemode spectator Dev" "tp Dev 0 -30 -45 facing 0 -45 0"
sleep 2
for i in $(seq 0 9); do
  x=$(python3 -c "import math;print(round(22*math.cos($i*0.628)))")
  z=$(python3 -c "import math;print(round(22*math.sin($i*0.628)))")
  r "summon wotw:tripod $x -50 $z"
done
for i in $(seq 0 4); do r "summon wotw:martian $((i * 3 - 6)) -60 -20"; done
sleep 15
fps all
r "kill @e[type=wotw:martian]"; sleep 4; fps tripods
r "kill @e[type=wotw:tripod]"
for i in $(seq 0 4); do r "summon wotw:martian $((i * 3 - 6)) -60 -20"; done
sleep 4; fps martians
r "kill @e[type=wotw:martian]"; sleep 4; fps empty
