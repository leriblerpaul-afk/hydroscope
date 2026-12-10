#!/usr/bin/env bash
# Vérification locale rapide du script d'annotations.
set -euo pipefail
d=$(mktemp -d)
printf 'e: file:///w/app/src/A.kt:3:5 Unresolved reference '"'"'x'"'"'.\n* What went wrong:\nExecution failed for task :app:compileDebugKotlin.\n* Try:\n' > "$d/log"
GITHUB_WORKSPACE=/w python3 "$(dirname "$0")/annotate.py" gradle "$d/log"
