#!/bin/bash
# Машины между собой и охота на всё живое (без клиента, нужен runServer на плоском мире):
# дикая по дикой — урона нет; захваченная по дикой — есть, дикая отвечает ей (цель);
# дикая по захваченной без повода — нет, после нападения — есть; дикая охотится на
# животных и монстров. Урон — командой /damage от имени машины (тот же путь, что у луча).
ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
r() { python3 -I "$ROOT/tools/server/rcon.py" "$@" > /dev/null; }
q() { python3 -I "$ROOT/tools/server/rcon.py" "$@"; }
hp() { q "data get entity @e[tag=$1,limit=1] Health" | grep -o '[0-9.]*f$' | tr -d f; }
hit() { r "damage @e[tag=$2,limit=1] 40 minecraft:mob_attack by @e[tag=$1,limit=1]"; }
pass=0; fail=0
check() { if [ "$2" = "1" ]; then echo "ОК    $1"; pass=$((pass + 1)); else echo "ОШИБКА $1"; fail=$((fail + 1)); fi; }
less() { python3 -c "import sys; print(1 if float('$1' or 0) < float('$2' or 0) - 0.5 else 0)"; }
same() { python3 -c "import sys; print(1 if abs(float('$1' or 0) - float('$2' or -99)) < 0.5 else 0)"; }

r "time set day" "weather clear" "gamerule doDaylightCycle false" "gamerule doMobSpawning false" \
  "kill @e[type=wotw:tripod]" "kill @e[type=minecraft:cow]" "kill @e[type=minecraft:zombie]" \
  "kill @e[type=minecraft:villager]" "gamemode spectator Dev" "tp Dev 0 -20 270 facing 0 -40 300"
sleep 2
# Дикие A и B, захваченная O (владелец — любой UUID, своя машина без ИИ стоит)
r "summon wotw:tripod -60 -50 300 {Tags:[A],NoAI:1b}" "summon wotw:tripod -20 -50 300 {Tags:[B],NoAI:1b}" \
  "summon wotw:tripod 20 -50 300 {Tags:[O],Owner:[I;1,2,3,4]}" "summon wotw:tripod 60 -50 300 {Tags:[C],NoAI:1b}"
sleep 6

echo "== дикая по дикой"
before=$(hp B); hit A B; sleep 0.5; after=$(hp B)
check "дикая A не ранит дикую B ($before → $after)" "$(same "$before" "$after")"

echo "== дикая по захваченной без повода"
before=$(hp O); hit C O; sleep 0.5; after=$(hp O)
check "дикая C не ранит захваченную O ($before → $after)" "$(same "$before" "$after")"

echo "== захваченная по дикой"
r "data merge entity @e[tag=B,limit=1] {NoAI:0b}"; sleep 1
before=$(hp B); hit O B; sleep 0.5; after=$(hp B)
check "захваченная O ранит дикую B ($before → $after)" "$(less "$after" "$before")"
sleep 2
tb=$(q "wotw debug tripods" | grep -c "target=tripod#")
check "дикая B ответила: целится в машину" "$([ "$tb" -ge 1 ] && echo 1 || echo 0)"
before=$(hp O); hit B O; sleep 0.5; after=$(hp O)
check "дикая B после нападения ранит O ($before → $after)" "$(less "$after" "$before")"
# Машина, появившаяся после «уллы», в ссоре не участвует; B замолкает, чтобы её луч не мешал
r "data merge entity @e[tag=B,limit=1] {NoAI:1b}"; sleep 4
r "summon wotw:tripod 20 -50 340 {Tags:[D],NoAI:1b}"; sleep 3
before=$(hp O); hit D O; sleep 0.5; after=$(hp O)
check "непричастная D не ранит O ($before → $after)" "$(same "$before" "$after")"

echo "== охота на животных и монстров"
r "kill @e[type=wotw:tripod]" "tp Dev 0 -20 380 facing 0 -40 400" "summon wotw:tripod 0 -50 400 {Tags:[H]}"
sleep 6
r "summon minecraft:cow 14 -60 410 {NoAI:1b,Tags:[prey]}"
sleep 4
q "wotw debug tripods" | grep -o 'target=[^ ]*'
cow=$(q "wotw debug tripods" | grep -c "target=cow#")
gone=$(q "execute if entity @e[tag=prey]" | grep -c passed)
check "дикая охотится на корову" "$([ "$cow" -ge 1 ] || [ "$gone" -eq 0 ] && echo 1 || echo 0)"
r "kill @e[tag=prey]" "summon minecraft:zombie 14 -60 410 {NoAI:1b,Tags:[prey2],PersistenceRequired:1b,ArmorItems:[{},{},{},{id:\"minecraft:leather_helmet\",Count:1b}]}"
sleep 4
q "wotw debug tripods" | grep -o 'target=[^ ]*'
zombie=$(q "wotw debug tripods" | grep -c "target=zombie#")
gone=$(q "execute if entity @e[tag=prey2]" | grep -c passed)
check "дикая охотится на зомби" "$([ "$zombie" -ge 1 ] || [ "$gone" -eq 0 ] && echo 1 || echo 0)"
r "kill @e[tag=prey2]" "kill @e[type=wotw:tripod]" "gamerule doMobSpawning true"
echo "итого: $pass ОК, $fail ошибок"
