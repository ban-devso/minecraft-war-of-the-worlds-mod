#!/bin/bash
# Все e2e (20 сценариев) подряд на ОДНОМ сервере и ОДНОМ клиенте (главное правило проекта). Сначала сброс
# плоского мира, предел 10 минут на сценарий; упал клиент или сервер — перезапуск
# restart.sh (он сам закрывает прежние). В конце всё закрывается.
# Запуск: tools/server/e2e_all.sh [сценарии…]; логи — $LOGDIR/e2e/<имя>.log (по умолчанию /tmp).
ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
LOGDIR="${LOGDIR:-/tmp}"
OUT="$LOGDIR/e2e"
rm -rf "$OUT"; mkdir -p "$OUT"; cd "$ROOT" || exit 1
say() { echo "$*"; echo "$*" >> "$OUT/_progress.log"; }
up() { LOGDIR="$LOGDIR" tools/server/restart.sh > "$OUT/_restart.log" 2>&1; }
if [ "$(pgrep -f devlaunch.Main | wc -l | tr -d ' ')" -gt 0 ]; then
  echo "уже запущены клиент или сервер Minecraft — закрой их (или это чужая сессия)"; exit 1
fi
up
TESTS="${*:-tripod_war walk hunt heatray smoke grab battle down gun repair pilot pilot_grab m3 probe arm cage_overflow feed microbe invade perf}"
say "=== сброс плоского мира $(date +%H:%M:%S)"; tools/server/reset_flat.sh > "$OUT/_reset.log" 2>&1
for t in $TESTS; do
  n=$(pgrep -f devlaunch.Main | wc -l | tr -d ' ')
  if [ "$n" -gt 2 ]; then say "СТОП: процессов игры $n (больше одного сервера и клиента)"; exit 1; fi
  if [ "$n" -lt 2 ]; then say "    клиент или сервер закрылся — перезапуск"; up; fi
  say "=== $t $(date +%H:%M:%S)"
  "tools/server/${t}_test.sh" > "$OUT/$t.log" 2>&1 &
  pid=$!
  ( sleep 600; kill $pid 2>/dev/null && echo "    $t: предел 10 минут, прерван" >> "$OUT/_progress.log" ) &
  dog=$!
  wait $pid; code=$?
  kill $dog 2>/dev/null
  say "    код $code, $(date +%H:%M:%S)"
done
python3 -I tools/server/rcon.py stop > /dev/null 2>&1; sleep 8
pkill -f devlaunch.Main; sleep 3; pkill -9 -f devlaunch.Main
say "ГОТОВО, процессов игры: $(pgrep -f devlaunch.Main | wc -l | tr -d ' ')"
