#!/bin/bash
# Ремонт сбитой машины: сбить, ставить детали, подъём, владелец, мирная машина.
# Нужны runServer (плоский мир) и runClientDev.
ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
P="${1:-repair}"
r() { python3 -I "$ROOT/tools/server/rcon.py" "$@" > /dev/null; }
q() { python3 -I "$ROOT/tools/server/rcon.py" "$@"; }
shot() { "$ROOT/tools/server/shot.sh" "${P}_$1" 20 $2; }
info() { q "wotw debug tripods" | grep -oE 'target=[^ ]+|hp=[^ ]+|legs=[^ ]+|downed=[^ ]+' | tr '\n' ' '; echo; }
rep() { q "wotw debug repair $1" | grep -oE 'parts applied.*'; }
for _ in $(seq 1 90); do q list 2>/dev/null | grep -q Dev && break; sleep 2; done
r "time set day" "kill @e[type=wotw:tripod]" "kill @e[type=wotw:field_gun]" "gamemode creative Dev" "summon wotw:tripod 0 -50 0"
sleep 8
r "damage @e[type=wotw:tripod,limit=1] 1000"; sleep 1
r "wotw debug breakleg 0" "wotw debug breakleg 1"; sleep 4
info
r "execute as @e[type=wotw:tripod,limit=1] at @s run tp Dev ~ ~12 ~40 facing ~ ~3 ~10"; sleep 2; shot downed_hud gui
echo "== детали"
rep ray; rep leg; info; rep leg; info; rep leg
for i in 1 2; do rep hull; done; info
sleep 1; shot rising gui; sleep 4; info
r "execute as @e[type=wotw:tripod,limit=1] at @s run tp Dev ~ ~10 ~36 facing ~ ~16 ~"; sleep 2; shot risen gui
echo "== мирная: игрок в выживании рядом 15 с"
# Выживание — только у поднятой своей машины: она не должна нападать на владельца
r "gamemode survival Dev" "execute as @e[type=wotw:tripod,limit=1] at @s run tp Dev ~ ~2 ~12"
for i in 1 2 3; do sleep 5; info; done
r "gamemode creative Dev"
