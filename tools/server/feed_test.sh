#!/bin/bash
# Пленники: машина из цилиндра с полной клеткой идёт к своей яме и кормит марсиан
# (иссушение пленников, ремонт машины). Без клиента — только runServer.
ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
r() { python3 -I "$ROOT/tools/server/rcon.py" "$@" > /dev/null; }
q() { python3 -I "$ROOT/tools/server/rcon.py" "$@"; }
info() { q "wotw debug tripods" | grep -oE 'pos=[^ ]+ [^ ]+ [^ ]+|cage=[^ ]+|hp=[^ ]+|target=[^ ]+' | tr '\n' ' '; echo; }
for _ in $(seq 1 90); do q list > /dev/null 2>&1 && break; sleep 2; done
r "forceload add -40 -40 120 40" "time set day" "gamerule mobGriefing true" "kill @e[type=wotw:tripod]" \
  "kill @e[type=wotw:cylinder]" "kill @e[type=wotw:martian]" "kill @e[type=villager]"
q "wotw invade 0 -60 0" | grep -o 'cylinder launched.*'; sleep 9
r "wotw debug skipcylinder"; sleep 1; r "wotw debug skipcylinder"; sleep 3; r "wotw debug skipcylinder"; sleep 3
q "wotw debug cylinders" | grep -oE 'state=[^ ]+'
r "tp @e[type=wotw:tripod] 70 -60 0" "damage @e[type=wotw:tripod,limit=1] 250"; sleep 3
for i in 1 2 3 4; do r "summon villager 70 -60 0 {NoAI:1b,Tags:[\"prisoner\"]}" "ride @e[type=villager,tag=prisoner,limit=1,sort=nearest] mount @e[type=wotw:tripod,limit=1]" "tag @e[type=villager,tag=prisoner] remove prisoner"; done
info
for i in $(seq 1 12); do sleep 4; echo "$(info) withered=$(q 'execute if entity @e[type=villager,nbt={active_effects:[{id:"minecraft:wither"}]}]' | grep -oE 'Count: [0-9]+|passed|failed')"; done
