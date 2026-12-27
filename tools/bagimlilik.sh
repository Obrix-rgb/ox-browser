#!/bin/sh
# GeckoView AAR + bağımlılıklarını indirir ve OX_DEPS altına açar.
#   ./tools/bagimlilik.sh            (varsayılan: /home/agora/ox-deps)
#   OX_DEPS=$HOME/ox-deps ./tools/bagimlilik.sh
set -e
cd "$(dirname "$0")/.."
GECKOVIEW_SURUM=${GECKOVIEW_SURUM:-162.0.20261218144139}
OX_DEPS=${OX_DEPS:-/home/agora/ox-deps}
mkdir -p "$OX_DEPS"

if [ ! -f "$OX_DEPS/geckoview-arm64-v8a-$GECKOVIEW_SURUM.aar" ]; then
  echo "==> GeckoView indiriliyor: $GECKOVIEW_SURUM"
  curl -sS -m 900 -o "$OX_DEPS/geckoview-arm64-v8a-$GECKOVIEW_SURUM.aar" \
    "https://maven.mozilla.org/maven2/org/mozilla/geckoview/geckoview-arm64-v8a/$GECKOVIEW_SURUM/geckoview-arm64-v8a-$GECKOVIEW_SURUM.aar"
fi

if [ ! -d "$OX_DEPS/gv" ]; then
  echo "==> AAR açılıyor"
  mkdir -p "$OX_DEPS/gv"
  ( cd "$OX_DEPS/gv" && unzip -q -o "../geckoview-arm64-v8a-$GECKOVIEW_SURUM.aar" )
fi

echo "==> GeckoView bağımlılıkları (POM) indiriliyor"
OX_DEPS="$OX_DEPS" python3 tools/resolve.py \
  org.jetbrains.kotlin:kotlin-stdlib:2.4.21 \
  androidx.annotation:annotation:1.11.0 \
  androidx.annotation:annotation-experimental:1.6.0 \
  androidx.collection:collection:1.7.0 \
  androidx.core:core:1.19.1 \
  androidx.lifecycle:lifecycle-common:2.11.0 \
  androidx.arch.core:core-common:2.2.0 \
  androidx.lifecycle:lifecycle-process:2.11.0 \
  com.google.android.gms:play-services-fido:21.3.1 \
  org.yaml:snakeyaml:2.2 \
  androidx.media3:media3-common:1.11.1 \
  androidx.media3:media3-datasource:1.11.1 \
  androidx.media3:media3-decoder:1.11.1 \
  androidx.media3:media3-exoplayer:1.11.1 \
  androidx.media3:media3-exoplayer-hls:1.11.1

echo "==> tamam: $OX_DEPS"
