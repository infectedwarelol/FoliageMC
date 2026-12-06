#!/usr/bin/env bash
set -euo pipefail

usage() {
  echo "usage: run-scenario.sh <server-jar> <work-dir> <scenario: entities|split|players|idle> [count] [seconds]" >&2
  exit 2
}

[[ $# -ge 3 ]] || usage
server_jar=$(realpath "$1")
work_dir=$2
scenario=$3
load_count=${4:-500}
measure_seconds=${5:-60}
java_bin=${JAVA_BIN:-java}
heap=${HEAP:-4G}
port=${PORT:-25599}
script_dir=$(cd "$(dirname "$0")" && pwd)
bot_dir=$(cd "$script_dir/../bot" && pwd)

mkdir -p "$work_dir"
work_dir=$(realpath "$work_dir")
cd "$work_dir"
cp "$server_jar" server.jar
if [[ -n "${WORLD_TEMPLATE:-}" ]]; then
  for world in "$WORLD_TEMPLATE"/world*; do
    [[ -d "$world" ]] && cp -a "$world" .
  done
  find . -name session.lock -delete
fi
echo eula=true > eula.txt
printf 'online-mode=false\nserver-port=%s\nlevel-seed=12345\nview-distance=6\nsimulation-distance=6\nspawn-protection=0\nwhite-list=false\nenforce-whitelist=false\nspawn-monsters=false\nspawn-animals=false\nmax-players=1000\n' "$port" > server.properties
rm -f console.in server.log
mkfifo -m600 console.in
if [[ -n "${REGION_THREADS:-}" ]]; then
  mkdir -p config
  printf 'threaded-regions:\n  threads: %s\n' "$REGION_THREADS" > config/paper-global.yml
fi

exec 3<>console.in
"$java_bin" -Xms"$heap" -Xmx"$heap" -XX:+UseG1GC -Xlog:gc:file=gc.log:uptime \
  -XX:StartFlightRecording=filename=profile.jfr,settings=profile,dumponexit=true \
  -jar server.jar --nogui <&3 > server.log 2>&1 &
server_pid=$!

console() { printf '%s\n' "$*" >&3; }

until grep -q "Done (" server.log; do
  kill -0 "$server_pid" 2>/dev/null || { echo "server exited before ready" >&2; exit 1; }
  sleep 1
done

if [[ ! -f "$work_dir/packets.json" ]]; then
  echo "packets.json missing in $work_dir; generate it with --reports" >&2
fi

console "whitelist off"
console "gamerule mob_griefing false"
console "gamerule max_entity_cramming 0"

build_pen() {
  local center_x=$1
  console "forceload add $((center_x - 32)) -32 $((center_x + 32)) 32"
  sleep 5
  console "fill $((center_x - 20)) 120 -20 $((center_x + 20)) 120 20 minecraft:stone"
  console "fill $((center_x - 21)) 121 -21 $((center_x + 21)) 124 21 minecraft:glass hollow"
  console "fill $((center_x - 20)) 121 -20 $((center_x + 20)) 124 20 minecraft:air"
}

summon_cows() {
  local center_x=$1 total=$2
  local side spawned=0
  side=$(awk -v n="$total" 'BEGIN { s = int(sqrt(n)); if (s * s < n) s++; print s }')
  for ((i = 0; i < side && spawned < total; i++)); do
    for ((j = 0; j < side && spawned < total; j++)); do
      x=$(awk -v c="$center_x" -v i="$i" -v s="$side" 'BEGIN { printf "%.2f", c - 19 + i * 38 / s }')
      z=$(awk -v j="$j" -v s="$side" 'BEGIN { printf "%.2f", -19 + j * 38 / s }')
      console "summon minecraft:cow $x 121 $z"
      spawned=$((spawned + 1))
    done
  done
}

build_pen 0
console "setworldspawn 0 121 0"
sleep 3

bot_pid=""
case "$scenario" in
  entities)
    summon_cows 0 "$load_count"
    ;;
  split)
    build_pen 4000
    sleep 3
    summon_cows 0 $((load_count / 2))
    summon_cows 4000 $((load_count - load_count / 2))
    ;;
  players)
    BOT_PACKETS="$work_dir/packets.json" BOT_PORT="$port" BOT_COUNT="$load_count" BOT_RADIUS=15 \
      BOT_DURATION=$((measure_seconds + 30)) node "$bot_dir/bot.js" > bots.json 2> bots.err &
    bot_pid=$!
    ;;
  idle) ;;
  *) usage ;;
esac

sleep 20
start_epoch=$(date +%s)
sleep "$measure_seconds"
console "tps"
console "foliagemc regions"
console "foliagemc status"
sleep 3
end_epoch=$(date +%s)
echo "{\"scenario\":\"$scenario\",\"count\":$load_count,\"measureStart\":$start_epoch,\"measureEnd\":$end_epoch}" > window.json

if [[ -n "$bot_pid" ]]; then wait "$bot_pid" || true; fi
console "stop"
for _ in $(seq 1 120); do kill -0 "$server_pid" 2>/dev/null || break; sleep 1; done
if kill -0 "$server_pid" 2>/dev/null; then
  echo "server did not stop within 120s" >&2
  kill "$server_pid"
  exit 1
fi
exec 3>&-
echo "done: $work_dir"
