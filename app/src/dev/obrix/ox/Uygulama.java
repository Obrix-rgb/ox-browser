package dev.obrix.ox;

import android.app.Application;
import android.content.Context;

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
            GeckoRuntimeSettings ayar = new GeckoRuntimeSettings.Builder()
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
                    .trustedRecursiveResolverMode(Ayarlar.doh()
                            ? GeckoRuntimeSettings.TRR_MODE_FIRST : GeckoRuntimeSettings.TRR_MODE_OFF)
                    .trustedRecursiveResolverUri(Ayarlar.dohUri())
                    // Yerel ağ erişimi koruması: siteler 192.168.x.x, localhost gibi adreslere
                    // istek atamaz. Tracker'lara giden yerel istekler de engellenir.
                    .setLnaEnabled(Ayarlar.lnaEngelle())
                    .setLnaBlocking(true)
                    .setLnaBlockTrackers(true)
                    .allowInsecureConnections(Ayarlar.httpsOnly()
                            ? GeckoRuntimeSettings.HTTPS_ONLY : GeckoRuntimeSettings.HTTPS_ONLY_PRIVATE)
                    .contentBlocking(kalkanAyarlari())
                    .build();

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
        s.setTrustedRecursiveResolverMode(Ayarlar.doh()
                ? GeckoRuntimeSettings.TRR_MODE_FIRST : GeckoRuntimeSettings.TRR_MODE_OFF);
        s.setTrustedRecursiveResolverUri(Ayarlar.dohUri());
        s.setFingerprintingProtectionPrivateBrowsing(true);
        try {
            s.setLnaEnabled(Ayarlar.lnaEngelle());
        } catch (Throwable ignored) {
        }
    }
}
