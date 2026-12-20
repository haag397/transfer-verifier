#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
mkdir -p tools
tmp=$(mktemp tools/tlc.XXXXXXXX)
trap 'rm -f "$tmp"' EXIT
curl -fsSL --proto '=https' --proto-redir '=https' --max-time 120 \
  https://github.com/tlaplus/tlaplus/releases/download/v1.8.0/tla2tools.jar -o "$tmp"
printf '%s  %s\n' b6cd3c359d6b9f5ee8af6699fb8e0e87606cbbff644954fbe79fd8f4b68da6f7 "$tmp" | shasum -a 256 -c -
mv "$tmp" tools/tla2tools.jar
