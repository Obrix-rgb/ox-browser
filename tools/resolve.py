#!/usr/bin/env python3
"""GeckoView AAR için POM tabanlı basit bağımlılık çözümleyici (Gradle yok)."""
import os, re, sys, urllib.request, xml.etree.ElementTree as ET

REPOS = [
    "https://maven.mozilla.org/maven2/",
    "https://dl.google.com/dl/android/maven2/",
    "https://repo1.maven.org/maven2/",
]
OUT = os.environ.get("OX_DEPS", "/home/agora/ox-deps") + "/libs"
os.makedirs(OUT, exist_ok=True)
NS = {"m": "http://maven.apache.org/POM/4.0.0"}
seen = {}
prop_re = re.compile(r"\$\{([^}]+)\}")

def fetch(url, dest=None):
    req = urllib.request.Request(url, headers={"User-Agent": "ox-browser-build"})
    with urllib.request.urlopen(req, timeout=60) as r:
        data = r.read()
    if dest:
        with open(dest, "wb") as f:
            f.write(data)
    return data

def pom_path(g, a, v):
    return f"{g.replace('.', '/')}/{a}/{v}/{a}-{v}.pom"

def load_pom(g, a, v):
    for repo in REPOS:
        try:
            data = fetch(repo + pom_path(g, a, v))
            return ET.fromstring(data)
        except Exception:
            continue
    print(f"  !! POM yok: {g}:{a}:{v}")
    return None

def props_of(root):
    p = {}
    for e in root.findall("m:properties/*", NS):
        p[e.tag.split('}')[1]] = (e.text or "").strip()
    for e in root.findall(".//m:dependencyManagement/m:dependencies/m:dependency", NS):
        pass
    return p

def subst(s, p):
    if s is None: return s
    def r(m):
        return p.get(m.group(1), m.group(0))
    for _ in range(3):
        s2 = prop_re.sub(r, s)
        if s2 == s: break
        s = s2
    return s

def deps_of(root, p):
    out = []
    mg = {}
    dm = root.find("m:dependencyManagement/m:dependencies", NS)
    if dm is not None:
        for d in dm.findall("m:dependency", NS):
            g = subst(d.findtext("m:groupId", None, NS), p)
            a = subst(d.findtext("m:artifactId", None, NS), p)
            v = subst(d.findtext("m:version", None, NS), p)
            if g and a and v: mg[(g, a)] = v
    for d in root.findall("m:dependencies/m:dependency", NS):
        g = subst(d.findtext("m:groupId", None, NS), p)
        a = subst(d.findtext("m:artifactId", None, NS), p)
        v = subst(d.findtext("m:version", None, NS), p)
        sc = (d.findtext("m:scope", None, NS) or "compile").strip()
        opt = (d.findtext("m:optional", None, NS) or "").strip()
        ex = d.find("m:exclusions", NS)
        if sc in ("test", "provided", "system") or opt == "true": continue
        if not v: v = mg.get((g, a))
        if g and a and v:
            out.append((g, a, v))
    return out

# guava zaten ListenableFuture sınıfını içerir; ikisi birlikte "defined multiple times" hatası verir
ATLA = {("com.google.guava", "listenablefuture")}


def normalize(v):
    """Maven sürüm aralığı: "[2.10.0]" → "2.10.0"."""
    if not v:
        return v
    v = v.strip()
    if v.startswith("[") or v.startswith("("):
        parcalar = [x for x in re.split(r"[,()\[\]]", v) if x.strip()]
        v = parcalar[-1].strip() if parcalar else v
    return v


def resolve(g, a, v, depth=0):
    if (g, a) in ATLA:
        return
    key = (g, a)
    if key in seen: return
    v = normalize(v)
    root = load_pom(g, a, v)
    if root is None:
        return
    seen[key] = v
    p = props_of(root)
    # parent properties
    par = root.find("m:parent", NS)
    if par is not None:
        pg = subst(par.findtext("m:groupId", None, NS), p)
        pa = subst(par.findtext("m:artifactId", None, NS), p)
        pv = subst(par.findtext("m:version", None, NS), p)
        for k, val in p.items():
            if k == "project.version": continue
        p.setdefault("project.version", v)
        p.setdefault("project.groupId", g)
        p.setdefault("project.artifactId", a)
    p.setdefault("project.version", v); p.setdefault("project.groupId", g); p.setdefault("project.artifactId", a)

    # artifact indir
    ext = None
    for e in ("jar", "aar"):
        for repo in REPOS:
            try:
                url = repo + f"{g.replace('.', '/')}/{a}/{v}/{a}-{v}.{e}"
                data = fetch(url)
                name = f"{a}-{v}.{e}"
                with open(os.path.join(OUT, name), "wb") as f: f.write(data)
                print(f"{'  '*depth}{g}:{a}:{v} [{e}] {len(data)//1024}K")
                ext = e
                break
            except Exception:
                continue
        if ext: break
    if not ext:
        print(f"{'  '*depth}!! indirilemedi: {g}:{a}:{v}")

    for (dg, da, dv) in deps_of(root, p):
        if dg in ("org.mozilla.geckoview",): continue
        resolve(dg, da, dv, depth+1)

if __name__ == "__main__":
    for spec in sys.argv[1:]:
        g, a, v = spec.split(":")
        resolve(g, a, v)
    print("toplam:", len(seen))
