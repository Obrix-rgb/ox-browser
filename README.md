# OX Browser

**GeckoView (Mozilla) tabanlı, gizlilik odaklı açık kaynak Android tarayıcısı.**
Chrome tarzı sade arayüz: üstte yuvarlak adres çubuğu, altta ana sayfa · yeni sekme · sekmeler · menü.

Hesap yok · sunucu yok · telemetri yok · bulut senkronizasyonu yok · reklam yok.
Geçmiş, yer imleri, ayarlar ve indirmeler yalnızca cihazda tutulur.

| | |
|---|---|
| Paket | `dev.obrix.ox` |
| Sürüm | 2.9.2 (versionCode 29002) |
| Motor | GeckoView 162 (Mozilla, MPL-2.0) |
| Min / hedef SDK | 26 / 34 (Android 8+) — **arm64-v8a** |
| Lisans | GPL-3.0 (kendi kodu) + MPL-2.0 (GeckoView) |
| APK | ~103 MB (motor gömülü, dexler sıkıştırılmamış) |

## Arayüz (v2.7)

```
┌──────────────────────────────────────────────┐
│  (←  ⚙  google.com                               ↗)  │  yuvarlak adres çubuğu
│  ─────────────────────────────────────────────      │  ilerleme çizgisi
│                                                      │
│              web sayfası  /  başlangıç sayfası       │
│                                                      │
├──────────────────────────────────────────────┤
│    ⌂        ＋        [1]        ⋮             │  ana sayfa · yeni sekme · sekmeler · menü
└──────────────────────────────────────────────┘
```

- **Başlangıç sayfası (yeni sekme)**: yerel Android görünümü — OX logosu, arama kutusu
  (solunda **arama motoru seçici**), 8 kısayol döşemesi (Google, YouTube, Vikipedi, GitHub,
  DuckDuckGo, X, Instagram, Reddit). Web motoruna bağımlı olmadığı için açılışta boş/ beyaz
  ekran kalmaz; tema ile birlikte koyulaşır.
- **Arama motoru**: varsayılan **DuckDuckGo**. Başlangıç sayfasındaki `D` simgesine, menüdeki
  "Arama motoru" satırına ya da Ayarlar'a dokunarak DuckDuckGo / Startpage / Brave / Mojeek /
  Google arasından seçilir. Adres çubuğuna yazılan arama da seçili motorda yapılır.
- **Sekmeler ekranı (IronFox tarzı, iki pencere)**: tam ekran, iki sütunlu **kart ızgarası**.
  Üstte **Normal (n) | Gizli (n)** pencere seçici ve tümünü kapat; ortada seçili pencerenin kartları
  (küçük resim, etkin sekme vurgusu, ✕ ile tek sekme kapatma); altta "Sekme ara" hapı ve mavi **+**
  düğmesi. **+** seçili pencerede sekme açar (Gizli penceresindeyken gizli sekme), çöp kutusu yalnız
  o pencerenin sekmelerini kapatır.
- **Gizli sekmeler**: aktif sekme gizliyken pencereye `FLAG_SECURE` eklenir — ekran görüntüsü,
  ekran kaydı ve son uygulamalar önizlemesi engellenir.
- **İndirilenler ekranı**: başlık satırı ("Tümünü sil"), devam eden indirme kartı (ilerleme),
  her dosya için tür simgesi (PDF/APK/IMG…), ad, boyut, tarih; dokun = aç, ⋮ = Aç / Paylaş / Sil.
- **Alt sayfalar** (bottom sheet): menü, arama motoru, site bilgisi, kalkan listesi, geçmiş,
  yer imleri.
- **Koyu tema**: tüm renkler `values-night` paletinden gelir; sistem koyu moduna otomatik uyar.
  Ayarlar → Görünüm → Tema: Sistem / Açık / Koyu (Android 12+ anında uygular).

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
  BaslangicSayfasi.java         yerel başlangıç sayfası (arama kutusu + motor seçici + kısayollar)
  SekmePaneli.java              IronFox tarzı sekme kartları ekranı
  IndirmelerEkrani.java         indirilenler ekranı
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

