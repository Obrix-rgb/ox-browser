#!/bin/sh
# OX Browser derleme hattı — Gradle yok: aapt2 + javac + D8(r8.jar) + zipalign + apksigner.
# GeckoView AAR'ı ve bağımlılıkları /home/agora/ox-deps altında hazır bekler (resolve.py).
set -e
cd "$(dirname "$0")"

ANDROID_JAR=${ANDROID_JAR_PATH:-/opt/sdk/platforms/android-34-ext12/android.jar}
R8_JAR=${R8_JAR:-/opt/and/r8.jar}
DEPS=${OX_DEPS:-/home/agora/ox-deps}
GV="$DEPS/gv"
AAPT2=$(command -v aapt2)
ZIPALIGN=$(command -v zipalign)
APKSIGNER=$(command -v apksigner)

SURUM=$(sed -n 's/.*android:versionName="\([^"]*\)".*/\1/p' app/AndroidManifest.xml | head -1)
KOD=$(sed -n 's/.*android:versionCode="\([^"]*\)".*/\1/p' app/AndroidManifest.xml | head -1)
CIKTI=${1:-/home/agora/APK/OX-Browser-$SURUM.apk}

if [ ! -d "$GV" ]; then
  echo "!! GeckoView AAR ayıklanmamış: $GV"
  echo "   -> /home/agora/ox-deps içinde geckoview-arm64-v8a-*.aar unzip edilmeli"
  exit 1
fi

rm -rf yap
mkdir -p yap/compiled yap/gen yap/classes yap/dex yap/stage yap/libclasses yap/assets

echo "==> manifest (GeckoView alt süreçleri ekleniyor)"
python3 tools/manifest.py yap/AndroidManifest.xml

echo "==> aapt2 compile"
"$AAPT2" compile --dir app/res -o yap/compiled/res.zip

echo "==> kütüphane kaynakları (R sınıfları için)"
# androidx.* kodu kendi R$id / R$string sınıflarına başvurur; Gradle bunları
# otomatik üretir. Elle derlemede her AAR'ın res/'i link'e katılıp
# --extra-packages ile R sınıfları üretilir.
LIBRES=""
EXTRA=""
for a in "$DEPS"/libs/*.aar; do
  [ -f "$a" ] || continue
  n=$(basename "$a" .aar)
  pkg=$(unzip -p "$a" AndroidManifest.xml 2>/dev/null | sed -n 's/.*package="\([^"]*\)".*/\1/p' | head -1)
  if unzip -l "$a" 2>/dev/null | grep -q ' res/'; then
    mkdir -p "yap/libres/$n"
    unzip -q -o "$a" 'res/*' -d "yap/libres/$n" 2>/dev/null || true
    if [ -d "yap/libres/$n/res" ]; then
      "$AAPT2" compile --dir "yap/libres/$n/res" -o "yap/libres/$n.zip" || {
        echo "!! kütüphane kaynağı derlenemedi: $n"
        exit 1
      }
      LIBRES="$LIBRES yap/libres/$n.zip"
      if [ -n "$pkg" ]; then EXTRA="$EXTRA --extra-packages $pkg"; fi
    fi
  fi
done

if [ -d "$GV/res" ]; then
  "$AAPT2" compile --dir "$GV/res" -o "yap/libres/geckoview.zip" 2>/dev/null && LIBRES="$LIBRES yap/libres/geckoview.zip"
  EXTRA="$EXTRA --extra-packages org.mozilla.geckoview"
fi

echo "==> aapt2 link"
cp -r "$GV/assets/." yap/assets/
if [ -d app/assets ]; then cp -r app/assets/. yap/assets/; fi
# shellcheck disable=SC2086
"$AAPT2" link \
  -o yap/base.apk \
  -I "$ANDROID_JAR" \
  --manifest yap/AndroidManifest.xml \
  -A yap/assets \
  --java yap/gen \
  --min-sdk-version 26 \
  --target-sdk-version 34 \
  --version-code "$KOD" \
  --version-name "$SURUM" \
  --auto-add-overlay \
  $EXTRA \
  $LIBRES \
  yap/compiled/res.zip

