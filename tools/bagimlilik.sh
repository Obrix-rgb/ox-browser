#!/bin/sh
# OX Browser — GeckoView AAR'ı ve bağımlılıklarını indirir, OX_DEPS altına açar.
#   ./tools/bagimlilik.sh                 (varsayılan: /home/agora/ox-deps)
#   OX_DEPS=$HOME/ox-deps ./tools/bagimlilik.sh
set -e
cd "$(dirname "$0")/.."
GECKOVIEW_SURUM=${GECKOVIEW_SURUM:-162.0.20261218144139}
OX_DEPS=${OX_DEPS:-/home/agora/ox-deps}
mkdir -p "$OX_DEPS"

if [ ! -f "$OX_DEPS/geckoview-arm64-v8a-$GECKOVIEW_SURUM.aar" ]; then
  echo "==> GeckoView indiriliyor: $GECKOVIEW_SURUM (~90 MB)"
  curl -sS -m 1200 -o "$OX_DEPS/geckoview-arm64-v8a-$GECKOVIEW_SURUM.aar" \
    "https://maven.mozilla.org/maven2/org/mozilla/geckoview/geckoview-arm64-v8a/$GECKOVIEW_SURUM/geckoview-arm64-v8a-$GECKOVIEW_SURUM.aar"
fi

if [ ! -d "$OX_DEPS/gv" ]; then
  echo "==> AAR açılıyor"
  mkdir -p "$OX_DEPS/gv"
  ( cd "$OX_DEPS/gv" && unzip -q -o "../geckoview-arm64-v8a-$GECKOVIEW_SURUM.aar" )
fi

OX_DEPS="$OX_DEPS" python3 tools/bagimlilik.py

echo "==> tamam: $OX_DEPS"
