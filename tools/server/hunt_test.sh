#!/bin/bash
# Проверка охоты без клиента: два триножника, житель и железный голем.
# Первый триножник видит цели, второй далеко — должен прийти по сигналу «улла».
ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
r() { python3 -I "$ROOT/tools/server/rcon.py" "$@"; }
for _ in $(seq 1 180); do r "list" > /dev/null 2>&1 && break; sleep 1; done
r "forceload add -120 -120 119 119" > /dev/null
sleep 3
r "gamerule mobGriefing true" "weather clear" "time set day" \
  "kill @e[type=wotw:tripod]" "kill @e[type=villager]" "kill @e[type=iron_golem]" > /dev/null
r "summon wotw:tripod -70 120 -70" "summon wotw:tripod 60 120 60" > /dev/null
sleep 6
r "summon villager -45 100 -70" "summon iron_golem -70 100 -45" > /dev/null
for _ in $(seq 1 10); do
  sleep 4
  r "wotw debug tripods" | grep '#' | sed -E 's/ end=[^ ]+//; s/ walked=[^ ]+//; s/ goal=.*//'
  echo "villagers: $(r 'execute if entity @e[type=villager]' | grep -c passed) golems: $(r 'execute if entity @e[type=iron_golem]' | grep -c passed)"
done
r "tick query" | tail -3
