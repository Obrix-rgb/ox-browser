# OX Browser

**GeckoView (Mozilla) tabanlı, gizlilik odaklı açık kaynak Android tarayıcısı.**
Chrome tarzı sade arayüz: üstte yuvarlak adres çubuğu, altta ana sayfa · yeni sekme · sekmeler · menü.

Hesap yok · sunucu yok · telemetri yok · bulut senkronizasyonu yok · reklam yok.
Geçmiş, yer imleri, ayarlar ve indirmeler yalnızca cihazda tutulur.

| | |
|---|---|
| Paket | `dev.obrix.ox` |
| Sürüm | 2.0.0 (versionCode 20000) |
| Motor | GeckoView 162 (Mozilla, MPL-2.0) |
| Min / hedef SDK | 26 / 34 (Android 8+) — **arm64-v8a** |
| Lisans | GPL-3.0 (kendi kodu) + MPL-2.0 (GeckoView) |
| APK | ~103 MB (motor gömülü, dexler sıkıştırılmamış) |

## Arayüz (v2 — Chrome düzeni)

```
┌──────────────────────────────────────────────┐
│  (←  ⚙  google.com                               ↗)  │  yuvarlak adres çubuğu
│  ─────────────────────────────────────────────      │  ilerleme çizgisi
│                                                      │
│                    web sayfası                       │
│                                                      │
├──────────────────────────────────────────────┤
│    ⌂        ＋        [1]        ⋮             │  ana sayfa · yeni sekme · sekmeler · menü
└──────────────────────────────────────────────┘
```

- **Adres çubuğu**: geri, site ayarları (kalkan/site bilgisi), adres/arama, paylaş.
  Alan adı kalın, yol gri; dokununca tam adres seçilir.
- **Ana sayfa**: OX logosu ve kısayol döşemeleri (Google, YouTube, Vikipedi, GitHub, DuckDuckGo, X, Instagram, Reddit).
- **Alt çubuk**: ana sayfa, yeni sekme, sekme sayacı (sekmeler sayfası), menü.
- **Gizli sekme**: koyu başlık/alt çubuk + koyu başlangıç sayfası.
- **Alt sayfalar** (bottom sheet): menü, sekmeler, geçmiş, yer imleri, indirilenler, site bilgisi, kalkan listesi.
- Açık/koyu sistem çubukları sayfa moduna göre otomatik ayarlanır, tam ekran video desteklenir.

## Özellikler

**Gizlilik ve kalkan**
- İzleyici/parmak izi engelleme: 3 kademe (Standart / Katı / En katı), Enhanced Tracking Protection
- Çerez denetimi: 6 seçenek; varsayılan "bu site + diğer siteleri izole et"
- Çerez yıkama (isteğe bağlı), sorgu parametresi temizleme, bounce-tracking koruması
- Parmak izi koruması, Global Privacy Control, Yalnız HTTPS, DNS over HTTPS (Quad9)
- Sayfa başına **kalkan sayacı** ve engellenen kaynak listesi (adres çubuğu → site bilgisi → Kalkan)
- Gizli sekmeler: geçmişe yazılmaz, çerezler ayrı izole; "site verilerini temizle"

**Tarayıcı**
- Çoklu sekme, `target=_blank` arka planda yeni sekme, sekme kapatma, sekmeler sayfası
- Adres çubuğu: arama motoru seçimi (Google, DuckDuckGo, Startpage, Brave, Mojeek)
- İlerleme çizgisi, HTTPS bilgisi, sayfada bul, masaüstü sitesi, ileri/geri, yenile
- JS `alert/confirm/prompt`, dosya yükleme, site izinleri (izin isteyince sorar)
- İndirme yöneticisi + indirilenler sayfası, paylaş, başlangıç sayfası

**Eklentiler (WebExtensions / .xpi)**
- GeckoView eklenti altyapısı üzerinden `.xpi` kurma (dosyadan veya adresten)
- İzin onay penceresi, listeleme, etkinleştirme/devre dışı bırakma, kaldırma

**Güncelleme (GitHub Releases)**
- 6 saatte bir (veya menüden elle) `Obrix-rgb/ox-browser` son sürümü denetlenir
- "İndir" → OX Browser'ın kendisi açılır, APK'yı indirir → "Kur" bildirimi → kullanıcı kurar

## Derleme

Gradle yok: `aapt2 + javac + D8 + zipalign + apksigner` ile doğrudan derlenir.

```sh
./tools/bagimlilik.sh     # GeckoView 162 AAR + 47 bağımlılık → /home/agora/ox-deps
./build.sh                # → /home/agora/APK/OX-Browser-<sürüm>.apk
```

`build.sh` adımları:
1. `tools/manifest.py` — GeckoView AAR manifestindeki içerik süreçlerini (tab0..39, gpu, rdd,
   media, clipboard) uygulama manifestine gömer (89 servis)
2. `aapt2 compile/link` — kendi kaynakları + GeckoView varlıkları (`omni.ja`) + **kütüphane
   kaynakları** (`--extra-packages` ile `androidx.core.R$id` gibi R sınıfları üretilir)
