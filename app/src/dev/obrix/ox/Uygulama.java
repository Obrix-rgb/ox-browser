package dev.obrix.ox;

import android.app.Application;

import org.mozilla.geckoview.ContentBlocking;
import org.mozilla.geckoview.GeckoRuntime;
import org.mozilla.geckoview.GeckoRuntimeSettings;

/**
 * OX Browser — GeckoView tabanlı, gizlilik odaklı tarayıcı.
 *
 * Uygulama içinde hesap, sunucu, telemetri ve bulut yoktur; tüm veriler cihazda kalır.
 */
public class Uygulama extends Application {

    /** GeckoView çalışma zamanı (tek örnek, uygulama boyunca yaşar). */
    public static GeckoRuntime calismaZamani;

    @Override
    public void onCreate() {
        super.onCreate();
        Ayarlar.baslat(this);
        Bildirim.kanallariOlustur(this);

        GeckoRuntimeSettings ayar = new GeckoRuntimeSettings.Builder()
                .consoleOutput(false)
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
                .trustedRecursiveResolverUri("https://dns.quad9.net/dns-query")
                .allowInsecureConnections(Ayarlar.httpsOnly() ? 2 : 0)
                .contentBlocking(kalkanAyarlari())
                .build();

        calismaZamani = GeckoRuntime.create(this, ayar);
        // GeckoView telemetrisi kapalı — hiçbir kullanım verisi dışarı gitmez.
        calismaZamani.notifyTelemetryPrefChanged(false);
        calismaZamani.getSettings().setFingerprintingProtection(Ayarlar.parmakIzi());
        calismaZamani.getSettings().setBaselineFingerprintingProtection(Ayarlar.parmakIzi());

        Guncelleme.zamanla(this);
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
                .safeBrowsing(ContentBlocking.SafeBrowsing.DEFAULT)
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
        s.setAllowInsecureConnections(Ayarlar.httpsOnly() ? 2 : 0);
        s.setTrustedRecursiveResolverMode(Ayarlar.doh()
                ? GeckoRuntimeSettings.TRR_MODE_FIRST : GeckoRuntimeSettings.TRR_MODE_OFF);
    }
}
