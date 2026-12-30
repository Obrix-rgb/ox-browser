package dev.obrix.ox;

import android.app.Application;
import android.content.Context;
import android.content.Intent;

import java.io.File;

import org.mozilla.geckoview.ContentBlocking;
import org.mozilla.geckoview.GeckoRuntime;
import org.mozilla.geckoview.GeckoRuntimeSettings;

/**
 * OX Browser — GeckoView tabanlı, gizlilik odaklı tarayıcı (v2).
 *
 * Uygulama içinde hesap, sunucu, telemetri ve bulut yoktur; tüm veriler cihazda kalır.
 * GeckoView çalışma zamanı yalnız ana süreçte kurulur (yardımcı süreçlerde değil).
 */
public class Uygulama extends Application {

    /** GeckoView çalışma zamanı (tek örnek, uygulama boyunca yaşar). */
    public static GeckoRuntime calismaZamani;

    /** Çalışma zamanı kurulamazsa hata metni (AnaEkran bunu gösterir). */
    public static String hata;

    /** Bu süreç uygulamanın ana süreci mi? (GeckoView'ın :crashhelper gibi ek süreçleri hariç) */
    public static boolean anaSurecMi(Context c) {
        String surec = surecAdi();
        if (surec == null || surec.isEmpty()) return true;
        return surec.equals(c.getPackageName());
    }

    private static String surecAdi() {
        try {
            java.io.FileInputStream in = new java.io.FileInputStream("/proc/self/cmdline");
            byte[] b = new byte[256];
            int n = in.read(b);
            in.close();
            if (n <= 0) return "";
            int son = 0;
            while (son < n && b[son] != 0) son++;
            return new String(b, 0, son, java.nio.charset.StandardCharsets.UTF_8).trim();
        } catch (Throwable e) {
            return "";
        }
    }

    @Override
    public void onCreate() {
        super.onCreate();
        // GeckoView'ın crash helper gibi yardımcı süreçlerinde Application.onCreate de çağrılır.
        // O süreçlerde GeckoView çalışma zamanı kurulmaz (kurulursa açılışta çöker).
        if (!anaSurecMi(this)) return;

        Cokme.kur(this);
        Ayarlar.baslat(this);
        temaUygula(this);
        Bildirim.kanallariOlustur(this);

        // androidx.lifecycle.ProcessLifecycleOwner: GeckoView çalışma zamanı bunu kullanır.
        // Normalde InitializationProvider (AndroidManifest) tarafından başlatılır; yine de
        // elle tetiklemek zararsızdır ve sağlamlık sağlar.
        try {
            androidx.startup.AppInitializer.getInstance(this)
                    .initializeComponent(androidx.lifecycle.ProcessLifecycleInitializer.class);
        } catch (Throwable ignored) {
        }

        try {
            // Tor modu: tüm trafik Orbot'un SOCKS proxy'si üzerinden gider.
            // GeckoView proxy API'si sunmadığı için Mozilla'nın önerdiği yol olan
            // YAML yapılandırma dosyası (configFilePath) kullanılır.
            final boolean tor = Ayarlar.tor();
            GeckoRuntimeSettings.Builder sb = new GeckoRuntimeSettings.Builder()
                    .javaScriptEnabled(true)
                    .remoteDebuggingEnabled(false)
                    .webFontsEnabled(true)
                    .globalPrivacyControlEnabled(Ayarlar.gpc())
                    .fissionEnabled(true)
                    .extensionsProcessEnabled(true)
                    .extensionsWebAPIEnabled(true)
                    .loginAutofillEnabled(false)
                    .creditCardSecurityCodeEnabled(false)
                    .aboutConfigEnabled(false)
                    .translationsOfferPopup(false)
                    .webManifest(false)
                    .isolatedProcessEnabled(true)
                    .appZygoteProcessEnabled(true)
                    // Tor açıkken DoH kullanılmaz: DNS sorguları Tor'un kendi çözümleyicisiyle yapılır
                    .trustedRecursiveResolverMode(tor || !Ayarlar.doh()
                            ? GeckoRuntimeSettings.TRR_MODE_OFF : GeckoRuntimeSettings.TRR_MODE_FIRST)
                    .trustedRecursiveResolverUri(Ayarlar.dohUri())
                    // Yerel ağ erişimi koruması: siteler 192.168.x.x, localhost gibi adreslere
                    // istek atamaz. Tracker'lara giden yerel istekler de engellenir.
                    .setLnaEnabled(Ayarlar.lnaEngelle())
                    .setLnaBlocking(true)
                    .setLnaBlockTrackers(true)
                    .allowInsecureConnections(Ayarlar.httpsOnly()
                            ? GeckoRuntimeSettings.HTTPS_ONLY : GeckoRuntimeSettings.HTTPS_ONLY_PRIVATE)
                    .contentBlocking(kalkanAyarlari());
            // Tor açıkken: proxy + WebRTC kapalı + DNS ön bellek yok + HTTP/3 kapalı YAML'i
            sb.configFilePath(tor ? torYapilandirmasi(this) : "");
            GeckoRuntimeSettings ayar = sb.build();

            calismaZamani = GeckoRuntime.create(this, ayar);
            // GeckoView telemetrisi kapalı — hiçbir kullanım verisi dışarı gitmez.
            calismaZamani.notifyTelemetryPrefChanged(false);
            calismaZamani.getSettings().setFingerprintingProtection(Ayarlar.parmakIzi());
            calismaZamani.getSettings().setBaselineFingerprintingProtection(Ayarlar.parmakIzi());
            // Gizli sekmelerde parmak izi koruması HER ZAMAN açık.
            calismaZamani.getSettings().setFingerprintingProtectionPrivateBrowsing(true);

            // Eklenti izin pencereleri (kurulum / güncelleme / ek izin): uygulama düzeyinde,
            // her zaman o an ön planda olan canlı ekrana bağlanır — kapanmış ekran çökmesi olmaz.
            EklentiPrompt.kur();
        } catch (Throwable t) {
            hata = t.getClass().getSimpleName() + ": " + t.getMessage();
        }

        Guncelleme.acilista(this);
    }

