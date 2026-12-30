package dev.obrix.ox;

import android.content.Context;
import android.content.SharedPreferences;

/**
 * OX Browser ayarları — tamamı cihazda (SharedPreferences).
 * Hiçbir ayar sunucuya gitmez; uygulama hesabı/senkronizasyon yoktur.
 */
public final class Ayarlar {

    public static final int GIZLILIK_STANDART = 0;
    public static final int GIZLILIK_KATI = 1;
    public static final int GIZLILIK_EN_KATI = 2;

    /** Arama motorları: {ad, sorgu şablonu, kısa harf}. Varsayılan: DuckDuckGo (#0). */
    public static final String[][] ARAMA_MOTORLARI = {
            {"DuckDuckGo", "https://duckduckgo.com/?q=%s", "D"},
            {"Startpage", "https://www.startpage.com/sp/search?query=%s", "S"},
            {"Brave Search", "https://search.brave.com/search?q=%s", "B"},
            {"Mojeek", "https://www.mojeek.com/search?q=%s", "M"},
            {"Google", "https://www.google.com/search?q=%s", "G"},
            // Tor ağındaki DuckDuckGo onion servisi: yalnız Tor modu açıkken açılır
            {"DuckDuckGo (Tor)",
                    "https://duckduckgogg42xjoc72x3sjasowoarfbgcmvfimaftt6twagswzczad.onion/?q=%s", "T"},
    };

    private static SharedPreferences p;

    private Ayarlar() {
    }

    public static void baslat(Context c) {
        if (p == null) {
            p = c.getApplicationContext().getSharedPreferences("ox_ayarlar", Context.MODE_PRIVATE);
        }
    }

    private static SharedPreferences p() {
        if (p == null) throw new IllegalStateException("Ayarlar.baslat çağrılmadı");
        return p;
    }

    public static int gizlilik() {
        return p().getInt("gizlilik", GIZLILIK_KATI);
    }

    public static void gizlilik(int v) {
        p().edit().putInt("gizlilik", v).apply();
    }

    /** Katman → GeckoView ContentBlocking.AntiTracking bit maskesi. */
    public static int antiTracking(int katman) {
        switch (katman) {
            case GIZLILIK_STANDART:
                return 0x2E;   // AD | ANALYTIC | SOCIAL | CONTENT
            case GIZLILIK_EN_KATI:
                return 0x2FE;  // + FINGERPRINTING | STP | EMAIL
            default:
                return 0x2FE;  // Katı: GeckoView "strict" ile aynı
        }
    }

    public static int cerez() {
        return p().getInt("cerez", 5); // ACCEPT_FIRST_PARTY_AND_ISOLATE_OTHERS
    }

    public static void cerez(int v) {
        p().edit().putInt("cerez", v).apply();
    }

    public static boolean httpsOnly() {
        return p().getBoolean("https_only", true);
    }

    public static void httpsOnly(boolean v) {
        p().edit().putBoolean("https_only", v).apply();
    }

    public static boolean doh() {
        return p().getBoolean("doh", true);
    }

    public static void doh(boolean v) {
        p().edit().putBoolean("doh", v).apply();
    }

    /** DNS-over-HTTPS sağlayıcıları: {ad, URI}. Varsayılan: Quad9 (#0). */
    public static final String[][] DOH_SAGLAYICILARI = {
            {"Quad9", "https://dns.quad9.net/dns-query"},
            {"Cloudflare", "https://cloudflare-dns.com/dns-query"},
            {"Mullvad", "https://dns.mullvad.net/dns-query"},
    };

    public static int dohSaglayici() {
        int i = p().getInt("doh_saglayici", 0);
        return Math.max(0, Math.min(i, DOH_SAGLAYICILARI.length - 1));
    }

    public static void dohSaglayici(int v) {
        p().edit().putInt("doh_saglayici", v).apply();
    }

    public static String dohSaglayiciAdi() {
        return DOH_SAGLAYICILARI[dohSaglayici()][0];
    }

    public static String dohUri() {
        return DOH_SAGLAYICILARI[dohSaglayici()][1];
    }

    /** Yerel ağ erişimini (LNA) engelle: siteler 192.168.x.x / localhost cihazlara ulaşmasın. */
    public static boolean lnaEngelle() {
        return p().getBoolean("lna_engelle", true);
    }

    public static void lnaEngelle(boolean v) {
        p().edit().putBoolean("lna_engelle", v).apply();
    }

