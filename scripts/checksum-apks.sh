#!/usr/bin/env bash
# Write SHA256SUMS.txt for every APK in the given directory (default: release outputs).
set -euo pipefail
DIR="${1:-app/build/outputs/apk/release}"
if [[ ! -d "$DIR" ]]; then
  echo "No APK directory: $DIR" >&2
  exit 1
fi
mapfile -t apks < <(find "$DIR" -maxdepth 1 -type f -name '*.apk' | sort)
if [[ ${#apks[@]} -eq 0 ]]; then
  echo "No APKs found under $DIR" >&2
  exit 1
fi
(
  cd "$DIR"
  # shellcheck disable=SC2035
  sha256sum *.apk > SHA256SUMS.txt
  echo "Wrote $DIR/SHA256SUMS.txt"
  cat SHA256SUMS.txt
)
