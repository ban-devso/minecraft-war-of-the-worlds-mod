#!/bin/bash
# Критерий M3 «можно сбить и прокатиться»: пушка сбивает машину, ремонт деталями,
# посадка пилотом, ход и выстрел. Нужны runServer (плоский мир) и runClientDev.
ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
P="${1:-m3}"
r() { python3 -I "$ROOT/tools/server/rcon.py" "$@" > /dev/null; }
q() { python3 -I "$ROOT/tools/server/rcon.py" "$@"; }
shot() { "$ROOT/tools/server/shot.sh" "${P}_$1" 20 $2; }
press() { "$ROOT/tools/server/press.sh" "$@"; }
info() { q "wotw debug tripods" | grep -oE 'pos=[^ ]+ [^ ]+ [^ ]+|beam=[^ ]+|hp=[^ ]+|legs=[^ ]+|downed=[^ ]+' | tr '\n' ' '; echo; }
for _ in $(seq 1 90); do q list 2>/dev/null | grep -q Dev && break; sleep 2; done
r "time set day" "weather clear" "kill @e[type=wotw:tripod]" "kill @e[type=villager]" "kill @e[type=wotw:field_gun]" \
  "gamemode creative Dev" "tp Dev 6 -59 74 facing 0 -40 0" \
  "summon wotw:field_gun 0 -60 70 {AimYaw:180f}" "summon wotw:tripod 0 -50 0 {NoAI:1b}"
sleep 8
echo "== обстрел фугасом до падения"
for i in $(seq 1 40); do
  q "execute positioned 0 -35 0 run wotw debug gunfire ~ ~ ~" > /dev/null; sleep 1.2
  state=$(info); echo "$i: $state"
  echo "$state" | grep -q 'downed=true' && break
done
sleep 4; shot downed
echo "== ремонт"
for part in ray leg leg leg hull hull hull hull; do q "wotw debug repair $part" | grep -oE 'parts applied: [0-9]+'; done
sleep 4; info
echo "== пилот"
q "wotw debug pilot" | grep -o 'pilot boarded.*'
press look 180 10; sleep 1; press forward 60; sleep 3.5; info
press look 180 30; press attack 40; sleep 1.2; info; shot fire gui
press sneak 2; sleep 1
