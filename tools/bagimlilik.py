#!/usr/bin/env python3
"""OX Browser — GeckoView bağımlılık çözümleyici (Gradle yok, POM tabanlı).

- Kök listesindeki her bağımlılığı ve geçişli bağımlılıklarını POM'lardan okur
- Sürüm çakışmalarını "en yüksek sürüm kazanır" kuralıyla çözer (Gradle gibi)
- JAR/AAR dosyalarını OX_DEPS/libs altına indirir
- Sınıf içermeyen kavanozları ve çakışan sınıfları raporlar

Kullanım: python3 tools/bagimlilik.py [--denetle]
"""
import io
import os
import re
import sys
import urllib.request
import xml.etree.ElementTree as ET
import zipfile

REPOS = [
    "https://dl.google.com/dl/android/maven2/",
    "https://maven.mozilla.org/maven2/",
    "https://repo1.maven.org/maven2/",
]
OX_DEPS = os.environ.get("OX_DEPS", "/home/agora/ox-deps")
OUT = os.path.join(OX_DEPS, "libs")
NS = {"m": "http://maven.apache.org/POM/4.0.0"}
PROP = re.compile(r"\$\{([^}]+)\}")

# GeckoView 162 (geckoview-arm64-v8a) POM'unun istediği sürümler + elle eklenenler
ROOTS = [
    ("org.jetbrains.kotlin", "kotlin-stdlib", "2.4.21"),
    ("androidx.annotation", "annotation", "1.11.0"),
    ("androidx.annotation", "annotation-experimental", "1.6.0"),
    ("androidx.collection", "collection", "1.7.0"),
    ("androidx.core", "core", "1.19.1"),
    ("androidx.core", "core-viewtree", "1.0.0"),
    ("androidx.lifecycle", "lifecycle-common", "2.11.0"),
    ("androidx.lifecycle", "lifecycle-process", "2.11.0"),
    ("androidx.lifecycle", "lifecycle-runtime-android", "2.10.0"),
    ("androidx.arch.core", "core-common", "2.2.0"),
    ("androidx.arch.core", "core-runtime", "2.2.0"),
    ("androidx.startup", "startup-runtime", "1.1.1"),
    ("androidx.profileinstaller", "profileinstaller", "1.4.0"),
    ("androidx.tracing", "tracing", "1.2.0"),
    ("androidx.activity", "activity", "1.2.4"),
    ("androidx.annotation", "annotation-jvm", "1.11.0"),
    ("androidx.collection", "collection-jvm", "1.7.0"),
    ("androidx.lifecycle", "lifecycle-common-jvm", "2.11.0"),
    ("com.google.android.gms", "play-services-fido", "21.3.1"),
    ("org.yaml", "snakeyaml", "2.2"),
    ("androidx.media3", "media3-common", "1.11.1"),
    ("androidx.media3", "media3-datasource", "1.11.1"),
    ("androidx.media3", "media3-decoder", "1.11.1"),
    ("androidx.media3", "media3-exoplayer", "1.11.1"),
    ("androidx.media3", "media3-exoplayer-hls", "1.11.1"),
    ("com.google.guava", "guava", "33.3.1-android"),
    ("org.jetbrains.kotlinx", "kotlinx-coroutines-core", "1.9.0"),
    ("org.jetbrains.kotlinx", "kotlinx-coroutines-android", "1.9.0"),
]
SKIP = {
    ("com.google.guava", "listenablefuture"),   # sınıfı guava içinde de var → çakışma
    ("androidx.annotation", "annotation"),      # KMP sarmalayıcı: sınıflar annotation-jvm'de
    ("androidx.collection", "collection"),      # KMP sarmalayıcı
    ("androidx.lifecycle", "lifecycle-common"), # KMP sarmalayıcı
    ("org.jetbrains.kotlinx", "kotlinx-coroutines-core"),  # KMP sarmalayıcı
    ("org.jetbrains.kotlin", "kotlin-stdlib-jdk7"),
    ("org.jetbrains.kotlin", "kotlin-stdlib-jdk8"),
    ("org.jetbrains.kotlin", "kotlin-stdlib-common"),
}

