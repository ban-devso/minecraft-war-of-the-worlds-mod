#!/bin/bash
# Нажать клавишу в клиенте runClientDev: press.sh <forward|back|attack|use|jump|sneak|cage|view> [тики]
# или повернуть взгляд: press.sh look <yaw> <pitch>
ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
printf '%s %s %s' "$1" "${2:-1}" "$3" > "$ROOT/run-client-mc1.20.1/devinput.txt"
for _ in $(seq 1 40); do [ -f "$ROOT/run-client-mc1.20.1/devinput.txt" ] || exit 0; sleep 0.1; done
echo "нажатие $1 не принято" >&2; exit 1
