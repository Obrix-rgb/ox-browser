package dev.obrix.ox;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.net.Uri;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;

/**
 * Güncelleme denetimi — GitHub Releases (Obrix-rgb/ox-browser).
 *
 * Yeni sürüm varsa bildirim gelir; dokununca OX Browser açılır ve APK indirilir.
 * İnen APK'ya kullanıcı dokunur, Android kurulum ekranı açılır ve uygulama güncellenir.
 * (İçerik sağlayıcı + REQUEST_INSTALL_PACKAGES ile sessiz değil, kullanıcı onaylı kurulum.)
 */
public final class Guncelleme {

    public static final String DEPO = "Obrix-rgb/ox-browser";
    public static final String API = "https://api.github.com/repos/" + DEPO + "/releases/latest";
    public static final String SURUM_SAYFASI = "https://github.com/" + DEPO + "/releases/latest";
    /**
     * Güncelleme denetimi bekleme süresi. Uygulama her açılışta bir kez denetler
     * (`acilista`); ekrana dönüşlerde (onResume) ise en fazla bu aralıkla tekrar dener.
     */
    public static final long ARALIK_MS = 2L * 60L * 1000L;

    private Guncelleme() {
    }

    /** "v1.0.0" → 10000 (sürüm adından türeyen karşılaştırma kodu). */
    public static int kodCoz(String surum) {
        try {
            String s = surum.trim();
            if (s.startsWith("v") || s.startsWith("V")) s = s.substring(1);
            int tire = s.indexOf('-');
            if (tire > 0) s = s.substring(0, tire);
            String[] p = s.split("\\.");
            int a = Integer.parseInt(p[0]);
            int b = p.length > 1 ? Integer.parseInt(p[1]) : 0;
            int d = p.length > 2 ? Integer.parseInt(p[2]) : 0;
            return a * 10000 + b * 100 + d;
        } catch (Exception e) {
            return 0;
        }
    }

    public static int mevcutKod(Context c) {
        try {
            PackageInfo pi = c.getPackageManager().getPackageInfo(c.getPackageName(), 0);
            return (int) android.os.Build.VERSION.SDK_INT >= 28 ? (int) pi.getLongVersionCode() : pi.versionCode;
        } catch (Exception e) {
            return 0;
        }
    }

    public static String mevcutAd(Context c) {
        try {
            PackageInfo pi = c.getPackageManager().getPackageInfo(c.getPackageName(), 0);
            return pi.versionName;
        } catch (Exception e) {
            return "?";
        }
    }

    private static SharedPreferences onbellek(Context c) {
        return c.getApplicationContext().getSharedPreferences("ox_guncelleme", Context.MODE_PRIVATE);
    }

    /** Uygulama içi güncelleme bildirimini tazelemek için AnaEkran'ın kaydettiği geri çağırma. */
    public static volatile Runnable dinleyici;

    /** Dinleyiciyi ana iş parçacığında çalıştırır (herhangi bir iş parçacığından çağrılabilir). */
    public static void bildir() {
        final Runnable r = dinleyici;
        if (r == null) return;
        try {
            new android.os.Handler(android.os.Looper.getMainLooper()).post(r);
        } catch (Throwable ignored) {
        }
    }

