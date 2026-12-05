#!/bin/bash
# Проверка чёрного дыма без клиента. Сервер запущен с RCON.
# Канистра в загон с коровами: облако растёт и стекает, коровы получают урон;
# затем дождь осаждает дым в слой чёрного порошка.
ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
r() { python3 -I "$ROOT/tools/server/rcon.py" "$@"; }
for _ in $(seq 1 180); do r "list" > /dev/null 2>&1 && break; sleep 1; done
r "forceload add -120 -120 119 119" > /dev/null
sleep 3
r "gamerule mobGriefing true" "weather clear" "time set day" \
  "kill @e[type=wotw:tripod]" "kill @e[type=cow]" "kill @e[type=item]" > /dev/null
r "fill -100 70 -20 -80 90 0 air" "fill -100 69 -20 -80 69 0 stone" "fill -100 70 -20 -100 72 0 stone" \
  "fill -80 70 -20 -80 72 0 stone" "fill -100 70 -20 -80 72 -20 stone" "fill -100 70 0 -80 72 0 stone" > /dev/null
r "summon wotw:tripod -60 120 -10" > /dev/null
sleep 5
for _ in 1 2 3; do r "summon cow -90 70 -10" > /dev/null; done
r "wotw debug smoke -90 70 -10" | grep smoke
for i in $(seq 1 8); do
  sleep 3
  echo "t=$((i * 3))s $(r 'wotw debug clouds' | grep -E 'cloud cells' | head -2 | tr '\n' ' ')"
  r "data get entity @e[type=cow,limit=1,sort=nearest,x=-90,y=70,z=-10] Health" | grep -o 'has the following.*'
done
echo "коров жива: $(r 'execute if entity @e[type=cow,x=-90,y=70,z=-10,distance=..15]' | grep -o 'Test.*')"
r "wotw debug smoke -90 70 -10" > /dev/null
sleep 4
r "weather rain" > /dev/null
sleep 15
echo "порошок: $(r 'fill -100 69 -20 -80 75 0 air replace wotw:black_powder' | tail -2 | head -1)"
echo "облака: $(r 'wotw debug clouds' | grep -c 'cloud cells')"
r "weather clear" "tick query" | tail -3
