#!/bin/bash
# Пилотирование: посадка, веки и HUD, ход вперёд, вид от третьего лица, луч, смена
# оружия и дым, выход. Нужны runServer (плоский мир) и runClientDev.
ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
P="${1:-pilot}"
r() { python3 -I "$ROOT/tools/server/rcon.py" "$@" > /dev/null; }
q() { python3 -I "$ROOT/tools/server/rcon.py" "$@"; }
shot() { "$ROOT/tools/server/shot.sh" "${P}_$1" 20 $2; }
press() { "$ROOT/tools/server/press.sh" "$@"; }
info() { q "wotw debug tripods" | grep -oE 'pos=[^ ]+ [^ ]+ [^ ]+|yaw=[^ ]+|beam=[^ ]+|grab=[^ ]+' | tr '\n' ' '; echo; }
for _ in $(seq 1 90); do q list 2>/dev/null | grep -q Dev && break; sleep 2; done
r "time set day" "weather clear" "kill @e[type=wotw:tripod]" "kill @e[type=villager]" "kill @e[type=wotw:field_gun]" \
  "gamemode creative Dev" "tp Dev 0 -59 -12 facing 0 -59 30" "summon wotw:tripod 0 -50 0"
sleep 8
q "wotw debug pilot" | grep -o 'pilot boarded.*'
sleep 0.3; shot lids gui
sleep 3; shot hud gui; info
echo "== ход вперёд 4 с"
press forward 80; sleep 4.5; info
press view; sleep 1.5; shot third gui
echo "== луч по жителю"
r "execute as @e[type=wotw:tripod,limit=1] at @s run summon villager ~ ~ ~30"; sleep 1
press look 0 35
press attack 50; sleep 1.2; info; shot beam gui; sleep 1.5; info
echo "== дым"
press use; sleep 0.5; press attack 2; sleep 0.6; shot smoke gui; info
echo "== выход"
press sneak 2; sleep 1.5; q "data get entity Dev Pos" | tail -1
