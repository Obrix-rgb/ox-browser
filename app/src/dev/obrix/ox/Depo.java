package dev.obrix.ox;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Yerel veri deposu: geçmiş ve yer imleri JSON dosyalarında, cihazda tutulur.
 * Sunucu, hesap, senkronizasyon yoktur.
 */
public final class Depo {

    private static final Object KILIT = new Object();

    // Bellek önbelleği: menü/alt sayfalar açılırken ana iş parçacığında disk okumayı önler.
    private static List<Kayit> gecmisOnbellek;
    private static List<Kayit> yerimOnbellek;
    private static java.util.Set<String> yerimAdresOnbellek;

    private Depo() {
    }

    /** Tek bir geçmiş / yer imi kaydı. */
    public static final class Kayit {
        public String url;
        public String baslik;
        public long zaman;

        public Kayit(String url, String baslik, long zaman) {
            this.url = url;
            this.baslik = baslik;
            this.zaman = zaman;
        }
    }

    private static File dosya(Context c, String ad) {
        File d = new File(c.getFilesDir(), "ox");
        if (!d.exists()) d.mkdirs();
        return new File(d, ad);
    }

    private static JSONArray oku(File f) {
        try {
            if (!f.exists()) return new JSONArray();
            FileInputStream in = new FileInputStream(f);
            byte[] b = new byte[(int) f.length()];
            int k = 0;
            while (k < b.length) {
                int r = in.read(b, k, b.length - k);
                if (r < 0) break;
                k += r;
            }
            in.close();
            return new JSONArray(new String(b, 0, k, StandardCharsets.UTF_8));
        } catch (Exception e) {
            return new JSONArray();
        }
    }

    private static void yaz(File f, JSONArray dizi) {
        try {
            FileOutputStream o = new FileOutputStream(f);
            o.write(dizi.toString().getBytes(StandardCharsets.UTF_8));
            o.close();
        } catch (Exception ignored) {
        }
    }

    private static List<Kayit> listele(JSONArray a, int enFazla) {
        List<Kayit> l = new ArrayList<>();
        for (int i = a.length() - 1; i >= 0 && l.size() < enFazla; i--) {
            JSONObject o = a.optJSONObject(i);
            if (o == null) continue;
            l.add(new Kayit(o.optString("url"), o.optString("baslik"), o.optLong("zaman")));
        }
        return l;
    }

    // ---- Geçmiş ----

    public static void gecmiseEkle(Context c, String url, String baslik) {
        if (url == null || url.isEmpty()) return;
        if (!url.startsWith("http://") && !url.startsWith("https://")) return;
        synchronized (KILIT) {
            File f = dosya(c, "gecmis.json");
            JSONArray a = oku(f);
            try {
                // aynı adres varsa öne taşı
                for (int i = a.length() - 1; i >= 0; i--) {
                    JSONObject o = a.optJSONObject(i);
                    if (o != null && url.equals(o.optString("url"))) a.remove(i);
                }
                JSONObject y = new JSONObject();
                y.put("url", url);
                y.put("baslik", baslik == null ? "" : baslik);
                y.put("zaman", System.currentTimeMillis());
                a.put(y);
                while (a.length() > 1000) a.remove(0);
                gecmisOnbellek = listele(a, 1000);
            } catch (Exception ignored) {
            }
            yaz(f, a);
        }
    }

    public static List<Kayit> gecmis(Context c) {
        synchronized (KILIT) {
            if (gecmisOnbellek == null) {
                gecmisOnbellek = listele(oku(dosya(c, "gecmis.json")), 1000);
            }
            return new ArrayList<>(gecmisOnbellek);
        }
    }

    public static void gecmisiTemizle(Context c) {
        synchronized (KILIT) {
            gecmisOnbellek = new ArrayList<>();
            yaz(dosya(c, "gecmis.json"), new JSONArray());
        }
    }

    // ---- Yer imleri ----

    public static boolean yerImiVarMi(Context c, String url) {
        synchronized (KILIT) {
            if (url == null) return false;
            if (yerimAdresOnbellek == null) {
                yerimAdresOnbellek = new java.util.HashSet<>();
                JSONArray a = oku(dosya(c, "yerimleri.json"));
                for (int i = 0; i < a.length(); i++) {
                    JSONObject o = a.optJSONObject(i);
                    if (o != null) yerimAdresOnbellek.add(o.optString("url"));
                }
            }
            return yerimAdresOnbellek.contains(url);
        }
    }

    public static void yerImiEkle(Context c, String url, String baslik) {
        if (url == null || url.isEmpty()) return;
        synchronized (KILIT) {
            File f = dosya(c, "yerimleri.json");
            JSONArray a = oku(f);
            if (yerImiVarMi(c, url)) return;
            try {
                JSONObject y = new JSONObject();
                y.put("url", url);
                y.put("baslik", baslik == null ? "" : baslik);
                y.put("zaman", System.currentTimeMillis());
                a.put(y);
                if (yerimAdresOnbellek != null) yerimAdresOnbellek.add(url);
                yerimOnbellek = null;
            } catch (Exception ignored) {
            }
            yaz(f, a);
        }
    }

    public static void yerImiSil(Context c, String url) {
        synchronized (KILIT) {
            File f = dosya(c, "yerimleri.json");
            JSONArray a = oku(f);
            for (int i = a.length() - 1; i >= 0; i--) {
                JSONObject o = a.optJSONObject(i);
                if (o != null && url.equals(o.optString("url"))) a.remove(i);
            }
            if (yerimAdresOnbellek != null) yerimAdresOnbellek.remove(url);
            yerimOnbellek = null;
            yaz(f, a);
        }
    }

    public static List<Kayit> yerImleri(Context c) {
        synchronized (KILIT) {
            if (yerimOnbellek == null) {
                List<Kayit> l = listele(oku(dosya(c, "yerimleri.json")), 2000);
                Collections.reverse(l);
                yerimOnbellek = l;
            }
            return new ArrayList<>(yerimOnbellek);
        }
    }

    // ---- Arama ----

    public static List<Kayit> ara(Context c, List<Kayit> kaynak, String sorgu) {
        List<Kayit> sonuc = new ArrayList<>();
        if (sorgu == null) return sonuc;
        String s = sorgu.trim().toLowerCase();
        if (s.isEmpty()) return kaynak;
        for (Kayit k : kaynak) {
            String b = (k.baslik == null ? "" : k.baslik).toLowerCase();
            String u = (k.url == null ? "" : k.url).toLowerCase();
            if (b.contains(s) || u.contains(s)) sonuc.add(k);
        }
        return sonuc;
    }
}
