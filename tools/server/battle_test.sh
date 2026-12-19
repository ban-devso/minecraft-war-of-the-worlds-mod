#!/bin/bash
# Сводный бой для критерия M2 (20 TPS): четыре триножника против жителей
# и големов, mobGriefing включён. Печатает состояние машин и forge tps.
ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
r() { python3 -I "$ROOT/tools/server/rcon.py" "$@"; }
for _ in $(seq 1 180); do r "list" > /dev/null 2>&1 && break; sleep 1; done
r "forceload add -120 -120 119 119" "gamerule mobGriefing true" "time set day" "weather clear" \
  "kill @e[type=wotw:tripod]" "kill @e[type=villager]" "kill @e[type=iron_golem]" > /dev/null
r "summon wotw:tripod -40 120 -40" "summon wotw:tripod 40 120 -40" \
  "summon wotw:tripod -40 120 40" "summon wotw:tripod 40 120 40" > /dev/null
sleep 8
for x in -20 -10 0 10 20; do
  for z in -20 0 20; do r "summon villager $x -60 $z" > /dev/null; done
done
for x in -15 15; do for z in -15 15; do r "summon iron_golem $x -60 $z" > /dev/null; done; done
r "execute at @e[type=wotw:tripod,limit=1] run wotw debug smoke ~10 ~ ~10" > /dev/null
for i in $(seq 1 8); do
  sleep 8
  r "wotw debug tripods" | grep '#' | sed -E 's/ end=[^ ]+//; s/ walked=[^ ]+//; s/ goal=.*//; s/ pos=[^ ]+ [^ ]+ [^ ]+//'
  echo "villagers: $(r 'execute if entity @e[type=villager]' | grep -oE 'Count: [0-9]+|passed' | head -1) golems: $(r 'execute if entity @e[type=iron_golem]' | grep -oE 'Count: [0-9]+|passed' | head -1)"
  r "forge tps" | grep -E 'overworld|Overall'
done
