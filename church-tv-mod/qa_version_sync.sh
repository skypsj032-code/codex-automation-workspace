#!/usr/bin/env bash
set -euo pipefail
root="$(cd -- "$(dirname -- "$0")" && pwd)"
props="$root/logosbox_version.properties"
test -f "$props"

version_code="$(grep -E '^versionCode=' "$props" | cut -d= -f2- | tr -d '[:space:]')"
version_name="$(grep -E '^versionName=' "$props" | cut -d= -f2- | tr -d '[:space:]')"
test -n "$version_code" && test -n "$version_name"

grep -q "getProperty('versionCode')" "$root/wear/build.gradle" || {
  echo "wear/build.gradle must read versionCode from logosbox_version.properties" >&2
  exit 1
}
grep -q "logosbox_version.properties" "$root/patch.py" || {
  echo "patch.py must load logosbox_version.properties" >&2
  exit 1
}

python3 - "$props" "$root/patch.py" <<'PY'
import re, sys
from pathlib import Path

props_path, patch_path = map(Path, sys.argv[1:3])
props = {}
for line in props_path.read_text(encoding="utf-8").splitlines():
    line = line.strip()
    if not line or line.startswith("#"):
        continue
    key, _, val = line.partition("=")
    props[key.strip()] = val.strip()
code, name = props["versionCode"], props["versionName"]
patch = patch_path.read_text(encoding="utf-8")
for token in ("VERSION_CODE", "VERSION_NAME", "logosbox_version.properties"):
    if token not in patch:
        raise SystemExit(f"patch.py missing expected token: {token}")
if not re.search(r"VERSION_CODE\s*,\s*VERSION_NAME\s*=\s*_load_logosbox_version", patch):
    raise SystemExit("patch.py must assign VERSION_CODE/VERSION_NAME from _load_logosbox_version()")
print(f"version sync OK: {name} ({code})")
PY