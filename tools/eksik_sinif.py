#!/usr/bin/env python3
"""Dex sınıf kapanışı denetimi: referans verilen ama hiçbir dex'te/android.jar'da
tanımlı olmayan tipleri listeler (cihazda NoClassDefFoundError'a yol açan eksikler).

Kullanım: python3 tools/eksik_sinif.py [apk-dizini] [android.jar]
"""
import glob
import os
import re
import struct
import sys
import zipfile


def dex_types(path):
    """(tanımlı sınıflar, type_ids) döndürür."""
    d = open(path, "rb").read()
    ncls, cls_off = struct.unpack_from("<I", d, 96)[0], struct.unpack_from("<I", d, 100)[0]
    str_off = struct.unpack_from("<I", d, 60)[0]
    ntyp, typ_off = struct.unpack_from("<I", d, 64)[0], struct.unpack_from("<I", d, 68)[0]

    def string(i):
        so, = struct.unpack_from("<I", d, str_off + i * 4)
        p = so
        ln, sh = 0, 0
        while True:
            b = d[p]
            p += 1
            ln |= (b & 0x7F) << sh
            sh += 7
            if b < 0x80:
                break
        return d[p:p + ln].decode("utf-8", "replace")

    def typ(i):
        return string(struct.unpack_from("<I", d, typ_off + i * 4)[0])

    hepsi = [typ(i) for i in range(ntyp)]
    tanimli = set(typ(struct.unpack_from("<I", d, cls_off + i * 32)[0]) for i in range(ncls))
    return tanimli, hepsi


def main():
    dizin = sys.argv[1] if len(sys.argv) > 1 else "/tmp/apkchk"
    android_jar = sys.argv[2] if len(sys.argv) > 2 else "/opt/sdk/platforms/android-34-ext12/android.jar"

    tanimli, hepsi = set(), set()
    for f in sorted(glob.glob(os.path.join(dizin, "classes*.dex"))):
        t, h = dex_types(f)
        tanimli |= t
        hepsi |= set(h)

    aj = set(n[:-6] for n in zipfile.ZipFile(android_jar).namelist() if n.endswith(".class"))

    def ada(t):
        # Lfoo/bar/Baz; → foo/bar/Baz  (dizi tipleri [L...; ve temel tipler atlanır)
        if not t.startswith("L") or not t.endswith(";"):
            return True
        return t[1:-1] in aj or t in tanimli

    eksik = sorted(t for t in hepsi if not ada(t))
    print("tanımlı sınıf:", len(tanimli), "| tip referansı:", len(hepsi), "| eksik:", len(eksik))
    for t in eksik:
        print("  ", t)


if __name__ == "__main__":
    main()
