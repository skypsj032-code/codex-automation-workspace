#!/usr/bin/env bash
# Documents expected anonymous JSON fields (no live network).
set -euo pipefail
root="$(cd -- "$(dirname -- "$0")" && pwd)"
grep -q '"client"' "$root/src/com/church/recordmod/UsageHeartbeat.java"
grep -q '"version"' "$root/src/com/church/recordmod/UsageHeartbeat.java"
grep -q '"day"' "$root/src/com/church/recordmod/UsageHeartbeat.java"
grep -q '"term"' "$root/src/com/church/recordmod/SearchTrends.java"
grep -q 'UsageStatsPolicy.PREF_SEND' "$root/src/com/church/recordmod/SearchTrends.java"
grep -q 'usage_stats_send' "$root/src/com/church/recordmod/UsageStatsPolicy.java"
grep -q '사용 통계 보내기' "$root/src/com/church/recordmod/SettingsActivity.java"
echo "USAGE_STATS_PAYLOAD_QA_PASS"