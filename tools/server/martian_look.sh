#!/bin/bash
# Кадры марсианина: издали, морда вблизи, сбоку, сзади, серия на месте (дыхание, моргание,
# волна щупалец), серия на ходу (щупальца тянут тушу), смерть. Нужны runServer и runClientDev.
ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
P="${1:-martian}"
SHOTS="$ROOT/run-client-mc1.20.1/screenshots"
r() { python3 -I "$ROOT/tools/server/rcon.py" "$@" > /dev/null; }
shot() { "$ROOT/tools/server/shot.sh" "${P}_$1"; }
# Серия: N кадров через K кадров рендера, ждём последний
series() {
  rm -f "$SHOTS/${P}_$1"_*.png
  printf '%s nogui %s %s' "${P}_$1" "$2" "$3" > "$ROOT/run-client-mc1.20.1/devshot.txt"
  local last
  last="$SHOTS/${P}_$1_$(printf '%02d' $(($2 - 1))).png"
  for _ in $(seq 1 120); do [ -s "$last" ] && break; sleep 0.25; done
  ls "$SHOTS/${P}_$1"_*.png
}
r "time set day" "weather clear" "gamerule doDaylightCycle false" "kill @e[type=wotw:martian]" \
  "gamemode spectator Dev" "tp Dev 200 -57 210 facing 200 -59 200"
sleep 2
r "summon wotw:martian 200 -60 200 {NoAI:1b,Rotation:[0f,0f],YHeadRot:0f}"
sleep 2; shot front_far
r "tp Dev 200 -58.6 204.2 facing 200 -58.9 200"; sleep 1.5; shot face
series idle 12 6
r "tp Dev 207 -58.5 200 facing 200 -59 200"; sleep 1.5; shot side
r "tp Dev 200 -58 193 facing 200 -59 200"; sleep 1; shot back
r "kill @e[type=wotw:martian]" "summon wotw:martian 200 -60 200" "tp Dev 192 -57 192 facing 200 -59 200"
sleep 1
r "execute as @e[type=wotw:martian] run damage @s 1 minecraft:generic"; sleep 0.5
series walk 8 4
r "kill @e[type=wotw:martian]"; sleep 0.8; shot death