    /**
     * Bekleyen güncellemenin APK'sı indirildi mi? İndirilenler klasöründe arar.
     * Bulursa dosyayı döndürür (Ayarlar → Kur düğmesi ve güncelleme çubuğu kullanır).
     */
    public static File indirilenApk(Context c) {
        try {
            String surum = bekleyenSurum(c);
            if (surum == null || surum.isEmpty()) return null;
            File klasor = Indirme.klasor(c);
            File adaGore = new File(klasor, "OX-Browser-" + surum + ".apk");
            if (adaGore.exists()) return adaGore;
            File[] dosyalar = klasor.listFiles();
            if (dosyalar != null) {
                for (File f : dosyalar) {
                    String n = f.getName().toLowerCase(java.util.Locale.ROOT);
                    if (n.endsWith(".apk") && n.contains("ox-browser") && n.contains(surum)) return f;
                }
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    /** Son denetim sonucunu önbellekten okur: {surum, url, var(mı)}. */
    public static boolean bekleyenVar(Context c) {
        return !onbellek(c).getString("url", "").isEmpty();
    }

    public static String bekleyenSurum(Context c) {
        return onbellek(c).getString("surum", "");
    }

    public static String bekleyenUrl(Context c) {
        String u = onbellek(c).getString("url", "");
        return u.isEmpty() ? SURUM_SAYFASI : u;
    }

    public static void onbellegiTemizle(Context c) {
        onbellek(c).edit().remove("url").remove("surum").apply();
    }

    /** Sonucu tutan basit kap. */
    public static final class Sonuc {
        public boolean ok;
        public boolean guncel = true;
        public String mevcut = "?";
        public String surum = "";
        public String notlar = "";
        public String url = "";
        public String sayfa = SURUM_SAYFASI;
        public String hata = "";
        public long boyut;
    }

    /** GitHub Releases'in son sürümünü denetler (ağ işi — arka plan iş parçacığında çağır). */
    public static Sonuc kontrol(Context c) {
        Sonuc s = new Sonuc();
        s.mevcut = mevcutAd(c);
        try {
            URL api = new URL(API);
            HttpURLConnection h;
            if (Ayarlar.tor()) {
                // Tor modu: güncelleme denetimi de Tor üzerinden gitsin (IP sızıntısı olmasın)
                java.net.Proxy p = new java.net.Proxy(java.net.Proxy.Type.SOCKS,
                        new java.net.InetSocketAddress(Tor.SOCKS_HOST, Tor.SOCKS_PORT));
                h = (HttpURLConnection) api.openConnection(p);
            } else {
                h = (HttpURLConnection) api.openConnection();
            }
            h.setRequestMethod("GET");
            h.setConnectTimeout(10000);
            h.setReadTimeout(15000);
            h.setRequestProperty("Accept", "application/vnd.github+json");
            h.setRequestProperty("User-Agent", "OX-Browser-" + s.mevcut);
            int kod = h.getResponseCode();
            if (kod != 200) {
                s.hata = "GitHub yanıtı: " + kod;
                return s;
            }
            InputStream in = h.getInputStream();
            ByteArrayOutputStream bo = new ByteArrayOutputStream();
            byte[] b = new byte[8192];
            int r;
            while ((r = in.read(b)) > 0) bo.write(b, 0, r);
            in.close();
            JSONObject j = new JSONObject(new String(bo.toByteArray(), StandardCharsets.UTF_8));
            String etiket = j.optString("tag_name", "");
            String surum = etiket.startsWith("v") || etiket.startsWith("V") ? etiket.substring(1) : etiket;
            int yeniKod = kodCoz(etiket);
            String url = "";
            long boyut = 0;
            JSONArray eklar = j.optJSONArray("assets");
            if (eklar != null) {
                for (int i = 0; i < eklar.length(); i++) {
                    JSONObject a = eklar.optJSONObject(i);
                    if (a == null) continue;
                    String ad = a.optString("name", "");
                    if (ad.toLowerCase().endsWith(".apk")) {
                        url = a.optString("browser_download_url", "");
                        boyut = a.optLong("size", 0);
                        break;
                    }
                }
            }
            s.ok = true;
            s.surum = surum;
            s.notlar = j.optString("body", "");
            s.url = url;
            s.sayfa = j.optString("html_url", SURUM_SAYFASI);
            s.boyut = boyut;
            s.guncel = !(yeniVarMi(s.mevcut, etiket) && !url.isEmpty());
            if (yeniVarMi(s.mevcut, etiket) && url.isEmpty()) s.hata = "Yeni sürümde APK eki yok";
        } catch (Exception e) {
            s.hata = e.getClass().getSimpleName() + ": " + e.getMessage();
        }
        return s;
    }

    /**
     * Yeni sürüm var mı?
     *
     * Karşılaştırma VERSION NAME üzerinden yapılır ("2.6.0" ↔ "v2.7.1" → 20600 < 20701).
     * 2.7.1'den önce burada PackageInfo.versionCode ile karşılaştırılıyordu; versionCode
     * şeması (2.6.0 → 26000) sürüm adı şemasıyla (2.6.0 → 20600) uyuşmadığı için
     * "yeni sürüm yok" sonucu çıkıyordu — güncelleme bildirimi hiç gelmiyordu.
     */
    public static boolean yeniVarMi(String mevcutAd, String yeniEtiket) {
        int yeni = kodCoz(yeniEtiket);
        int mevcut = kodCoz(mevcutAd);
        if (yeni <= 0 || mevcut <= 0) {
            // Ayrıştırılamazsa ad karşılaştırmasına düş (en azından farklıysa yeni say)
            try {
                String a = mevcutAd == null ? "" : mevcutAd.trim();
                String b = yeniEtiket == null ? "" : yeniEtiket.trim();
                if (b.startsWith("v") || b.startsWith("V")) b = b.substring(1);
                return !b.isEmpty() && !b.equals(a);
            } catch (Throwable ignored) {
                return false;
            }
        }
        return yeni > mevcut;
    }

    /**
     * Uygulama her başlatıldığında (soğuk açılış) çağrılır: bekleme süresine bakmadan
     * arka planda güncelleme denetler. Böylece "yeni sürüm var" şeridi her açılışta çıkar.
     */
    public static void acilista(Context c) {
        final Context uyg = c.getApplicationContext();
        new Thread(new Runnable() {
            @Override
            public void run() {
                denetleVeIsaretle(uyg, false);
            }
        }, "ox-guncelleme").start();
    }

    /** Ekrana dönüşlerde: en fazla ARALIK_MS'de bir denetler (uygulama içinde sürekli istek olmasın). */
    public static void zamanla(Context c) {
        final Context uyg = c.getApplicationContext();
        long son = Ayarlar.sonGuncellemeDenetimi();
        if (son != 0 && System.currentTimeMillis() - son < ARALIK_MS) return;
        new Thread(new Runnable() {
            @Override
            public void run() {
                denetleVeIsaretle(uyg, false);
            }
        }, "ox-guncelleme").start();
    }

    /**
     * Denetler; yeni sürüm varsa bildirimi gösterir.
     * @param kullaniciIstedi true ise sonuç bildirimi her durumda gösterilir (elle denetim)
     */
    public static Sonuc denetleVeIsaretle(Context c, boolean kullaniciIstedi) {
        Sonuc s = kontrol(c);
        // Yalnız başarılı denetimde zaman damgası yazılır: ağ yoksa/başarısızsa
        // bir sonraki açılış hemen tekrar dener.
        if (s.ok) Ayarlar.sonGuncellemeDenetimi(System.currentTimeMillis());
        if (s.ok && !s.guncel) {
            if (!s.surum.equals(Ayarlar.atlananSurum())) {
                onbellek(c).edit().putString("url", s.url).putString("surum", s.surum).apply();
                // Uygulama içi bildirim: AnaEkran'daki güncelleme çubuğu açılır
                bildir();
            }
        } else {
            onbellegiTemizle(c);
            if (kullaniciIstedi) {
                if (s.ok) {
                    Bildirim.uygulamaya(c, Bildirim.ID_GUNCELLEME, "OX Browser güncel",
                            "Sürüm " + s.mevcut + " — yeni sürüm yok");
                }
            }
        }
        return s;
    }

    /**
     * Güncellemeyi OX Browser'ın kendisinde açar (başka ekranlardan): tarayıcı APK adresine gider.
     */
    public static void indir(Context c, String url) {
        try {
            String hedef = (url == null || url.isEmpty()) ? SURUM_SAYFASI : url;
            Intent i = new Intent(c, AnaEkran.class);
            i.setAction(Intent.ACTION_VIEW);
            i.setData(Uri.parse(hedef));
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
            c.startActivity(i);
        } catch (Exception ignored) {
        }
    }
}
