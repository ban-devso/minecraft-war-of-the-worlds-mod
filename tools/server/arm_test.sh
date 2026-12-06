#!/bin/bash
# Ручное щупальце: выбор, спуск, вид с кончика, хватает свинью, поднимает и бросает с размаха,
# хватает жителя и несёт в клетку (R), выламывает камень, бедрок не трогает, сворачивается.
# Плюс кадры реи с нитями снаружи. Нужны runServer (плоский мир, y=-60) и runClientDev.
ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
P="${1:-arm}"
r() { python3 -I "$ROOT/tools/server/rcon.py" "$@" > /dev/null; }
q() { python3 -I "$ROOT/tools/server/rcon.py" "$@"; }
shot() { "$ROOT/tools/server/shot.sh" "${P}_$1" 20 $2; }
press() { "$ROOT/tools/server/press.sh" "$@"; }
info() { q "wotw debug tripods" | grep -o 'arm=.*'; }
# Кончик щупальца: «x y z» и точка на fwd блоков впереди по взгляду (yaw машины 0 → +z)
tip() { q "wotw debug tripods" | python3 -I -c '
import re, sys
m = re.search(r"arm=\w+ at=([-0-9,]+)/([-0-9,]+)/([-0-9,]+)", sys.stdin.read())
x, y, z = (float(v.replace(",", ".")) for v in m.groups())
print(f"{x:.1f} {y:.1f} {z:.1f} {int(x // 1)} {int(y // 1)} {int(z // 1)}")'; }
for _ in $(seq 1 90); do q list 2>/dev/null | grep -q Dev && break; sleep 2; done
r "time set day" "weather clear" "gamerule doDaylightCycle false" "gamerule mobGriefing true" \
  "kill @e[type=wotw:tripod]" "kill @e[type=minecraft:pig]" "kill @e[type=minecraft:villager]" \
  "fill -12 -60 4 12 -50 40 air" "gamemode spectator Dev" "tp Dev 26 -40 -6 facing 0 -38 4" \
  "summon wotw:tripod 0 -50 0 {NoAI:1b,Rotation:[0f,0f]}"
sleep 8
echo "== рея снаружи"
shot boom_side; r "tp Dev 0 -30 -34 facing 0 -36 0"; sleep 1.5; shot boom_front
r "tp Dev -14 -14 14 facing 0 -26 -4"; sleep 1.5; shot boom_top
r "gamemode creative Dev" "tp Dev 0 -59 -12 facing 0 -59 30"; sleep 1
q "wotw debug pilot" | grep -o 'pilot boarded.*'
r "execute as @e[type=wotw:tripod] run data merge entity @s {NoAI:0b}"
press look 0 10; sleep 2
echo "== выбор щупальца-руки"
for _ in 1 2 3 4; do press use; sleep 0.4; done
press look 0 40; sleep 0.6; shot lowering gui; info
sleep 2.5; shot view gui; info
echo "== свинья у кончика: схватить"
read -r X Y Z BX BY BZ < <(tip)
r "summon minecraft:pig $X $((BY - 1)) $Z"; sleep 0.3
press attack 2; sleep 1; info; shot holding gui
echo "== выше и бросок с размаха"
press jump 30; sleep 2; info
press look 60 10; press forward 12; sleep 0.3; press attack 2; sleep 0.2; press look 0 40; sleep 2.5; info
q "data get entity @e[type=minecraft:pig,limit=1] Pos" | grep -o 'Pos.*'
q "data get entity @e[type=minecraft:pig,limit=1] Health" | grep -o 'Health.*'
press sneak 40; sleep 2.5
echo "== житель у кончика: схватить и в клетку"
read -r X Y Z BX BY BZ < <(tip)
r "summon minecraft:villager $X $((BY - 1)) $Z {NoAI:1b}"; sleep 0.5
press attack 2; sleep 1; info
press armcage 2; sleep 1; shot to_cage gui; sleep 3; info
echo "== камень впереди: выломать; бедрок: нет"
read -r X Y Z BX BY BZ < <(tip)
r "setblock $BX $BY $((BZ + 2)) minecraft:stone" "setblock $((BX + 1)) $BY $((BZ + 2)) minecraft:bedrock"
press look 0 0; sleep 0.5
press attack 40; sleep 0.8; shot breaking gui; sleep 1.6; info
echo "камень на месте: $(q "execute if block $BX $BY $((BZ + 2)) minecraft:stone" | grep -c passed)"
press look -30 0; sleep 0.4; press attack 60; sleep 3.5
echo "бедрок на месте: $(q "execute if block $((BX + 1)) $BY $((BZ + 2)) minecraft:bedrock" | grep -c passed)"
echo "== свернуть (колесо вперёд → луч) и выход"
press use; sleep 2.5; info
press sneak 2; sleep 1.5; info
