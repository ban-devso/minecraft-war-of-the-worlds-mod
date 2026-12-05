#!/bin/bash
# M4: падение цилиндра, кратер, остывание, вскрытие крышки, выход машины.
# Нужны runServer (плоский мир) и runClientDev. Удар — в центр плато plateau.sh (x=200, z=0, верх y=-40),
# иначе кратер упирается в бедрок. skipcylinder ускоряет долгие стадии.
ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
P="${1:-invade}"; CX=200; CZ=0; GY=-39
r() { python3 -I "$ROOT/tools/server/rcon.py" "$@" > /dev/null; }
q() { python3 -I "$ROOT/tools/server/rcon.py" "$@"; }
shot() { "$ROOT/tools/server/shot.sh" "${P}_$1" 20 $2; }
cyl() { q "wotw debug cylinders" | grep -oE 'state=[^ ]+ progress=[^ ]+ pos=[^ ]+ [^ ]+ [^ ]+'; }
for _ in $(seq 1 90); do q list 2>/dev/null | grep -q Dev && break; sleep 2; done
"$ROOT/tools/server/plateau.sh" $CX $CZ 40 $((GY - 1))
r "time set day" "weather clear" "kill @e[type=wotw:tripod]" "kill @e[type=wotw:cylinder]" "kill @e[type=wotw:martian]" \
  "kill @e[type=villager]" "gamemode spectator Dev" "gamerule mobGriefing true" \
  "tp Dev $((CX + 45)) $((GY + 12)) $((CZ + 45)) facing $CX $((GY + 20)) $CZ"
sleep 2
q "wotw invade $CX $((GY - 1)) $CZ" | grep -o 'cylinder launched.*'
sleep 2.5; shot falling; sleep 3.5; cyl; shot impact
sleep 6; cyl; r "tp Dev $((CX + 16)) $((GY + 8)) $((CZ + 16)) facing $CX $((GY - 6)) $CZ"; sleep 1.5; shot crater
r "wotw debug skipcylinder"; sleep 2; cyl; shot unscrew1; sleep 6; shot unscrew2; cyl
r "wotw debug skipcylinder"; sleep 3; cyl; shot open
echo "марсиан: $(q 'execute if entity @e[type=wotw:martian]' | grep -oE 'Count: [0-9]+|passed')"
r "tp Dev $((CX + 12)) $((GY + 4)) $((CZ + 12)) facing $CX $((GY - 4)) $CZ"; sleep 2; shot martians
r "wotw debug skipcylinder"; sleep 2; cyl; q "wotw debug tripods" | grep -oE 'tripod #[0-9]+|pos=[^ ]+ [^ ]+ [^ ]+'
r "tp Dev $((CX + 40)) $((GY + 8)) $((CZ + 40)) facing $CX $((GY + 10)) $CZ"; sleep 5; shot emerged
echo "марсиан после сборки: $(q 'execute if entity @e[type=wotw:martian]' | grep -oE 'Count: [0-9]+|passed|failed')"
echo "== срыв: убить марсиан"
r "kill @e[type=wotw:cylinder]" "kill @e[type=wotw:tripod]" "kill @e[type=wotw:martian]"
q "wotw invade 60 -60 0" | grep -o 'cylinder launched.*'; sleep 8
r "wotw debug skipcylinder"; sleep 1; r "wotw debug skipcylinder"; sleep 3
r "kill @e[type=wotw:martian]"; sleep 2; cyl
q "wotw debug tripods" | grep -o 'tripods: [0-9]*'