3. `javac` — uygulama kaynakları (GeckoView + 47 bağımlılık kavanozu sınıf yolu)
4. `D8` — çoklu dex (`classes.dex`, `classes2.dex`, içerik referansları doğrulanır)
5. `zipalign` + `apksigner` — arm64 `lib/*.so`, dexler STORED, v1/v2/v3 imza
6. `tools/eksik_sinif.py` — dex sınıf kapanışı: referans verilen ama tanımlı olmayan tip var mı?

### Bağımlılık çözümleyici (`tools/bagimlilik.py`)

- Kök listeden başlar, POM'ları okur, geçişli bağımlılıkları toplar
- Sürüm çakışmasını "en yüksek sürüm kazanır" kuralıyla çözer
- Maven sürüm aralıklarını normalleştirir (`lifecycle-common:[2.10.0]` → `2.10.0`)
- Sınıf içermeyen (KMP sarmalayıcı) kavanozları `ox-deps/bos/` altına ayırır
- Aynı sınıfı tanımlayan iki kavanozu raporlar (D8 "defined multiple times" hatasını önler)

### Manifest'teki kritik nokta

GeckoView çalışma zamanı `androidx.lifecycle.ProcessLifecycleOwner` kullanır. Bu sınıf
`androidx.startup.InitializationProvider` + meta-data ile başlatılır; manifest'te
`ProcessLifecycleInitializer` meta-data'sı **olmak zorundadır** (yoksa çalışma zamanı
ya sınıfı bulamaz ya da "cannot be initialized lazily" hatası verir).

Ayrıca `Uygulama.onCreate` yalnız ana süreçte çalışır (`/proc/self/cmdline` kontrolü):
GeckoView'ın `:crashhelper_…`, `:gpu`, `:tab…` gibi yardımcı süreçleri de
`Application.onCreate` çağırır; orada `GeckoRuntime.create` çağırmak çökertir.

## Yapı

```
app/AndroidManifest.xml         uygulama manifesti (GeckoView bloğu build sırasında eklenir)
app/res/drawable/ic_*.xml       Material ikonları (vektör)
app/res/values/                 renkler + açık tema (Theme.Material.Light.NoActionBar)
app/src/dev/obrix/ox/
  Uygulama.java                 GeckoRuntime + kalkan ayarları + çökme günlüğü
  AnaEkran.java                 Chrome tarzı arayüz: adres çubuğu, alt çubuk, alt sayfalar, izin/prompt
  AltSayfa.java                 alt sayfa (bottom sheet) bileşeni
  Ui.java                       dp/renk/ikon/yuvarlak zemin yardımcıları
  Cokme.java                    yakalanmamış istisna günlüğü (Ayarlar → Son çökme)
  Ayarlar.java                  cihazda ayar deposu (varsayılanlar)
  AyarlarEkrani.java            ayarlar + veri temizleme + son çökme kaydı
  Depo.java                     yerel geçmiş / yer imleri (JSON)
  Indirme.java                  indirme yöneticisi + APK kurulum bildirimi
  EklentiEkrani.java            WebExtension yöneticisi
  Guncelleme.java               GitHub Releases denetimi
  Bildirim.java                 kanallar, bildirimler
  DosyaSaglayici.java           content:// sağlayıcı
tools/manifest.py               GeckoView AAR manifest birleştirici
tools/bagimlilik.py             POM tabanlı bağımlılık çözümleyici
tools/bagimlilik.sh             GeckoView indirme betiği
tools/eksik_sinif.py            dex sınıf kapanışı denetimi
tools/ikon.py                   uygulama simgeleri
build.sh                        derleme hattı
```

## Sürüm notları

- **2.0.0** — Chrome tarzı arayüz (yuvarlak adres çubuğu, alt çubuk, alt sayfalar),
  `androidx.startup` ile ProcessLifecycleOwner başlatma (manifest sağlayıcısı),
  yeni bağımlılık çözümleyici (sürüm çakışması + aralık desteği), `androidx.activity`
  dahil edildi, geçmiş yazımı arka planda, çökme günlüğü, sekmeler/masaüstü modu düzeltmeleri.
- **1.0.2** — eksik `androidx.lifecycle` sınıfları ve kütüphane R sınıfları düzeltildi.
- **1.0.0** — ilk sürüm.

## Bilinen sınırlar (2.0.0)

- Kamera/mikrofon ve konum istekleri siteye verilmez.
- Parola kasası/otomatik doldurma yok; parolaları site oturumu tutar.
- Oturum geri yükleme (uygulama kapanınca sekmeler) yok.
- Yalnız arm64-v8a. İndirilenler `Android/data/dev.obrix.ox/files/Download` altında.
- Eklentiler GeckoView'ın desteklediği WebExtension API'leriyle sınırlıdır.

## Kaynaklar

- GeckoView: <https://mozilla.github.io/geckoview/>
- GeckoView Maven: <https://maven.mozilla.org/maven2/org/mozilla/geckoview/>
- Eklenti API'si: <https://addons.mozilla.org/>

## Lisans

Kendi kaynak kodu **GNU GPL-3.0** (`LICENSE`). GeckoView ve Mozilla bileşenleri
**MPL-2.0** altındadır; birleşik eser GPL-3.0 + MPL-2.0 uyumludur.
