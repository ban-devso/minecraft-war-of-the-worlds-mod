#!/bin/bash
# M3: хромота, падение и «Сбит», ночное зрение по лучам фонарей, компактный HUD.
# Нужны runServer и runClientDev. Кадры — run-client-mc1.20.1/screenshots/<префикс>_*.png
ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
P="${1:-down}"
r() { python3 -I "$ROOT/tools/server/rcon.py" "$@" > /dev/null; }
q() { python3 -I "$ROOT/tools/server/rcon.py" "$@"; }
shot() { "$ROOT/tools/server/shot.sh" "${P}_$1" 20 $2; }
at() { r "execute as @e[type=wotw:tripod,limit=1] at @s run $1"; }
info() { q "wotw debug tripods" | grep -oE 'target=[^ ]+|legs=[^ ]+|downed=[^ ]+|pos=[^ ]+ [^ ]+ [^ ]+' | tr '\n' ' '; echo; }
for _ in $(seq 1 90); do q list 2>/dev/null | grep -q Dev && break; sleep 2; done
r "time set day" "weather clear" "gamerule doDaylightCycle false" "gamerule mobGriefing false" \
  "kill @e[type=wotw:tripod]" "kill @e[type=villager]" "gamemode spectator Dev" "gamerule doMobSpawning false" \
  "forceload add -120 -120 119 119" "summon wotw:tripod 0 -50 0"
sleep 10
at "tp Dev ~ ~10 ~36 facing ~ ~20 ~"; sleep 2; shot hud gui

echo "== хромота"
r "wotw debug breakleg 0" "wotw debug walk 0 50"; sleep 8; info
at "tp Dev ~-30 ~8 ~ facing ~ ~10 ~"; sleep 2; shot limp

echo "== падение"
r "wotw debug breakleg 1"; sleep 1.3; shot falling; sleep 2.5; info
at "tp Dev ~-24 ~14 ~-24 facing ~ ~2 ~"; sleep 2; shot fallen
r "time set night"; sleep 2; shot fallen_night; r "time set day"

echo "== ночное зрение"
r "kill @e[type=wotw:tripod]" "summon wotw:tripod 0 -50 0"; sleep 10
r "time set night"; sleep 1
at "summon villager ^ ^25 ^30"
for i in 1 2 3 4 5 6 7 8 9 10 11 12; do sleep 2; echo "night t=$((i*2))s $(info) villager=$(q 'execute as @e[type=villager,limit=1] run data get entity @s Pos' | grep -oE '\[.*\]')"; done
at "tp Dev ~-34 ~14 ~20 facing ~ ~6 ~10"; sleep 1; shot lamps1; sleep 2; shot lamps2
r "kill @e[type=villager]" "time set day"; sleep 1
at "summon villager ^ ^25 ^30"
for i in 1 2 3; do sleep 2; echo "day t=$((i*2))s $(info)"; done
r "kill @e[type=villager]"
# Остальные тесты ждут разрушений: вернуть mobGriefing
r "gamerule mobGriefing true"
