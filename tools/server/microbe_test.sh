#!/bin/bash
# M5 микробы: машина замирает, марсиане гибнут, трава белеет и исчезает, мёртвую машину
# можно забрать генератором. Нужен runServer и игрок Dev в творческом режиме:
# зритель случайные тики не запускает, без игрока трава не белеет.
ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
r() { python3 -I "$ROOT/tools/server/rcon.py" "$@" > /dev/null; }
q() { python3 -I "$ROOT/tools/server/rcon.py" "$@"; }
count() { q "fill $1 air replace $2" | grep -oE 'filled [0-9]+|No blocks' ; }
for _ in $(seq 1 90); do q list > /dev/null 2>&1 && break; sleep 2; done
A="-260 -60 -260 -180 -60 -180"
r "forceload add -260 -260 -180 -180" "gamerule mobGriefing true" "kill @e[type=wotw:tripod]" "kill @e[type=wotw:martian]" \
  "fill -230 -61 -230 -210 -61 -210 water" "fill $A air replace wotw:red_weed" "fill $A air replace wotw:red_weed_mat"
q "wotw invade -200 -60 -200" | grep -o 'cylinder launched.*'
r "summon wotw:tripod -220 -50 -200" "summon wotw:martian -215 -60 -205" "summon wotw:martian -225 -60 -205"
r "setblock -220 -60 -220 wotw:red_weed_mat" "setblock -222 -60 -220 wotw:red_weed_mat" "setblock -209 -60 -220 wotw:red_weed"
r "gamemode creative Dev" "tp Dev -205 -55 -225 facing -215 -60 -215"
sleep 6
q "wotw debug tripods" | grep -oE 'lifeless=[^ ]+'
q "wotw debug microbes" | grep -o 'aged.*'
r "gamerule randomTickSpeed 300"
for i in 1 2 3 4 5; do sleep 4; echo "t=$((i*4))s $(q 'wotw debug tripods' | grep -oE 'lifeless=[^ ]+|pos=[^ ]+ [^ ]+ [^ ]+' | tr '\n' ' ') martians=$(q 'execute if entity @e[type=wotw:martian]' | grep -oE 'Count: [0-9]+|passed|failed')"; done
r "gamerule randomTickSpeed 3"
echo "белой травы: $(count "$A" 'wotw:red_weed[bleached=true]') / тины: $(count "$A" 'wotw:red_weed_mat[bleached=true]')"
echo "живой травы: $(count "$A" 'wotw:red_weed[bleached=false]') / тины: $(count "$A" 'wotw:red_weed_mat[bleached=false]')"
r "fill -230 -60 -230 -210 -60 -210 wotw:red_weed[bleached=true] replace air" "tp Dev -205 -55 -232 facing -215 -60 -220"; sleep 2; "$ROOT/tools/server/shot.sh" microbe_weed > /dev/null; r "fill -230 -60 -230 -210 -60 -210 air replace wotw:red_weed"
