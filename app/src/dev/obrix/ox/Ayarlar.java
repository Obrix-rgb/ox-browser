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

    /** Arama motorları: {ad, sorgu şablonu}. */
    public static final String[][] ARAMA_MOTORLARI = {
            {"DuckDuckGo", "https://duckduckgo.com/?q=%s"},
            {"Startpage", "https://www.startpage.com/sp/search?query=%s"},
            {"Brave Search", "https://search.brave.com/search?q=%s"},
            {"Mojeek", "https://www.mojeek.com/search?q=%s"},
            {"Google", "https://www.google.com/search?q=%s"},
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
        return p().getInt("gizlilik", GIZLILIK_STANDART);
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
        return p().getInt("arama_motoru", 4);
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

    public static String aramaAdresi(String sorgu) {
        String[] m = ARAMA_MOTORLARI[Math.max(0, Math.min(aramaMotoru(), ARAMA_MOTORLARI.length - 1))];
        try {
            return String.format(m[1], java.net.URLEncoder.encode(sorgu, "UTF-8"));
        } catch (Exception e) {
            return "https://duckduckgo.com/?q=" + sorgu;
        }
    }
}