echo "==> kütüphane sınıfları (AAR → classes.jar)"
CP="$ANDROID_JAR:$GV/classes.jar"
mkdir -p yap/libjar
for a in "$DEPS"/libs/*.jar; do
  [ -f "$a" ] || continue
  CP="$CP:$a"
done
for a in "$DEPS"/libs/*.aar; do
  [ -f "$a" ] || continue
  n=$(basename "$a" .aar)
  if unzip -l "$a" 2>/dev/null | grep -q ' classes.jar$'; then
    unzip -p "$a" classes.jar > "yap/libjar/$n.jar"
    CP="$CP:yap/libjar/$n.jar"
  fi
done

echo "==> javac"
find app/src yap/gen -name '*.java' > yap/kaynaklar.txt
set +e
javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -classpath "$CP" \
  -d yap/classes @yap/kaynaklar.txt > yap/javac.log 2>&1
JAVAC_KOD=$?
set -e
grep -v "^Note:" yap/javac.log | head -60 || true
if [ "$JAVAC_KOD" -ne 0 ]; then
  echo "!! javac başarısız (kod $JAVAC_KOD) — yap/javac.log"
  exit 1
fi
for c in AnaEkran AyarlarEkrani EklentiEkrani EklentiPrompt Ekran IndirmelerEkrani Uygulama Guncelleme Indirme Depo Ayarlar Bildirim DosyaSaglayici Ui AltSayfa Cokme BaslangicSayfasi SekmePaneli Tor IndirmeServisi; do
  if [ ! -f "yap/classes/dev/obrix/ox/$c.class" ]; then
    echo "!! eksik sınıf: $c"
    exit 1
  fi
done

echo "==> d8"
find yap/classes -name '*.class' > yap/siniflar.txt
echo "$GV/classes.jar" >> yap/siniflar.txt
for a in "$DEPS"/libs/*.jar yap/libjar/*.jar; do
  [ -f "$a" ] && echo "$a" >> yap/siniflar.txt
done
set +e
java -Xmx3800m -cp "$R8_JAR" com.android.tools.r8.D8 --release --min-api 26 \
  --lib "$ANDROID_JAR" --output yap/dex @yap/siniflar.txt > yap/d8.log 2>&1
D8_KOD=$?
set -e
tail -20 yap/d8.log || true
if [ "$D8_KOD" -ne 0 ]; then
  echo "!! d8 başarısız (kod $D8_KOD) — yap/d8.log"
  exit 1
fi
ls -lh yap/dex

echo "==> paketle"
cp yap/base.apk yap/unsigned.apk
# dex dosyaları sıkıştırılmadan (STORED) ve 4 baytlık hizalanmış olmalı — ART doğrudan mmap eder
( cd yap/dex && zip -q -X -0 ../unsigned.apk *.dex )
mkdir -p yap/stage/lib/arm64-v8a
cp "$GV"/jni/arm64-v8a/*.so yap/stage/lib/arm64-v8a/
( cd yap/stage && zip -q -X -r ../unsigned.apk lib )

"$ZIPALIGN" -p -f 4 yap/unsigned.apk yap/aligned.apk

echo "==> imzala"
mkdir -p keys
if [ ! -f keys/ox.jks ]; then
  keytool -genkeypair -v -keystore keys/ox.jks \
    -storepass oxbrowser2026 -keypass oxbrowser2026 -alias oxbrowser \
    -keyalg RSA -keysize 2048 -validity 10950 \
    -dname "CN=OX Browser, OU=OX, O=Obrix, L=Adana, C=TR" 2>&1 | tail -3
fi

mkdir -p "$(dirname "$CIKTI")"
"$APKSIGNER" sign --ks keys/ox.jks --ks-pass pass:oxbrowser2026 \
  --key-pass pass:oxbrowser2026 --ks-key-alias oxbrowser \
  --v1-signing-enabled true --v2-signing-enabled true --v3-signing-enabled true \
  --out "$CIKTI" yap/aligned.apk

"$APKSIGNER" verify --print-certs "$CIKTI" | head -4
echo
echo "APK: $CIKTI"
ls -lh "$CIKTI" | awk '{print "boyut:", $5}'
sha256sum "$CIKTI"
