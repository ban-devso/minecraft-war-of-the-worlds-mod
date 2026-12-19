#!/bin/bash
# Кадры облика триножника из клиента runClientDev (сервер и клиент уже запущены).
# look_test.sh [префикс] — кадры в run-client-mc1.20.1/screenshots/<префикс>_*.png
ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
P="${1:-look}"
r() { python3 -I "$ROOT/tools/server/rcon.py" "$@" > /dev/null; }
shot() { "$ROOT/tools/server/shot.sh" "${P}_$1"; }
at() { r "execute as @e[type=wotw:tripod,limit=1] at @s run $1"; }
for _ in $(seq 1 90); do python3 -I "$ROOT/tools/server/rcon.py" list 2>/dev/null | grep -q Dev && break; sleep 2; done
r "time set day" "weather clear" "gamerule doDaylightCycle false" "gamerule mobGriefing false" \
  "kill @e[type=wotw:tripod]" "kill @e[type=villager]" "gamemode spectator Dev" "gamerule doMobSpawning false" \
  "forceload add -120 -120 119 119" "summon wotw:tripod 0 -50 0"
sleep 10
at "tp Dev ~ ~14 ~40 facing ~ ~14 ~"; sleep 3; shot far
at "tp Dev ~10 ~24 ~16 facing ~ ~22 ~"; sleep 2; shot close
at "tp Dev ~12 ~6 ~12 facing ~ ~2 ~"; sleep 2; shot legs
r "wotw debug walk 0 60"; sleep 1
at "tp Dev ~-20 ~10 ~20 facing ~ ~8 ~"; sleep 2; shot walk1; sleep 0.6; shot walk2
r "wotw debug walk 0 0"; sleep 4
at "tp Dev ~-24 ~16 ~4 facing ~ ~10 ~10"; sleep 2
at "wotw debug fire ~4 ~ ~24 200"; sleep 0.25; shot charge
sleep 1; shot beam1; sleep 1.5; shot beam2
at "tp Dev ~-10 ~30 ~10 facing ~ ~25 ~"; sleep 1; shot beam_close1; sleep 0.7; shot beam_close2
r "time set night"; sleep 1.5; shot beam_night
r "damage @e[type=wotw:tripod,limit=1] 150"; sleep 6; at "tp Dev ~-30 ~12 ~30 facing ~ ~14 ~"; sleep 2; shot lamps_night
at "tp Dev ~ ~10 ~36 facing ~ ~20 ~"; sleep 1; "$ROOT/tools/server/shot.sh" "${P}_hud" 20 gui
r "time set day"
