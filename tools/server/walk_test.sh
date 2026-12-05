#!/bin/bash
# Проверка ходьбы без клиента. Сервер уже запущен (./gradlew runServer) с RCON.
# Призывает триножник в спавне и водит по четырём целям, печатая /wotw debug tripods.
# Аргумент: число снимков (раз в 10 с) на каждую цель.
ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
RCON="python3 -I $ROOT/tools/server/rcon.py"
SAMPLES=${1:-6}
for _ in $(seq 1 180); do grep -q 'RCON running' "$ROOT/run/logs/latest.log" 2>/dev/null && break; sleep 1; done
$RCON "forceload add -120 -120 119 119" "kill @e[type=wotw:tripod]" "summon wotw:tripod 0 200 0" > /dev/null
sleep 5
for target in "-100 -100" "100 -90" "90 100" "-100 90"; do
  $RCON "wotw debug walk $target" | grep planned
  for _ in $(seq 1 "$SAMPLES"); do
    sleep 10
    $RCON "wotw debug tripods" | grep '#'
  done
done
$RCON "tick query" | tail -3