- **2.9.2** —
  - **Aşağı çekip yenile (Chrome tarzı)**: sayfa en üstteyken parmağı aşağı çekince sayfa
    yeniden yüklenir. `GeckoSession.ScrollDelegate` ile kaydırma konumu izlenir (`Sekme.scrollY`);
    `icerikKatmani` özel `dispatchTouchEvent` ile parmağı yakalar, GeckoView'a `ACTION_CANCEL`
    yollar (sayfa kaymaz), "↓ Bırakınca yenilenir" → bırakınca `reload()` → "Yenileniyor…"
    (yükleme bitince kendiliğinden kaybolur). Yalnız kaydırılabilir beden sayfalarda ve
    sayfa en üstteyken çalışır; başlangıç sayfası ve yüklenen sayfalarda devre dışı.
  - **Eklentiyi devre dışı bırakıp geri açamama düzeltmesi**: `disable()`/`enable()` asenkron
    sonuç döndürür; önceden `tazele()` hemen çağrılıyordu → `list()` eski durumu (enabled=true)
    döndürüyor, menüde yine "Devre dışı bırak" çıkıyordu, yani eklenti bir türlü etkinleşmiyordu.
    Artık `GeckoResult` tamamlanınca tazelenir (`tazele()` + 900 ms `tazeleGecikmeli()`), hata
    olursa nedeni durum satırında yazar. Kaldırma (`uninstall`) da sonucu bekler.

- **2.9.1** — **İndirme iyileştirmeleri**
  - **Sayfa içi indirme çubuğu**: indirme başlayınca alt çubuğun üstünde ince şerit çıkar —
    `İndiriliyor: dosya.apk · %42 (12.3 MB / 102.7 MB)` + ilerleme çizgisi + **İptal**.
    Bitince `İndirme tamamlandı: dosya [Aç]`, hata olursa `İndirme başarısız: … · neden`
    (15 sn görünür, `Kapat`). Böylece "inmiyor sandığım" durum görünür olur.
  - **Boş sayfa düzeltmesi**: GeckoView bir indirme bağlantısında sayfayı indirme adresine
    götürüp boş bırakabiliyordu; artık indirme başlayınca sayfa **önceki adrese geri döner**
    (`oncekiAdres` / `goBack`).
  - **IOException / yarıda kesilme düzeltmesi**:
    - İndirme başlarken **ön planda `dataSync` servisi** çalışır (`IndirmeServisi`): uygulama
      arka plana geçse bile süreç öldürülmez, GeckoSession'ın yanıt akışı kapanmaz.
    - Akış koparsa/eksik kalırsa adres **doğrudan HTTP(S) ile `Range` başlığı kullanılarak**
      kaldığı yerden (3 denemeye kadar, artan bekleme) yeniden indirilir.
    - İptal edilebilir (`Indirme.iptalEt`), yarım `.parca` dosyası temizlenir, hata nedeni
      hem şeritte hem bildirimde yazar.