_pom_cache = {}


def fetch(url, timeout=90):
    req = urllib.request.Request(url, headers={"User-Agent": "ox-browser-build"})
    with urllib.request.urlopen(req, timeout=timeout) as r:
        return r.read()


def pom_load(g, a, v):
    key = (g, a, v)
    if key in _pom_cache:
        return _pom_cache[key]
    sonuc = None
    for repo in REPOS:
        try:
            data = fetch(repo + "%s/%s/%s/%s-%s.pom" % (g.replace(".", "/"), a, v, a, v))
            sonuc = ET.fromstring(data)
            break
        except Exception:
            continue
    _pom_cache[key] = sonuc
    return sonuc


def prop_map(root):
    p = {}
    par = root.find("m:parent", NS)
    if par is not None:
        pg = par.findtext("m:groupId", "", NS).strip()
        pa = par.findtext("m:artifactId", "", NS).strip()
        pv = par.findtext("m:version", "", NS).strip()
        if pg and pa and pv:
            pr = pom_load(pg, pa, pv)
            if pr is not None:
                for e in pr.findall("m:properties/*", NS):
                    p[e.tag.split("}")[1]] = (e.text or "").strip()
    for e in root.findall("m:properties/*", NS):
        p[e.tag.split("}")[1]] = (e.text or "").strip()
    p.setdefault("project.version", root.findtext("m:version", "", NS) or "")
    p.setdefault("project.groupId", root.findtext("m:groupId", "", NS) or "")
    p.setdefault("project.artifactId", root.findtext("m:artifactId", "", NS) or "")
    p.setdefault("project.parent.version", pv if par is not None else p.get("project.version", ""))
    return p


def subst(s, p):
    if not s:
        return s
    for _ in range(4):
        yeni = PROP.sub(lambda m: p.get(m.group(1), m.group(0)), s)
        if yeni == s:
            break
        s = yeni
    return s.strip()


def range_fix(v):
    """Maven sürüm aralığı: "[2.10.0]" → "2.10.0"."""
    if not v:
        return v
    v = v.strip()
    if v and (v[0] in "[("):
        parcalar = [x for x in re.split(r"[,()\[\]]", v) if x.strip()]
        return parcalar[-1].strip() if parcalar else v
    return v


def deps_of(root):
    p = prop_map(root)
    mg = {}
    dm = root.find("m:dependencyManagement/m:dependencies", NS)
    if dm is not None:
        for d in dm.findall("m:dependency", NS):
            g = subst(d.findtext("m:groupId", "", NS), p)
            a = subst(d.findtext("m:artifactId", "", NS), p)
            v = range_fix(subst(d.findtext("m:version", "", NS), p))
            if g and a and v:
                mg[(g, a)] = v
    out = []
    for d in root.findall("m:dependencies/m:dependency", NS):
        g = subst(d.findtext("m:groupId", "", NS), p)
        a = subst(d.findtext("m:artifactId", "", NS), p)
        v = range_fix(subst(d.findtext("m:version", "", NS), p)) or mg.get((g, a))
        sc = (d.findtext("m:scope", "", NS) or "compile").strip()
        opt = (d.findtext("m:optional", "", NS) or "").strip()
        if sc in ("test", "provided", "system") or opt == "true":
            continue
        if g and a and v:
            out.append((g, a, v))
    return out


def surum_anahtari(v):
    parca = re.split(r"[.\-+_]", v)
    return [int(x) if x.isdigit() else 0 for x in parca] + [0] * 4


def surum_buyuk(a, b):
    ka, kb = surum_anahtari(a), surum_anahtari(b)
    n = max(len(ka), len(kb))
    ka += [0] * (n - len(ka))
    kb += [0] * (n - len(kb))
    for x, y in zip(ka, kb):
        if x != y:
            return x > y
    return a > b


