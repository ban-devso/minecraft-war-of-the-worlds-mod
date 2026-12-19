#!/bin/bash
# Переполнение клетки: клетку наполняет ручное щупальце (R), потом оно хватает сверх полной
# и сворачивается. И сервер (cage=), и HUD клиента (кадры cage_after_*) должны держать 4/4.
# Нужны runServer (плоский мир, y=-60) и runClientDev.
ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
r() { python3 -I "$ROOT/tools/server/rcon.py" "$@" > /dev/null; }
q() { python3 -I "$ROOT/tools/server/rcon.py" "$@"; }
press() { "$ROOT/tools/server/press.sh" "$@"; }
shot() { "$ROOT/tools/server/shot.sh" "cage_$1" 20 gui > /dev/null; }
info() { q "wotw debug tripods" | grep -o 'arm=.*'; }
tip() { q "wotw debug tripods" | python3 -I -c '
import re, sys
m = re.search(r"arm=\w+ at=([-0-9,]+)/([-0-9,]+)/([-0-9,]+)", sys.stdin.read())
x, y, z = (float(v.replace(",", ".")) for v in m.groups())
print(f"{x:.1f} {y:.1f} {z:.1f} {int(x // 1)} {int(y // 1)} {int(z // 1)}")'; }
arm() { for _ in $(seq 1 6); do q "wotw debug tripods" | grep -q "arm=ACTIVE" && return; \
  q "wotw debug tripods" | grep -q "arm=STOWED" && press use; sleep 2; done; }
grab() { read -r X Y Z BX BY BZ < <(tip); r "summon minecraft:$1 $X $((BY - 1)) $Z"; sleep 0.3; press attack 2; sleep 1; }
r "time set day" "gamerule doDaylightCycle false" "kill @e[type=wotw:tripod]" "kill @e[type=minecraft:pig]" \
  "kill @e[type=minecraft:villager]" "gamemode creative Dev" "tp Dev 0 -59 -12 facing 0 -59 30" \
  "summon wotw:tripod 0 -60 0 {NoAI:1b,Rotation:[0f,0f]}"
sleep 8
q "wotw debug pilot" | grep -o 'pilot boarded.*'
r "execute as @e[type=wotw:tripod] run data merge entity @s {NoAI:0b}"
press look 0 10; sleep 2; arm; press look 0 40; sleep 3; info
for i in 1 2 3 4; do grab villager; press armcage 2; sleep 4; info; done
shot full
for round in 1 2 3; do
  echo "== раунд $round"
  arm; sleep 1; grab pig; info; shot held_$round
  press use; sleep 3; info; shot after_$round
  q "data get entity @e[type=wotw:tripod,limit=1] Passengers" | grep -o 'id: "[a-z:_]*"' | sort | uniq -c
done
