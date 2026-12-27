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
            } catch (Exception ignored) {
            }
            yaz(f, a);
        }
    }

    public static List<Kayit> gecmis(Context c) {
        synchronized (KILIT) {
            return listele(oku(dosya(c, "gecmis.json")), 1000);
        }
    }

    public static void gecmisiTemizle(Context c) {
        synchronized (KILIT) {
            yaz(dosya(c, "gecmis.json"), new JSONArray());
        }
    }

    // ---- Yer imleri ----

    public static boolean yerImiVarMi(Context c, String url) {
        synchronized (KILIT) {
            JSONArray a = oku(dosya(c, "yerimleri.json"));
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.optJSONObject(i);
                if (o != null && url.equals(o.optString("url"))) return true;
            }
            return false;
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
            yaz(f, a);
        }
    }

    public static List<Kayit> yerImleri(Context c) {
        synchronized (KILIT) {
            List<Kayit> l = listele(oku(dosya(c, "yerimleri.json")), 2000);
            Collections.reverse(l);
            return l;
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
