# OX Browser

**GeckoView (Mozilla) tabanlı, gizlilik odaklı açık kaynak Android tarayıcısı.**

Hesap yok · sunucu yok · telemetri yok · bulut senkronizasyonu yok · reklam yok.
Geçmiş, yer imleri, ayarlar ve indirmeler yalnızca cihazda tutulur.

| | |
|---|---|
| Paket | `dev.obrix.ox` |
| Motor | GeckoView 162 (Mozilla, MPL-2.0) |
| Min / hedef SDK | 26 / 34 (Android 8+) — **arm64-v8a** |
| Lisans | GPL-3.0 (kendi kodu) + MPL-2.0 (GeckoView) |
| APK | ~103 MB (motor gömülü, dexler sıkıştırılmamış) |

## Özellikler

**Gizlilik ve kalkan**
- İzleyici/parmak izi engelleme: 3 kademe (Standart / Katı / En katı), Enhanced Tracking Protection
- Çerez denetimi: 6 seçenek; varsayılan "bu site + diğer siteleri izole et"
- Çerez yıkama (cookie purging), sorgu parametresi temizleme, bounce-tracking koruması
- Parmak izi koruması (canvas/WebGL/yazı tipi yüzeyleri), Global Privacy Control
- Yalnız HTTPS ve DNS over HTTPS (Quad9)
- Sayfa başına **kalkan sayacı** ve engellenen kaynak listesi (🛡)
- Gizli sekmeler (private browsing): geçmişe yazılmaz, çerezleri ayrı izole

**Tarayıcı**
- Çoklu sekme, sekmeleri uzun basıp kapatma, `target=_blank` → yeni sekme
- Adres çubuğu: arama motoru seçimi (DuckDuckGo, Startpage, Brave, Mojeek, Google)
- İlerleme çubuğu, HTTPS kilit göstergesi, sayfada bul, geri/ileri
- JS `alert/confirm/prompt`, dosya yükleme, site izinleri (izin isteyince sorar)
- Başlangıç sayfası, indirme yöneticisi, indirilenler listesi
- Her şey koyu temalı arayüz; sistem dili Türkçe

**Eklentiler (WebExtensions / .xpi)**
- GeckoView eklenti altyapısı üzerinden `.xpi` kurma (dosyadan veya adresten)
- İzin onay penceresi, listeleme, etkinleştirme/devre dışı bırakma, kaldırma
- uBlock Origin gibi Firefox eklentileri ile uyumlu

**Güncelleme (GitHub Releases)**
- Altı saatte bir (veya elle) `Obrix-rgb/ox-browser` son sürümü denetlenir
- Yeni sürüm varsa bildirim + uygulama içi turuncu çubuk
- "İndir" → **OX Browser'ın kendisi** açılır, APK'yı indirir
- İndirme bitince "Kur" bildirimi çıkar; kullanıcı APK'ya dokunur, Android kurulum
  ekranını onaylar ve uygulama güncellenir

## Derleme

Gradle kullanılmıyor: `aapt2 + javac + D8 + zipalign + apksigner` ile doğrudan derlenir.
GeckoView AAR'ı ve bağımlılıkları Maven'dan indirilip `OX_DEPS` altına açılır.

```sh
# Gereksinimler: JDK 17+, Android SDK (android-34 platformu, build-tools),
#                 aapt2/zipalign/apksigner, python3, unzip, curl
./tools/bagimlilik.sh                 # GeckoView 162 + bağımlılıkları indirir (~150 MB)
./build.sh                            # → /home/agora/APK/OX-Browser-<sürüm>.apk
```

`build.sh` şunları yapar:
1. `tools/manifest.py` — GeckoView AAR manifestindeki içerik süreçlerini (tab0..tab39,
   gpu, rdd, media, clipboard sağlayıcısı) uygulama manifestine gömer
2. `aapt2 compile` / `aapt2 link` — kaynaklar + GeckoView varlıkları (`omni.ja`)
3. `javac` — uygulama kaynakları (GeckoView + 49 bağımlılık kavanozu sınıf yolu)
4. `D8` — çoklu dex (`classes.dex`, `classes2.dex`)
5. `zipalign` + `apksigner` — arm64 `lib/*.so` ve v1/v2/v3 imza

İmza anahtarı `keys/ox.jks` ilk derlemede üretilir (depoya eklenmez).

> Aynı sürümü güncellemek için `app/AndroidManifest.xml` içindeki
> `android:versionName` / `android:versionCode` değerlerini artır
> (şema: `1.2.3` → `10203`), `./build.sh` çalıştır, GitHub Releases'e yükle.

## Yapı

