#!/bin/bash
# Проверка теплового луча без клиента. Сервер запущен с RCON.
# Строит площадку, ставит триножник и стреляет по песку, доскам, льду, воде и корове.
ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
r() { python3 -I "$ROOT/tools/server/rcon.py" "$@"; }
for _ in $(seq 1 180); do r "list" > /dev/null 2>&1 && break; sleep 1; done
r "forceload add -120 -120 119 119" > /dev/null
sleep 3
r "gamerule mobGriefing true" "kill @e[type=wotw:tripod]" \
  "fill 0 120 0 60 120 60 stone" "fill 0 121 0 60 128 60 air" > /dev/null
r "setblock 30 121 5 sand" "setblock 10 121 30 oak_planks" "setblock 50 121 30 ice" "setblock 30 121 55 water" \
  "summon wotw:tripod 30 125 30" > /dev/null
sleep 8
shoot() { r "wotw debug fire $1 $2" | tail -2 | head -1; sleep "$3"; }
shoot "30.5 121.5 5.5" 80 6
echo "песок стал стеклом (ожидается passed):"
r "execute if block 30 121 5 glass" | tail -2 | head -1
shoot "10.5 121.5 30.5" 100 8
echo "доски сгорели (ожидается passed):"
# Огонь сжигает блок случайно: ждём до 20 с
for _ in $(seq 1 10); do
  r "execute unless block 10 121 30 oak_planks" | grep -q passed && break; sleep 2
done
r "execute unless block 10 121 30 oak_planks" | grep -E 'passed|failed'
shoot "50.5 121.5 30.5" 60 5
echo "лёд растаял (ожидается passed):"
r "execute unless block 50 121 30 ice" | grep -E 'passed|failed'
shoot "30.5 121.2 55.5" 60 5
echo "вода испарилась (ожидается passed):"
r "execute if block 30 121 55 air" | tail -2 | head -1
r "summon cow 30 121 12" > /dev/null
sleep 2
r "wotw debug fire 30.5 121.8 12.5 200" > /dev/null
sleep 10
echo "корова убита (ожидается failed):"
r "execute if entity @e[type=cow,x=30,y=121,z=12,distance=..6]" | tail -2 | head -1
r "gamerule mobGriefing false" "setblock 30 121 5 sand" > /dev/null
shoot "30.5 121.5 5.5" 80 6
echo "mobGriefing=false, песок цел (ожидается passed):"
r "execute if block 30 121 5 sand" | tail -2 | head -1
r "gamerule mobGriefing true" > /dev/null
r "tick query" | tail -3
# Площадка на y=120 мешает другим тестам: машины ставят на неё стопы
# /fill не больше 32768 блоков за раз: 61×61×8 = 29768
r "kill @e[type=wotw:tripod]" "fill 0 120 0 60 127 60 air" > /dev/null
