#!/bin/bash
# Камера на щупальце: выбор камеры, спуск, переход вида, ползание, окно и дубовая дверь
# бьются, железная дверь останавливает, выше/ниже,
# Shift не высаживает, фонарь ночью (блоки света), предел дальности, сворачивание, выход.
# Нужны runServer (плоский мир, поверхность y=-60) и runClientDev.
ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
P="${1:-probe}"
r() { python3 -I "$ROOT/tools/server/rcon.py" "$@" > /dev/null; }
q() { python3 -I "$ROOT/tools/server/rcon.py" "$@"; }
shot() { "$ROOT/tools/server/shot.sh" "${P}_$1" 20 $2; }
press() { "$ROOT/tools/server/press.sh" "$@"; }
info() { q "wotw debug tripods" | grep -o 'probe=.*'; }
for _ in $(seq 1 90); do q list 2>/dev/null | grep -q Dev && break; sleep 2; done
r "time set day" "weather clear" "gamerule doDaylightCycle false" "gamerule mobGriefing true" "kill @e[type=wotw:tripod]" \
  "fill -12 -60 14 12 -55 45 air" "gamemode creative Dev" "tp Dev 0 -59 -12 facing 0 -59 30" \
  "summon wotw:tripod 0 -50 0 {NoAI:1b,Rotation:[0f,0f]}"
sleep 8
q "wotw debug pilot" | grep -o 'pilot boarded.*'
r "execute as @e[type=wotw:tripod] run data merge entity @s {NoAI:0b}"
press look 0 10; sleep 2
echo "== выбор камеры"
press use; sleep 0.4; press use; sleep 0.4; press use; sleep 0.4
press look 0 55; sleep 0.6; shot lowering gui; info
sleep 1.2; shot switch gui; sleep 1.2; shot view gui; info
echo "== ползёт вперёд 3 с"
press look 0 15; press forward 60; sleep 3.5; info; shot crawl gui
echo "== окно, дубовая дверь (бьются) и железная дверь (нет) на пути камеры"
press look 0 14; sleep 0.5
{ read -r PLACE; read -r CHECK; read -r CLEAR; } < <(q "wotw debug tripods" | python3 -I -c '
import math, re, sys
m = re.search(r"at=([-0-9,]+)/([-0-9,]+)/([-0-9,]+) look=([-0-9.]+)", sys.stdin.read())
x, y, z, yaw = (float(v.replace(",", ".")) for v in m.groups())
fx, fz = -math.sin(math.radians(yaw)), math.cos(math.radians(yaw))
face = ("south" if fz > 0 else "north") if abs(fz) >= abs(fx) else ("east" if fx > 0 else "west")
at = lambda d: (math.floor(x + fx * d), math.floor(y - 0.3), math.floor(z + fz * d))
g, w, i = at(1.6), at(2.7), at(4.8)
place = [f"fill {g[0]} {g[1]} {g[2]} {g[0]} {g[1] + 2} {g[2]} glass_pane"]
for (bx, by, bz), kind in ((w, "oak_door"), (i, "iron_door")):
    place.append(f"setblock {bx} {by} {bz} {kind}[half=lower,facing={face}]")
    place.append(f"setblock {bx} {by + 1} {bz} {kind}[half=upper,facing={face}]")
check = [f"{g[0]},{g[1] + 1},{g[2]},glass_pane", f"{w[0]},{w[1]},{w[2]},oak_door", f"{i[0]},{i[1]},{i[2]},iron_door"]
print("|".join(place)); print("|".join(check))
print(f"fill {i[0]} {i[1]} {i[2]} {i[0]} {i[1] + 1} {i[2]} air")
')
IFS='|' read -ra CMDS <<< "$PLACE"; r "${CMDS[@]}"
press forward 60; sleep 3.5; info
IFS='|' read -ra CHECKS <<< "$CHECK"
for c in "${CHECKS[@]}"; do
  IFS=',' read -r bx by bz kind <<< "$c"
  echo "$kind на месте: $(q "execute if block $bx $by $bz minecraft:$kind" | grep -c passed)"
done
r "$CLEAR"
echo "== выше, потом Shift: ниже и не выходит"
press jump 30; sleep 2; info; shot high gui
press sneak 40; sleep 2.5; info
echo "== ночь, фонарь"
r "time set midnight"; sleep 1; press attack 2; sleep 1.5; info; shot lamp gui
echo "== предел дальности"
press forward 200; sleep 10.5; info
echo "== свернуть (оружий пять: камера → рука → луч)"
press use; sleep 0.4; press use; sleep 3; info; shot stowed gui
echo "== выход по Shift"
press sneak 2; sleep 1.5; info
r "time set day"
