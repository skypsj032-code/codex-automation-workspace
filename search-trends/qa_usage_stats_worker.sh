#!/usr/bin/env bash
set -euo pipefail
root="$(cd -- "$(dirname -- "$0")" && pwd)"
cd "$root"
node --test worker.test.mjs
echo "WORKER_USAGE_STATS_QA_PASS"