    /**
     * Güvenli gezinme (Google Safe Browsing). Açıkken ziyaret edilen adresler
     * Google'a özetlenmiş olarak sorgulanır; gizlilik için varsayılan KAPALI.
     */
    public static boolean safeBrowsing() {
        return p().getBoolean("safe_browsing", false);
    }

    public static void safeBrowsing(boolean v) {
        p().edit().putBoolean("safe_browsing", v).apply();
    }

    /** Uygulama kapanırken geçmişi sil. */
    public static boolean cikistaGecmisSil() {
        return p().getBoolean("cikista_gecmis_sil", false);
    }

    public static void cikistaGecmisSil(boolean v) {
        p().edit().putBoolean("cikista_gecmis_sil", v).apply();
    }

    /**
     * Eklentiler gizli (özel) sekmelerde de çalışsın mı? Varsayılan: hayır.
     * Yeni kurulan ve toplu olarak mevcut eklentilere uygulanır.
     */
    public static boolean eklentiGizli() {
        return p().getBoolean("eklenti_gizli", false);
    }

    public static void eklentiGizli(boolean v) {
        p().edit().putBoolean("eklenti_gizli", v).apply();
    }

    /**
     * Tor ağı modu: tüm trafik Orbot'un SOCKS proxy'si (127.0.0.1:9050) üzerinden Tor'la gider.
     * Değiştirmek uygulamanın yeniden başlatılmasını gerektirir (GeckoView proxy ayarları açılışta okunur).
     */
    public static boolean tor() {
        return p().getBoolean("tor", false);
    }

    public static void tor(boolean v) {
        p().edit().putBoolean("tor", v).apply();
    }

    public static boolean parmakIzi() {
        return p().getBoolean("parmak_izi", true);
    }

    public static void parmakIzi(boolean v) {
        p().edit().putBoolean("parmak_izi", v).apply();
    }

    public static boolean gpc() {
        return p().getBoolean("gpc", true);
    }

    public static void gpc(boolean v) {
        p().edit().putBoolean("gpc", v).apply();
    }

    public static boolean cerezTemizle() {
        return p().getBoolean("cerez_temizle", false);
    }

    public static void cerezTemizle(boolean v) {
        p().edit().putBoolean("cerez_temizle", v).apply();
    }

    public static int aramaMotoru() {
        return p().getInt("arama_motoru", 0);
    }

    public static void aramaMotoru(int v) {
        p().edit().putInt("arama_motoru", v).apply();
    }

    public static boolean gizliKayitYok() {
        return p().getBoolean("gizli_kayit_yok", true);
    }

    public static void gizliKayitYok(boolean v) {
        p().edit().putBoolean("gizli_kayit_yok", v).apply();
    }

    public static long sonGuncellemeDenetimi() {
        return p().getLong("guncelleme_denetim", 0L);
    }

    public static void sonGuncellemeDenetimi(long v) {
        p().edit().putLong("guncelleme_denetim", v).apply();
    }

    public static String atlananSurum() {
        return p().getString("atlanan_surum", "");
    }

    public static void atlananSurum(String v) {
        p().edit().putString("atlanan_surum", v).apply();
    }

    // ---- Tema: 0 sistem, 1 açık, 2 koyu ----
    public static final int TEMA_SISTEM = 0;
    public static final int TEMA_ACIK = 1;
    public static final int TEMA_KOYU = 2;

    public static int tema() {
        return p().getInt("tema", TEMA_SISTEM);
    }

    public static void tema(int v) {
        p().edit().putInt("tema", v).apply();
    }

    /** Seçili arama motorunun adı. */
    public static String aramaMotoruAdi() {
        int i = Math.max(0, Math.min(aramaMotoru(), ARAMA_MOTORLARI.length - 1));
        return ARAMA_MOTORLARI[i][0];
    }

    /** Seçili arama motorunun kısa harfi. */
    public static String aramaMotoruHarfi() {
        int i = Math.max(0, Math.min(aramaMotoru(), ARAMA_MOTORLARI.length - 1));
        return ARAMA_MOTORLARI[i].length > 2 ? ARAMA_MOTORLARI[i][2] : "?";
    }

    public static String aramaAdresi(String sorgu) {
        String[] m = ARAMA_MOTORLARI[Math.max(0, Math.min(aramaMotoru(), ARAMA_MOTORLARI.length - 1))];
        try {
            return String.format(m[1], java.net.URLEncoder.encode(sorgu, "UTF-8"));
        } catch (Exception e) {
            return "https://duckduckgo.com/?q=" + sorgu;
        }
    }
}
