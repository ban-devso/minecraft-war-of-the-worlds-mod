#!/bin/bash
# Перезапуск runServer и одного runClientDev после правок кода. Логи — в $LOGDIR (по умолчанию /tmp).
ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
LOGDIR="${LOGDIR:-/tmp}"
cd "$ROOT" || exit 1
# Клиент и сервер — devlaunch.Main этого проекта; свойство wotw.devshots в командной
# строке не видно, по нему pkill не находил клиент, и старые клиенты копились
python3 -I tools/server/rcon.py stop > /dev/null 2>&1
pkill -f devlaunch.Main; pkill -f "org.gradle.appname=gradlew"
for _ in $(seq 1 40); do pgrep -f "devlaunch.Main" > /dev/null || break; sleep 1; done
pkill -9 -f devlaunch.Main
if [ "$(pgrep -f devlaunch.Main | wc -l)" -gt 0 ]; then echo "не удалось закрыть прежний клиент"; exit 1; fi
./gradlew compileJava -q > /dev/null 2>&1 || { echo "сборка не прошла"; exit 1; }
nohup ./gradlew runServer > "$LOGDIR/wotw-server.log" 2>&1 &
for _ in $(seq 1 60); do python3 -I tools/server/rcon.py list > /dev/null 2>&1 && break; sleep 2; done
[ "$1" = "noclient" ] && exit 0
nohup ./gradlew runClientDev > "$LOGDIR/wotw-client.log" 2>&1 &
for _ in $(seq 1 90); do python3 -I tools/server/rcon.py list 2>/dev/null | grep -q Dev && break; sleep 2; done
python3 -I tools/server/rcon.py list
