#!/bin/bash
# Полевая пушка: установка, вид, наводчик (траектория и HUD), стрельба фугасом
# и шрапнелью по триножнику, демаскировка. Нужны runServer (плоский мир) и runClientDev.
ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
P="${1:-gun}"
r() { python3 -I "$ROOT/tools/server/rcon.py" "$@" > /dev/null; }
q() { python3 -I "$ROOT/tools/server/rcon.py" "$@"; }
shot() { "$ROOT/tools/server/shot.sh" "${P}_$1" 20 $2; }
info() { q "wotw debug tripods" | grep -oE 'target=[^ ]+|hp=[^ ]+|legs=[^ ]+|downed=[^ ]+' | tr '\n' ' '; echo; }
for _ in $(seq 1 90); do q list 2>/dev/null | grep -q Dev && break; sleep 2; done
r "time set day" "weather clear" "gamerule doDaylightCycle false" "gamerule doMobSpawning false" \
  "kill @e[type=wotw:tripod]" "kill @e[type=wotw:field_gun]" "kill @e[type=villager]" \
  "forceload add -120 -120 119 119" "gamemode creative Dev" "clear Dev"
r "summon wotw:field_gun 0 -60 70 {AimYaw:180f}"
r "summon wotw:tripod 0 -50 0 {NoAI:1b}"
sleep 6
r "tp Dev 5 -57 64 facing 0 -59.5 70"; sleep 2; shot gun_side
r "tp Dev -4 -58 76 facing 0 -59 69"; sleep 1; shot gun_back
r "ride Dev mount @e[type=wotw:field_gun,limit=1]"; sleep 3; shot gunner gui
echo "== стрельба фугасом по корпусу"
for i in 1 2 3; do
  echo "$(q 'execute positioned 0 -35 0 run wotw debug gunfire ~ ~ ~' | tail -1) $(sleep 3; info)"
done
r "ride Dev dismount"; r "tp Dev 18 -52 28 facing 0 -45 20"; sleep 1
q "execute positioned 0 -35 0 run wotw debug gunfire ~ ~ ~" > /dev/null; sleep 0.15; shot firing; sleep 0.6; shot flight
sleep 3; info
echo "== шрапнель"
r "ride Dev mount @e[type=wotw:field_gun,limit=1]" "item replace entity Dev weapon.mainhand with wotw:shrapnel_shell 16"
sleep 4; shot shrapnel_hud gui
r "ride Dev dismount"
q "execute positioned 0 -30 0 run wotw debug gunfire ~ ~ ~" | tail -1; sleep 3; info