def coz():
    """Geçişli kapamayı toplar; her (g,a) için en yüksek sürüm seçilir."""
    surumler = {}
    islenen = set()

    def ekle(dep):
        g, a, v = dep
        if (g, a) in SKIP or (g, a) in [("org.mozilla.geckoview", "x")]:
            return
        if g == "org.mozilla.geckoview":
            return
        eski = surumler.get((g, a))
        if eski is None or surum_buyuk(v, eski):
            surumler[(g, a)] = v

    for d in ROOTS:
        ekle(d)

    while True:
        yeni = False
        for (g, a), v in list(surumler.items()):
            if (g, a) in islenen:
                continue
            islenen.add((g, a))
            pom = pom_load(g, a, v)
            if pom is None:
                print("!! POM bulunamadı: %s:%s:%s" % (g, a, v))
                continue
            for dep in deps_of(pom):
                eski = surumler.get((dep[0], dep[1]))
                if eski is None:
                    ekle(dep)
                    yeni = True
                elif surum_buyuk(dep[2], eski):
                    ekle(dep)
                    islenen.discard((dep[0], dep[1]))
                    yeni = True
        if not yeni:
            break
    return surumler


def indir(g, a, v):
    os.makedirs(OUT, exist_ok=True)
    for ext in ("jar", "aar"):
        hedef = os.path.join(OUT, "%s-%s.%s" % (a, v, ext))
        if os.path.exists(hedef) and os.path.getsize(hedef) > 0:
            return hedef
        for repo in REPOS:
            try:
                url = repo + "%s/%s/%s/%s-%s.%s" % (g.replace(".", "/"), a, v, a, v, ext)
                data = fetch(url)
                with open(hedef, "wb") as f:
                    f.write(data)
                print("  %s:%s:%s [%s] %d KB" % (g, a, v, ext, len(data) // 1024))
                return hedef
            except Exception:
                continue
    print("  !! indirilemedi: %s:%s:%s" % (g, a, v))
    return None


def siniflari_oku(yol):
    """JAR veya AAR içindeki .class yollarını döndürür."""
    try:
        z = zipfile.ZipFile(yol)
    except Exception:
        return set()
    if yol.endswith(".jar"):
        return set(n for n in z.namelist() if n.endswith(".class"))
    if "classes.jar" in z.namelist():
        try:
            zz = zipfile.ZipFile(io.BytesIO(z.read("classes.jar")))
            return set(n for n in zz.namelist() if n.endswith(".class"))
        except Exception:
            return set()
    return set()


def denetle():
    """Aynı sınıfı tanımlayan iki kavanoz var mı? Varsa çakışma listesi."""
    sahip = {}
    for ad in sorted(os.listdir(OUT)):
        if not (ad.endswith(".jar") or ad.endswith(".aar")):
            continue
        for s in siniflari_oku(os.path.join(OUT, ad)):
            sahip.setdefault(s, []).append(ad)
    cakisma = {s: l for s, l in sahip.items() if len(l) > 1}
    return cakisma


def main():
    denetleme = "--denetle" in sys.argv
    if not denetleme:
        print("==> bağımlılık kapaması çözülüyor")
        surumler = coz()
        print("==> %d bağımlılık indiriliyor → %s" % (len(surumler), OUT))
        for (g, a), v in sorted(surumler.items()):
            indir(g, a, v)
        # sınıf içermeyen (KMP sarmalayıcı / boş) kavanozları ayır
        for ad in sorted(os.listdir(OUT)):
            if ad.endswith(".jar") and len(siniflari_oku(os.path.join(OUT, ad))) == 0:
                os.makedirs(os.path.join(OX_DEPS, "bos"), exist_ok=True)
                os.replace(os.path.join(OUT, ad), os.path.join(OX_DEPS, "bos", ad))
                print("  boş kavanoz ayrıldı:", ad)
    cakisma = denetle()
    if cakisma:
        print("!! çakışan sınıflar:", len(cakisma))
        for s in list(cakisma)[:20]:
            print("   ", s, cakisma[s])
    else:
        print("==> sınıf çakışması yok, bağımlılıklar hazır:", OUT)
    print("==> kavanoz sayısı:", len([x for x in os.listdir(OUT) if x.endswith((".jar", ".aar"))]))


if __name__ == "__main__":
    main()