```
app/AndroidManifest.xml         uygulama manifesti (GeckoView bloğu build sırasında eklenir)
app/src/dev/obrix/ox/
  Uygulama.java                 GeckoRuntime + kalkan ayarları
  AnaEkran.java                 tarayıcı arayüzü, sekmeler, paneller, izin/iletişim kutuları
  Ayarlar.java                  cihazda ayar deposu
  AyarlarEkrani.java            ayarlar + veri temizleme
  Depo.java                     yerel geçmiş / yer imleri (JSON)
  Indirme.java                  indirme yöneticisi + APK kurulum bildirimi
  EklentiEkrani.java            WebExtension yöneticisi
  Guncelleme.java               GitHub Releases denetimi
  Bildirim.java                 kanallar, bildirimler
  DosyaSaglayici.java           content:// sağlayıcı (kurulum/paylaşım için)
tools/manifest.py               AAR manifest birleştirici
tools/resolve.py                POM tabanlı bağımlılık çözümleyici
tools/bagimlilik.sh             GeckoView indirme betiği
tools/ikon.py                   uygulama simgeleri
tools/eksik_sinif.py            dex sınıf kapanışı denetimi (eksik bağımlılık avı)
build.sh                        derleme hattı
```

## Gizlilik notları

- Ağ üzerinden yalnızca şunlar yapılır: gezindiğin siteler, (açıksa) DoH sorguları,
  eklenti indirmeleri ve güncelleme denetimi (GitHub API, `User-Agent: OX-Browser-x`).
- GeckoView telemetrisi `notifyTelemetryPrefChanged(false)` ile kapatılır.
- Hiçbir hesap sistemi, kod doğrulama, senkronizasyon veya bulut yedeği yoktur.
- `AndroidManifest.xml` izinleri: `INTERNET`, `ACCESS_NETWORK_STATE`, `ACCESS_WIFI_STATE`,
  `POST_NOTIFICATIONS`, `CAMERA`, `RECORD_AUDIO`, `MODIFY_AUDIO_SETTINGS`, `WAKE_LOCK`,
  `VIBRATE`, `REQUEST_INSTALL_PACKAGES`, `FOREGROUND_SERVICE`.
  (Kamera/mikrofon tarayıcı motoru için tanımlı; site erişimi şu an reddedilir.)

## Sürüm notları

- **1.0.2** — `NoClassDefFoundError: androidx.lifecycle.ProcessLifecycleOwner` (ana süreç)
  giderildi: kök neden, bağımlılık çözümleyicisinin Maven sürüm aralıklarını
  (`lifecycle-common:[2.10.0]`) çözemeyip `androidx.lifecycle.LifecycleOwner/Lifecycle`
  sınıflarını hiç indirmemesiydi. Ayrıca `androidx.core.R$*` gibi kütüphane R sınıfları
  için AAR kaynakları aapt2 link'e katılıyor (`--extra-packages`). Kapanış denetimi:
  `python3 tools/eksik_sinif.py <dex dizini>`.
- **1.0.1** (sorunlu) — `:crashhelper` sürecinde GeckoRuntime kurulması engellendi; ana
  süreçte eksik `LifecycleOwner` yüzünden yine çöküyordu (1.0.2'de düzeltildi).

- **1.0.1** — `Uygulama.onCreate` yalnız ana süreçte çalışır (geçerli): GeckoView'ın
  `:crashhelper` gibi yardımcı süreçleri GeckoRuntime kurmaya çalışıp
  `NoClassDefFoundError: androidx/lifecycle/ProcessLifecycleOwner` ile çökmüyor.
  Dex dosyaları sıkıştırmadan (STORED, 4 bayt hizalı) paketlenir.
- **1.0.0** — ilk sürüm.

## Bilinen sınırlar (1.0.2)

- Kamera/mikrofon ve konum istekleri siteye **verilmez** (izin altyapısı denemesi yok).
- Parola kasası/otomatik doldurma yok; parolaları site oturumu tutar.
- İndirilenler uygulamaya özel klasörde (`Android/data/dev.obrix.ox/files/Download`) tutulur;
  paylaşmak için menüden "İndirilenler" paneli kullanılır.
- Yalnız arm64-v8a. Önbellek/oturum durumu geri yükleme (uygulama kapandıktan sonra sekmeler) yok.
- Eklentiler GeckoView'ın desteklediği WebExtension API'leriyle sınırlıdır (masaüstü
  eklentilerinin bir kısmı çalışmaz).

## Kaynaklar

- GeckoView: <https://mozilla.github.io/geckoview/>
- GeckoView Maven: <https://maven.mozilla.org/maven2/org/mozilla/geckoview/>
- Eklenti API'si: <https://addons.mozilla.org/>

## Lisans

Kendi kaynak kodu **GNU GPL-3.0** (`LICENSE`). GeckoView ve Mozilla bileşenleri
**MPL-2.0** altındadır; birleşik eser GPL-3.0 + MPL-2.0 uyumludur.
