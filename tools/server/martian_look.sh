#!/bin/bash
# Кадры марсианина: спереди издали, вблизи (машет), сбоку, на ходу. Нужны runServer и runClientDev.
ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
P="${1:-martian}"
r() { python3 -I "$ROOT/tools/server/rcon.py" "$@" > /dev/null; }
shot() { "$ROOT/tools/server/shot.sh" "${P}_$1"; }
r "time set day" "weather clear" "gamerule doDaylightCycle false" "kill @e[type=wotw:martian]" \
  "gamemode spectator Dev" "tp Dev 200 -58 190 facing 200 -59 200"
sleep 2
r "summon wotw:martian 200 -60 200 {NoAI:1b,Rotation:[180f,0f],YHeadRot:180f}"
sleep 2; shot front_far
r "gamemode creative Dev" "tp Dev 200 -60 205 facing 200 -58.5 200"; sleep 2
r "data merge entity @e[type=wotw:martian,limit=1] {Rotation:[0f,0f]}"; sleep 1; shot wave
r "tp Dev 200 -58.2 202.6 facing 200 -58 200"; sleep 1.5; shot face
r "gamemode spectator Dev" "tp Dev 206 -59 200 facing 200 -59 200"; sleep 1.5; shot side
r "tp Dev 200 -59 194 facing 200 -59 200"; sleep 1; shot back
r "kill @e[type=wotw:martian]" "summon wotw:martian 200 -60 200" "summon wotw:martian 202 -60 201" \
  "tp Dev 194 -58 194 facing 200 -59 200"
r "execute as @e[type=wotw:martian] run damage @s 1 minecraft:generic"; sleep 1.2; shot walk1; sleep 0.4; shot walk2
r "kill @e[type=wotw:martian]"; sleep 0.6; shot death
