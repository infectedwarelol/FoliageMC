#!/usr/bin/env bash
set -u
container=${SMP_CONTAINER:?}
volume=/var/lib/calagopus-wings/volumes/$container
home_dir=$(cd "$(dirname "$0")" && pwd)
out=${OUT_DIR:-$home_dir/out}
label=${BUILD_LABEL:-FoliageMC}
only=${ONLY:-}
mkdir -p "$out"
password=$(cat "$HOME/rcon.pw")
if [[ -n "${JAR:-}" ]]; then
  docker cp "$JAR" "$container:/home/container/server.jar"
  docker exec -u 0 "$container" chown 997:987 /home/container/server.jar
fi
count=$(python3 -c "import json;print(len(json.load(open('$home_dir/scenarios.json'))))")

restart_server() {
  docker exec "$container" sh -c 'rm -rf /home/container/bench-world/players/data /home/container/bench-world/players/stats /home/container/bench-world/players/advancements /home/container/bench-world/playerdata' >/dev/null 2>&1
  docker stop -t 120 "$container" >/dev/null 2>&1
  for _ in $(seq 1 100); do
    docker inspect -f '{{.State.Status}}' "$container" 2>/dev/null | grep -q running && break
    sleep 3
  done
  for _ in $(seq 1 100); do
    docker logs --since 3m "$container" 2>&1 | grep -q 'Done (' && break
    sleep 3
  done
  sleep 10
}

for index in $(seq 0 $((count - 1))); do
  scenario=$(python3 -c "import json;print(json.dumps(json.load(open('$home_dir/scenarios.json'))[$index]))")
  id=$(python3 -c "import json,sys;print(json.loads(sys.argv[1])['id'])" "$scenario")
  if [[ -n "$only" && ",$only," != *",$id,"* ]]; then continue; fi
  measure=$(python3 -c "import json,sys;d=json.loads(sys.argv[1]);print(int(d['measure']+d['bots']*0.2+60))" "$scenario")
  tag=$(printf '%s-%02d' "$label" "$id")
  echo "$(date -u +%FT%TZ) start $tag"
  restart_server
  [[ -n "${NO_JFR:-}" ]] || docker exec "$container" jcmd 1 JFR.start name=bench settings=profile duration=${measure}s filename=/home/container/foliagebench/$tag.jfr >/dev/null 2>&1
  ( while docker exec "$container" true 2>/dev/null; do
      echo "$(date +%s) $(docker stats --no-stream --format '{{.CPUPerc}} {{.MemUsage}}' "$container") disk=$(docker exec "$container" du -sm /home/container 2>/dev/null | cut -f1)"
      sleep 5
    done ) > "$out/$tag.stats" &
  stats_pid=$!
  started_before=$(docker inspect -f "{{.State.StartedAt}}" "$container")
  timeout $((measure + 600)) docker run --rm --name smp-bench-driver --user 997:987 --network container:$container \
    -e RCON_PASSWORD="$password" -e GAME_PORT=25569 -e SCENARIO="$scenario" \
    -e RESULTS_FILE=/home/container/foliagebench/campaign-$label.jsonl \
    -e BOT_PACKETS=/home/container/foliagebench/packets.json \
    -v "$volume":/home/container -w /home/container/foliagebench node:lts-slim \
    node benchmarks/scripts/campaign-driver.js > "$out/$tag.driver.log" 2>&1 || echo "driver exit $?" >> "$out/$tag.driver.log"
  docker rm -f smp-bench-driver >/dev/null 2>&1
  [[ "$(docker inspect -f "{{.State.StartedAt}}" "$container")" != "$started_before" ]] && echo "server restarted during $tag" | tee "$out/$tag.restarted"
  docker exec "$container" jcmd 1 JFR.stop name=bench >/dev/null 2>&1
  sleep 5
  kill $stats_pid 2>/dev/null
  docker cp "$container:/home/container/foliagebench/$tag.jfr" "$out/$tag.jfr" >/dev/null 2>&1 && docker exec "$container" rm -f "foliagebench/$tag.jfr"
  docker logs --since 30m "$container" 2>&1 | grep -c 'not responded' > "$out/$tag.watchdog"
  docker logs --since 30m "$container" 2>&1 | grep -A25 'not responded' | head -400 > "$out/$tag.watchdog.txt"
  python3 "$home_dir/analyze.py" "$out" "$tag" > "$out/$tag.summary.json" 2>"$out/$tag.analyze.err"
  echo "$(date -u +%FT%TZ) done $tag"
done
docker cp "$container:/home/container/foliagebench/campaign-$label.jsonl" "$out/campaign-$label.jsonl" >/dev/null 2>&1
echo CAMPAIGN-DONE
