#!/usr/bin/env python3
"""OX Browser — GeckoView AAR manifestini uygulama manifestine gömer.

Gradle kullanmıyoruz; bu yüzden AAR'ın <application> altındaki servis/sağlayıcı
bildirimleri (içerik süreçleri: tab0..tab39, gpu, rdd, media ...) elle birleştirilir.
"""
import os
import re
import sys

KOK = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
AAR_MANIFEST = os.environ.get("GECKOVIEW_MANIFEST", "/home/agora/ox-deps/gv/AndroidManifest.xml")
SABLON = os.path.join(KOK, "app", "AndroidManifest.xml")
CIKTI = sys.argv[1] if len(sys.argv) > 1 else os.path.join(KOK, "yap", "AndroidManifest.xml")

def uygulama_ic(metin: str) -> str:
    i = metin.find("<application")
    if i < 0:
        raise SystemExit("AAR manifestte <application> yok")
    i = metin.find(">", i) + 1
    j = metin.rfind("</application>")
    return metin[i:j]

def main():
    aar = open(AAR_MANIFEST, encoding="utf-8").read()
    ic = uygulama_ic(aar)
    # AAR manifesti kendi paket adıyla yazılmış: ${applicationId} yer tutucusu
    # aapt2 tarafından doldurulmaz; uygulama paket adını elle koyuyoruz.
    ic = ic.replace("${applicationId}", "dev.obrix.ox")
    # tools: namespace AAR manifestinde tanımlı; kök etikete ekle
    sablon = open(SABLON, encoding="utf-8").read()
    if "xmlns:tools" not in sablon:
        sablon = sablon.replace("<manifest ", '<manifest xmlns:tools="http://schemas.android.com/tools" ', 1)
    if "<!--GECKOVIEW-->":
        pass
    else:
        raise SystemExit("şablon içinde <!--GECKOVIEW--> işaretçisi yok")
    sablon = sablon.replace("<!--GECKOVIEW-->", ic)
    os.makedirs(os.path.dirname(CIKTI), exist_ok=True)
    with open(CIKTI, "w", encoding="utf-8") as f:
        f.write(sablon)
    print("manifest yazıldı:", CIKTI, "(%d bayt)" % len(sablon))

if __name__ == "__main__":
    main()
