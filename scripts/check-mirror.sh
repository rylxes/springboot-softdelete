#!/usr/bin/env bash
# Fails if softdelete-spring-boot2 and softdelete-spring-boot3 differ beyond javax <-> jakarta,
# except in the files that are Hibernate-version specific by design.
set -euo pipefail
cd "$(dirname "$0")/.."

ALLOWED=(
  "main/java/com/github/rylxes/softdelete/support/HibernateCompat.java"
  "main/java/com/github/rylxes/softdelete/support/SoftDeleteDeleteEventListener.java"
  "main/resources/META-INF/spring.factories"
)

status=0
files=$( (cd softdelete-spring-boot2/src && find . -type f; cd ../../softdelete-spring-boot3/src && find . -type f) | sed 's#^\./##' | sort -u)
for f in $files; do
  skip=false
  for a in "${ALLOWED[@]}"; do [[ "$f" == "$a" ]] && skip=true; done
  $skip && continue
  b2="softdelete-spring-boot2/src/$f"; b3="softdelete-spring-boot3/src/$f"
  if [[ ! -f "$b2" || ! -f "$b3" ]]; then
    echo "only in one module: $f"; status=1; continue
  fi
  if ! diff -q <(sed 's/jakarta\./javax./g' "$b3") "$b2" >/dev/null; then
    echo "differs: $f"; diff <(sed 's/jakarta\./javax./g' "$b3") "$b2" | head -20; status=1
  fi
done
[[ $status -eq 0 ]] && echo "Boot 2 and Boot 3 modules mirror each other."
exit $status
