#!/bin/bash
# Кадр из клиента runClientDev: shot.sh <имя> [таймаут, с]. Печатает путь к png.
ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
NAME="$1"
OUT="$ROOT/run-client/screenshots/$NAME.png"
rm -f "$OUT"
printf '%s' "$NAME" > "$ROOT/run-client/devshot.txt"
for _ in $(seq 1 $((${2:-20} * 4))); do
  [ -s "$OUT" ] && sleep 0.3 && echo "$OUT" && exit 0
  sleep 0.25
done
echo "кадр $NAME не получен" >&2
exit 1
