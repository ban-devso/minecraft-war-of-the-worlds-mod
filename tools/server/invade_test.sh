#!/bin/bash
# M4: падение цилиндра, кратер, остывание, вскрытие крышки, выход машины.
# Нужны runServer (плоский мир) и runClientDev. skipcylinder ускоряет долгие стадии.
ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
P="${1:-invade}"
r() { python3 -I "$ROOT/tools/server/rcon.py" "$@" > /dev/null; }
q() { python3 -I "$ROOT/tools/server/rcon.py" "$@"; }
shot() { "$ROOT/tools/server/shot.sh" "${P}_$1" 20 $2; }
cyl() { q "wotw debug cylinders" | grep -oE 'state=[^ ]+ progress=[^ ]+ pos=[^ ]+ [^ ]+ [^ ]+'; }
for _ in $(seq 1 90); do q list 2>/dev/null | grep -q Dev && break; sleep 2; done
r "time set day" "weather clear" "kill @e[type=wotw:tripod]" "kill @e[type=wotw:cylinder]" "kill @e[type=villager]" \
  "gamemode creative Dev" "gamerule mobGriefing true" "tp Dev 40 -50 40 facing 0 -40 0"
sleep 2
q "wotw invade 0 -60 0" | grep -o 'cylinder launched.*'
sleep 2.5; shot falling; sleep 3.5; cyl; shot impact
sleep 6; cyl; r "tp Dev 20 -52 20 facing 0 -58 0"; sleep 1.5; shot crater
r "wotw debug skipcylinder"; sleep 2; cyl; shot unscrew1; sleep 6; shot unscrew2; cyl
r "wotw debug skipcylinder"; sleep 3; cyl; shot open
echo "марсиан: $(q 'execute if entity @e[type=wotw:martian]' | grep -oE 'Count: [0-9]+|passed')"
r "tp Dev 12 -55 12 facing 0 -60 0"; sleep 2; shot martians
r "wotw debug skipcylinder"; sleep 2; cyl; q "wotw debug tripods" | grep -oE 'tripod #[0-9]+|pos=[^ ]+ [^ ]+ [^ ]+'
r "tp Dev 30 -45 30 facing 0 -45 0"; sleep 4; shot emerged
echo "марсиан после сборки: $(q 'execute if entity @e[type=wotw:martian]' | grep -oE 'Count: [0-9]+|passed|failed')"
echo "== срыв: убить марсиан"
r "kill @e[type=wotw:cylinder]" "kill @e[type=wotw:tripod]" "kill @e[type=wotw:martian]"
q "wotw invade 60 -60 0" | grep -o 'cylinder launched.*'; sleep 8
r "wotw debug skipcylinder"; sleep 1; r "wotw debug skipcylinder"; sleep 3
r "kill @e[type=wotw:martian]"; sleep 2; cyl
q "wotw debug tripods" | grep -o 'tripods: [0-9]*'
