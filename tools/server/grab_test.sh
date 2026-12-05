#!/bin/bash
# Проверка щупалец и клетки без клиента. Сервер запущен с RCON.
# Триножник хватает корову под собой, поднимает в клетку; затем жителя;
# удар по щупальцу во время подъёма заставляет отпустить.
ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
r() { python3 -I "$ROOT/tools/server/rcon.py" "$@"; }
for _ in $(seq 1 180); do r "list" > /dev/null 2>&1 && break; sleep 1; done
r "forceload add -120 -120 119 119" > /dev/null
sleep 3
r "gamerule mobGriefing true" "weather clear" "time set day" "kill @e[type=wotw:tripod]" "kill @e[type=cow]" \
  "kill @e[type=villager]" "gamerule doMobSpawning false" > /dev/null
r "execute positioned 70 0 -70 positioned over motion_blocking_no_leaves run summon wotw:tripod ~ ~ ~" > /dev/null
sleep 6
state() { r "wotw debug tripods" | grep '#' | sed -E 's/ end=[^ ]+//' | grep -oE 'target=[^ ]+ grab=[A-Z]+ cage=[0-9]+ beam=[A-Z]+ pos=[^ ]+ [^ ]+ [^ ]+'; }
r "execute positioned 74 0 -64 positioned over motion_blocking_no_leaves run summon cow ~ ~ ~ {NoAI:1b}" > /dev/null
sleep 1
r "wotw debug grab @e[type=cow,limit=1]" | grep grab
for _ in 1 2 3 4; do sleep 1; state; done
echo "корова: $(r 'data get entity @e[type=cow,limit=1] Pos' | grep -oE '\[[-0-9., d]+\]')"
r "execute at @e[type=wotw:tripod,limit=1] positioned ~-4 0 ~5 positioned over motion_blocking_no_leaves run summon villager ~ ~ ~ {NoAI:1b}" \
  "wotw debug grab @e[type=villager,limit=1]" | grep grab
sleep 1.6
state
echo "удар по щупальцу во время подъёма"
r "wotw debug hittentacle" | grep tentacles
sleep 1
for _ in 1 2 3; do state; sleep 1; done
r "tick query" | tail -3
echo "житель: $(r 'data get entity @e[type=villager,limit=1] Pos' | grep -oE '\[[-0-9., d]+\]') в клетке: $(r 'execute if entity @e[type=villager,predicate=!minecraft:is_riding]' 2>/dev/null | grep -oE 'Test [a-z]+')"
