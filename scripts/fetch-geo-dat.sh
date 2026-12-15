#!/usr/bin/env bash
# Optional: download geoip.dat / geosite.dat into app assets for offline packaging.
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
OUT="$ROOT/app/src/main/assets/xray-assets"
mkdir -p "$OUT"
curl -fsSL -o "$OUT/geoip.dat" \
  "https://github.com/Loyalsoldier/v2ray-rules-dat/releases/latest/download/geoip.dat"
curl -fsSL -o "$OUT/geosite.dat" \
  "https://github.com/Loyalsoldier/v2ray-rules-dat/releases/latest/download/geosite.dat"
ls -lh "$OUT"
