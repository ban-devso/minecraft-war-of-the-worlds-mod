#!/bin/bash
# Пилот хватает щупальцем: пилот остаётся в колпаке, моб — в клетке, Shift выводит пилота.
ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
r() { python3 -I "$ROOT/tools/server/rcon.py" "$@" > /dev/null; }
q() { python3 -I "$ROOT/tools/server/rcon.py" "$@"; }
press() { "$ROOT/tools/server/press.sh" "$@"; }
for _ in $(seq 1 90); do q list 2>/dev/null | grep -q Dev && break; sleep 2; done
r "time set day" "kill @e[type=wotw:tripod]" "kill @e[type=villager]" "gamemode creative Dev" \
  "tp Dev 0 -59 -12 facing 0 -59 30" "summon wotw:tripod 0 -50 0"
sleep 8
q "wotw debug pilot" | grep -o 'pilot boarded.*'
r "execute as @e[type=wotw:tripod,limit=1] at @s run summon villager ~ ~ ~6 {NoAI:1b}"; sleep 1
press look 0 75; press use; sleep 0.3; press use; sleep 0.5
press attack 2; sleep 5
q "wotw debug tripods" | grep -oE 'grab=[^ ]+|cage=[^ ]+|pos=[^ ]+ [^ ]+ [^ ]+'
echo "Dev: $(q 'data get entity Dev Pos' | grep -oE '\[.*\]')"
"$ROOT/tools/server/shot.sh" pilotgrab 20 gui > /dev/null
press sneak 3; sleep 2
echo "после Shift: $(q 'data get entity Dev Pos' | grep -oE '\[.*\]') vehicle=$(q 'execute as Dev if predicate {condition:"minecraft:entity_properties",entity:"this",predicate:{vehicle:{}}}' | grep -oE 'passed|failed')"
