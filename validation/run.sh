#!/usr/bin/env bash
# Starts MySQL 8 in Docker, installs the library locally, and runs every harness against it.
#   ./run.sh          run and leave MySQL up
#   ./run.sh --down   stop and remove the container afterwards
set -uo pipefail
cd "$(dirname "$0")"

docker compose up -d --wait || exit 1
(cd .. && ./mvnw -q -B install -DskipTests) || exit 1

status=0
for h in middleware-boot27 websocket-boot27 coralpay-boot26 indulge-boot34; do
  echo "── $h"
  if (cd "$h" && ../../mvnw -q -B test); then echo "   PASS"; else echo "   FAIL"; status=1; fi
done

[[ "${1:-}" == "--down" ]] && docker compose down -v
exit $status