- **2.9.0** — **Tor ağı desteği**
  - Ayarlar → **TOR AĞI**: "Tor üzerinden bağlan (Orbot)" anahtarı. Açınca tüm trafik Orbot'un
    SOCKS proxy'si `127.0.0.1:9050` üzerinden Tor'a gider ve `.onion` siteler açılır.
  - GeckoView proxy API'si sunmadığı için Mozilla'nın önerdiği yol kullanılır:
    `GeckoRuntimeSettings.Builder.configFilePath(...)` ile uygulama özelinde YAML
    (`files/tor-gecko-config.yaml`): `network.proxy.type=1`, `socks=127.0.0.1`, `socks_port=9050`,
    `socks_version=5`, `socks_remote_dns=true` (DNS Tor'da), `media.peerconnection.enabled=false`
    (WebRTC sızıntısı yok), ön bellek/ön okuma/HTTP3/TRR/bağlantı testi kapalı.
    Değişiklik **uygulamayı yeniden başlatır** (`Uygulama.yenidenBaslat`).
  - **Orbot entegrasyonu** (`Tor.java`): kurulu mu kontrolü, SOCKS 9050 portu testi,
    `org.torproject.android.intent.action.START` yayını ile başlatma + Orbot'u öne getirme,
    kurulu değilse F-Droid kurulum sayfası. Ayarlar'da "Tor bağlantısını kontrol et",
    "Orbot'u aç / başlat", "Orbot'u kur (F-Droid)" satırları.
  - **Arama:** arama motorlarına **"DuckDuckGo (Tor)"** eklendi — DuckDuckGo'nun onion servisi
    (`duckduckgogg42xjoc72x3sjasowoarfbgcmvfimaftt6twagswzczad.onion`). Tor kapalıyken `.onion`
    adresi açılmaz, bilgi mesajı verilir.
  - Tor açıkken **DoH kapatılır** (DNS Tor'da), güncelleme denetimi de SOCKS üzerinden yapılır.
  - Adres çubuğunda Tor açıkken **🧅** rozeti; menü ve site bilgisi sayfalarında "Tor ağı" satırı.

- **2.8.1** —
  - **İndirilenler ekranı indirme bitince boşalıyordu**: `IndirmelerEkrani.aktifGuncelle` yalnız
    ilerleme kartını gizliyor, dosya listesini yeniden çizmiyordu (ekran "İndirilenler" başlığıyla
    boş kalıyordu; çıkıp geri girince dosya görünüyordu). Artık dosya sayısı değişince ya da
    indirme bitince liste kendiliğinden yeniden çizilir.
  - İndirilenler ekranına **geri oku** eklendi.
  - **Güncelleme her açılışta denetlenir**: `Guncelleme.acilista()` — soğuk açılışta bekleme
    süresine bakmadan arka planda `releases/latest` sorgulanır; "Yeni sürüm: vX → İndir" şeridi
    her uygulama açılışında çıkar. Ekrana dönüşler (onResume) 2 dakikalık aralıkla denetler
    (`ARALIK_MS` 6 saat → 2 dakika). Başarısız denetimlerde zaman damgası yazılmaz → bir sonraki
    açılış hemen tekrar dener.

- **2.8.0** —
  - **Eklentiler gizli sekmede de çalışsın mı?** — iki yerden yönetilir:
    Eklentiler ekranında üstteki **"Gizli sekmede de çalışsın"** anahtarı (tüm eklentilere topluca
    uygulanır + yeni kurulanlar için varsayılan olur) ve her eklentinin menüsündeki
    **"Gizli sekmede çalışsın / çalışmasın"** satırı (tek eklenti için
    `WebExtensionController.setAllowedInPrivateBrowsing`). Gizli izni olan eklentiler listede
    **"Gizli"** rozetiyle görünür. Varsayılan: **kapalı** (özel pencerede eklenti çalışmaz).
  - **Gizliliği artıran yeni ayarlar** (Ayarlar ekranı):
    - **Yerel ağ erişimini engelle (LNA)** — `setLnaEnabled/setLnaBlocking/setLnaBlockTrackers`;
      siteler 192.168.x.x / localhost gibi yerel adreslere (modem, yazıcı, IoT) istek atamaz;
      yerel ağ izin istekleri otomatik reddedilir. Varsayılan: açık.
    - **Güvenli gezinme (Google)** — açıkken adresler Google Safe Browsing'e sorgulanır;
      **gizlilik için varsayılan kapalı** (`SafeBrowsing.NONE`).
    - **DoH sağlayıcısı** seçimi: Quad9 (varsayılan) / Cloudflare / Mullvad
      (`trustedRecursiveResolverUri`).
    - **Uygulama kapanınca geçmişi sil** (varsayılan kapalı).
    - Özel sekmelerde **parmak izi koruması her zaman açık** (`setFingerprintingProtectionPrivateBrowsing`).
    - "Yalnız HTTPS" kapalıyken bile **özel sekmelerde yalnız HTTPS** zorunlu (`HTTPS_ONLY_PRIVATE`).
    - Yeni kurulumlarda koruma düzeyi varsayılanı **"Katı (önerilen)"** yapıldı.
  - **Arayüz**: adres çubuğunda **engellenen izleyici sayacı** (`🛡 N`) — dokununca o sayfanın
    kalkan listesi açılır; Ayarlar ve Eklentiler ekranlarına **geri oku** ve başlık eklendi;
    Yalnız HTTPS açıklaması düzeltildi.

- **2.7.2** —
  - **Güncelleme bildirimi gelmiyordu (2.6.0'dan sonra)**: `Guncelleme.kontrol` yeni sürümü
    `PackageInfo.versionCode` ile karşılaştırıyordu (`2.6.0` → 26000), etiketten çıkarılan kod ise
    sürüm adı şemasından geliyordu (`v2.7.1` → 20701). 20701 > 26000 yanlış olduğu için sonuç
    her zaman "yeni sürüm yok" çıkıyordu ve şerit hiç görünmüyordu.
    Artık karşılaştırma iki tarafta da **sürüm adı** üzerinden yapılır
    (`Guncelleme.yeniVarMi("2.6.0", "v2.7.1")` → true; ayrıştırılamazsa ad farkına düşer).
  - Güncelleme denetimi artık `AnaEkran.onResume`'dan da tetiklenir (6 saatten sık çalışmaz);
    önceden yalnız uygulama açılışında (`Uygulama.onCreate`) yapılıyordu.

- **2.7.1** —
  - **Başka siteye açılan bağlantılar (target=_blank / window.open) uygulamayı kapatmıyor**:
    `onNewSession` GeckoView'a **açılmış** bir `GeckoSession` döndürüyordu; GeckoView ise burada
    *açılmamış* oturum bekler ve açıksa `AssertionError: Must use an unopened GeckoSession
    instance` fırlatır → süreç kapanıyordu. Artık yeni (açılmamış) oturum döndürülür, GeckoView
    onu kendisi açar; uygulama oturumu açıldıktan sonra sekmeye dönüştürüp **öne alır**
    (masaüstü modu ve gizlilik durumu korunur). Hata olursa istek reddedilir, uygulama çalışır.
  - `yeniSekme` artık arka plan seçeneği taşımıyor (eski arka plan yolu GeckoView geri
    çağrımından UI'ye dokunuyordu); geri tuşu/sekme seçimi davranışı aynı.

- **2.7.0** —
  - **Eklentiler ekranı yenilendi** (`EklentiEkrani.java`): üstte **“Firefox Eklentilerini keşfet”**
    kartı — `addons.mozilla.org` sayfasını OX Browser'da açar; altında “Kurulu eklentiler”
    (ikon, ad, sürüm, açıklama, Açık/Kapalı durumu; dokun → Devre dışı/Etkinleştir, Kaldır,
    Ayrıntılar, AMO sayfası), “İndirilen eklenti dosyaları (.xpi)” listesi (dokun → kur),
    “Dosyadan kur (.xpi)” ve “Adresten kur” düğmeleri, “Nasıl kurulur?” açıklaması.
  - **Menüye “Eklenti ekle (Firefox sayfası)”** satırı eklendi → doğrudan AMO'yu açar.
  - **AMO'dan kurulum akışı çalışır hâle geldi**: `addons.mozilla.org`'da “Add to Firefox / İndir”
    → `.xpi` indirilir → “Eklenti indi” bildirimi (dokun → Eklentiler ekranı, kurulum onayı) →
    izin penceresi → eklenti kurulur.
  - **Eklenti kurarken uygulamanın kapanması düzeltildi**: izin penceresi artık
    `WebExtensionController.PromptDelegate` için uygulama düzeyinde tek kez kurulur
    (`EklentiPrompt.java`) ve her zaman o an ön planda olan **canlı** ekrana bağlanır
    (`Ekran.java`). Önceden pencere, kapanmış Eklentiler ekranına bağlıydı (kapanmış ekran
    üzerinde pencere açma → çökme). Kurulum, güncelleme ve ek izin pencerelerinin hepsi
    güvenli; canlı ekran yoksa istek reddedilir, uygulama çalışmaya devam eder.
  - GeckoView geri çağrımları ve tüm iç pencereler artık güvenli sarmalayıcıyla (`uiYap`) çalışır:
    ekran kapandıktan sonra gelen istekler çökme yerine sessizce `ox-son-hata.txt` dosyasına yazılır.

- **2.6.0** —
  - **Sekmeler iki ayrı pencere**: sekmeler ekranında **Normal** ve **Gizli** pencereleri ayrı
    sayfalar olarak ayrıldı (üstte "Normal (n) | Gizli (n)" seçici). Pencere başına sekmeler,
    sayaçlar, "tümünü kapat" ve yeni sekme (+) davranışı; boş pencerede bilgi ekranı.
  - **Menü akıcılığı**: alt sayfa animasyonu ilk kareden itibaren başlar (post/atlama yok),
    donanımlı katmanda kayar; menü satırları yeniden kullanılabilir görünüm (convertView) ile
    çizilir; yer imi/geçmiş artık bellek önbelleğinden okunur (menü açılırken disk erişimi yok).
  - **Uygulama içi güncelleme bildirimi**: sistem bildirimi yerine uygulamanın üstünde ince bir
    şerit çıkar — "Yeni sürüm: vX" **[İndir]** ✕. **İndir** tarayıcıda APK adresini açar, indirme
    tarayıcının indirme yöneticisiyle yapılır. İndikten sonra şerit "OX Browser vX indi"
    **[Kur]** olur; kurulumu kullanıcı APK dosyası üzerinden Android kurulum ekranıyla yapar
    ("İndirilenler" ekranındaki APK satırı da kullanılabilir).

- **2.5.0** —
  - Başlangıç sayfası artık **yerel Android görünümü** (`BaslangicSayfasi.java`): 2.0.0'daki
    `data:` HTML sayfası yüklenmediği için görülen **beyaz ekran** sorunu tümüyle ortadan kalktı.
  - Varsayılan arama motoru **DuckDuckGo**; motor seçici başlangıç sayfası arama kutusunun
    solunda, menüde ve Ayarlar'da; değişiklik anında uygulanır.
  - **Sekmeler ekranı** IronFox tarzı kart ızgarasına dönüştü (`SekmePaneli.java`): tam ekran,
    üst bar (gizli · sayı · tümünü kapat), kartlarda küçük resim, altta arama hapı + **+**.
  - **Gizli sekmede FLAG_SECURE**: ekran görüntüsü / son uygulamalar önizlemesi engellenir.
  - **İndirilenler**: yeni `IndirmelerEkrani` (tür simgesi, boyut, tarih, Aç / Paylaş / Sil,
    "Tümünü sil", devam eden indirme kartı) ve yeniden yazılmış `Indirme` (128 KB tampon,
    her katmanda `catch (Throwable)`, benzersiz dosya adı, `filename*=` desteği, MIME haritası,
    akış yoksa sistem uygulamasıyla açma). PDF/APK indirmelerinde çökme bildirimi giderildi.
  - **Koyu tema**: `values-night` paleti + gece `OxTema`; durum/gezinme çubuğu simgeleri,
    adres çubuğu, alt çubuk, alt sayfalar, sekmeler, indirilenler, ayarlar ve eklentiler
    ekranı koyu modda tam çalışır. Tema tercihi: Sistem / Açık / Koyu.

- **2.0.0** — Chrome tarzı arayüz (yuvarlak adres çubuğu, alt çubuk, alt sayfalar),
  `androidx.startup` ile ProcessLifecycleOwner başlatma (manifest sağlayıcısı),
  yeni bağımlılık çözümleyici (sürüm çakışması + aralık desteği), `androidx.activity`
  dahil edildi, geçmiş yazımı arka planda, çökme günlüğü, sekmeler/masaüstü modu düzeltmeleri.
- **1.0.2** — eksik `androidx.lifecycle` sınıfları ve kütüphane R sınıfları düzeltildi.
- **1.0.0** — ilk sürüm.

## Bilinen sınırlar (2.9.2)

- Kamera/mikrofon ve konum istekleri siteye verilmez.
- Parola kasası/otomatik doldurma yok; parolaları site oturumu tutar.
- Oturum geri yükleme (uygulama kapanınca sekmeler) yok.
- Yalnız arm64-v8a. İndirilenler `Android/data/dev.obrix.ox/files/Download` altında.
- Eklentiler GeckoView'ın desteklediği WebExtension API'leriyle sınırlıdır.
- Tor desteği Orbot uygulamasına dayanır (cihazda ayrı kurulur, 127.0.0.1:9050 SOCKS portu);
  uygulama kendi Tor ikilisini içermez. Tor modu değişince uygulama yeniden başlar.
- addons.mozilla.org sayfasından doğrudan kurulum GeckoView'da yoktur: sayfadaki “Add to Firefox”
  `.xpi` dosyasını indirir, kurulum uygulama içindeki izin penceresiyle yapılır.

## Kaynaklar

- GeckoView: <https://mozilla.github.io/geckoview/>
- GeckoView Maven: <https://maven.mozilla.org/maven2/org/mozilla/geckoview/>
- Eklenti API'si: <https://addons.mozilla.org/>

## Lisans

Kendi kaynak kodu **GNU GPL-3.0** (`LICENSE`). GeckoView ve Mozilla bileşenleri
**MPL-2.0** altındadır; birleşik eser GPL-3.0 + MPL-2.0 uyumludur.