    /**
     * Tor modu için GeckoView YAML yapılandırmasını yazar ve dosya yolunu döndürür.
     *
     * İçerik:
     *  - network.proxy.type = 1 (elle), socks = 127.0.0.1:9050, socks_version 5
     *  - socks_remote_dns = true  → DNS de Tor üzerinden çözülür (IP sızıntısı yok)
     *  - media.peerconnection.enabled = false → WebRTC gerçek IP'yi sızdırmasın
     *  - ön bellek/ön okuma/HTTP3/TRR/bağlantı testi kapatılır (sızıntı ve gereksiz trafik olmasın)
     */
    static String torYapilandirmasi(Context c) {
        try {
            File f = new File(c.getFilesDir(), "tor-gecko-config.yaml");
            String y = "prefs:\n"
                    + "  network.proxy.type: 1\n"
                    + "  network.proxy.socks: \"127.0.0.1\"\n"
                    + "  network.proxy.socks_port: 9050\n"
                    + "  network.proxy.socks_version: 5\n"
                    + "  network.proxy.socks_remote_dns: true\n"
                    + "  media.peerconnection.enabled: false\n"
                    + "  network.dns.disablePrefetch: true\n"
                    + "  network.prefetch-next: false\n"
                    + "  network.predictor.enabled: false\n"
                    + "  network.http.speculative-parallel-limit: 0\n"
                    + "  network.trr.mode: 5\n"
                    + "  network.http.http3.enabled: false\n"
                    + "  network.captive-portal-service.enabled: false\n"
                    + "  browser.search.suggest.enabled: false\n";
            java.io.FileOutputStream o = new java.io.FileOutputStream(f);
            o.write(y.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            o.close();
            return f.getAbsolutePath();
        } catch (Throwable e) {
            Cokme.kaydet(e);
            return "";
        }
    }

    /** Uygulamayı yeniden başlatır (Tor modu gibi açılışta okunan ayarlar için). */
    public static void yenidenBaslat(Context c) {
        try {
            Intent i = c.getPackageManager().getLaunchIntentForPackage(c.getPackageName());
            if (i != null) {
                i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
                c.startActivity(i);
            }
        } catch (Throwable ignored) {
        }
        try {
            android.os.Process.killProcess(android.os.Process.myPid());
        } catch (Throwable ignored) {
        }
        Runtime.getRuntime().exit(0);
    }

    /**
     * Tema tercihini uygular: sistem / açık / koyu.
     * Android 12+ (API 31) setApplicationNightMode; daha eskide sistem ayarı geçerlidir.
     */
    public static void temaUygula(Context c) {
        try {
            if (android.os.Build.VERSION.SDK_INT >= 31) {
                android.app.UiModeManager um =
                        (android.app.UiModeManager) c.getSystemService(Context.UI_MODE_SERVICE);
                if (um != null) {
                    int t = Ayarlar.tema();
                    int mod;
                    if (t == Ayarlar.TEMA_ACIK) mod = android.app.UiModeManager.MODE_NIGHT_NO;
                    else if (t == Ayarlar.TEMA_KOYU) mod = android.app.UiModeManager.MODE_NIGHT_YES;
                    else mod = android.app.UiModeManager.MODE_NIGHT_AUTO;
                    um.setApplicationNightMode(mod);
                }
            }
        } catch (Throwable ignored) {
        }
    }

    /** Ayarlara göre izleme engelleme yapılandırması. */
    public static ContentBlocking.Settings kalkanAyarlari() {
        int katman = Ayarlar.gizlilik();
        int antiTakip = Ayarlar.antiTracking(katman);
        return new ContentBlocking.Settings.Builder()
                .antiTracking(antiTakip)
                .enhancedTrackingProtectionLevel(katman == Ayarlar.GIZLILIK_STANDART
                        ? ContentBlocking.EtpLevel.DEFAULT : ContentBlocking.EtpLevel.STRICT)
                .enhancedTrackingProtectionCategory(antiTakip)
                .cookieBehavior(Ayarlar.cerez())
                .cookieBehaviorPrivateMode(ContentBlocking.CookieBehavior.ACCEPT_NON_TRACKERS)
                .cookiePurging(Ayarlar.cerezTemizle())
                .queryParameterStrippingEnabled(true)
                .queryParameterStrippingPrivateBrowsingEnabled(true)
                .bounceTrackingProtectionMode(
                        ContentBlocking.BounceTrackingProtectionMode.BOUNCE_TRACKING_PROTECTION_MODE_ENABLED)
                .strictSocialTrackingProtection(true)
                .emailTrackerBlockingPrivateMode(true)
                .safeBrowsing(Ayarlar.safeBrowsing()
                        ? ContentBlocking.SafeBrowsing.DEFAULT : ContentBlocking.SafeBrowsing.NONE)
                .build();
    }

    /** Değişen ayarları çalışan GeckoView'a uygular. */
    public static void ayarlariUygula() {
        if (calismaZamani == null) return;
        GeckoRuntimeSettings s = calismaZamani.getSettings();
        ContentBlocking.Settings cb = kalkanAyarlari();
        s.getContentBlocking()
                .setAntiTracking(cb.getAntiTrackingCategories())
                .setEnhancedTrackingProtectionLevel(cb.getEnhancedTrackingProtectionLevel())
                .setEnhancedTrackingProtectionCategory(cb.getEnhancedTrackingProtectionCategory())
                .setCookieBehavior(cb.getCookieBehavior())
                .setCookieBehaviorPrivateMode(cb.getCookieBehaviorPrivateMode())
                .setCookiePurging(cb.getCookiePurging())
                .setQueryParameterStrippingEnabled(cb.getQueryParameterStrippingEnabled())
                .setQueryParameterStrippingPrivateBrowsingEnabled(cb.getQueryParameterStrippingPrivateBrowsingEnabled())
                .setBounceTrackingProtectionMode(cb.getBounceTrackingProtectionMode())
                .setStrictSocialTrackingProtection(cb.getStrictSocialTrackingProtection())
                .setEmailTrackerBlockingPrivateBrowsing(
                        cb.getEmailTrackerBlockingPrivateBrowsingEnabled() != null
                                && cb.getEmailTrackerBlockingPrivateBrowsingEnabled())
                .setSafeBrowsing(cb.getSafeBrowsingCategories());
        s.setFingerprintingProtection(Ayarlar.parmakIzi());
        s.setBaselineFingerprintingProtection(Ayarlar.parmakIzi());
        s.setGlobalPrivacyControl(Ayarlar.gpc());
        // Ayarlar kapalı olsa bile özel sekmelerde yalnız HTTPS
        s.setAllowInsecureConnections(Ayarlar.httpsOnly()
                ? GeckoRuntimeSettings.HTTPS_ONLY : GeckoRuntimeSettings.HTTPS_ONLY_PRIVATE);
        boolean tor = Ayarlar.tor();
        s.setTrustedRecursiveResolverMode(tor || !Ayarlar.doh()
                ? GeckoRuntimeSettings.TRR_MODE_OFF : GeckoRuntimeSettings.TRR_MODE_FIRST);
        s.setTrustedRecursiveResolverUri(Ayarlar.dohUri());
        s.setFingerprintingProtectionPrivateBrowsing(true);
        try {
            s.setLnaEnabled(Ayarlar.lnaEngelle());
        } catch (Throwable ignored) {
        }
    }
}
