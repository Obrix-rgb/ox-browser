package dev.obrix.ox;

import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Environment;

import org.mozilla.geckoview.WebResponse;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * İndirme yöneticisi: GeckoView'ın dış yanıtlarını (dosya indirmeleri) karşılar,
 * uygulamaya özel İndirilenler klasörüne yazar; APK ise "Kur" bildirimi üretir.
 */
public final class Indirme {

    private Indirme() {
    }

    public static File klasor(Context c) {
        File d = c.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS);
        if (d == null) d = new File(c.getFilesDir(), "indirilenler");
        if (!d.exists()) d.mkdirs();
        return d;
    }

    /** Klasördeki dosyalar (en yeni önce). */
    public static List<File> dosyalar(Context c) {
        List<File> l = new ArrayList<>();
        File[] f = klasor(c).listFiles();
        if (f != null) {
            for (File x : f) if (x.isFile()) l.add(x);
        }
        java.util.Collections.sort(l, new java.util.Comparator<File>() {
            @Override
            public int compare(File a, File b) {
                return Long.compare(b.lastModified(), a.lastModified());
            }
        });
        return l;
    }

    private static String baslik(WebResponse yanit) {
        String d = null;
        if (yanit.headers != null) {
            for (java.util.Map.Entry<String, String> e : yanit.headers.entrySet()) {
                if (e.getKey() != null && e.getKey().equalsIgnoreCase("content-disposition")) {
                    d = e.getValue();
                    break;
                }
            }
        }
        if (d != null) {
            for (String parca : d.split(";")) {
                String p = parca.trim();
                if (p.toLowerCase(Locale.ROOT).startsWith("filename=")) {
                    String ad = p.substring("filename=".length()).trim().replace("\"", "");
                    ad = temizle(ad);
                    if (!ad.isEmpty()) return ad;
                }
            }
        }
        try {
            String yol = Uri.parse(yanit.uri).getLastPathSegment();
            if (yol != null) {
                String ad = temizle(yol);
                if (!ad.isEmpty()) return ad;
            }
        } catch (Exception ignored) {
        }
        return "indirme-" + System.currentTimeMillis() + ".bin";
    }

    private static String temizle(String ad) {
        ad = ad.replaceAll("[\\\\/:*?\"<>|]", "_").replace("..", "_").trim();
        if (ad.length() > 120) ad = ad.substring(0, 120);
        return ad;
    }

    private static long uzunluk(WebResponse yanit) {
        if (yanit.headers != null) {
            for (java.util.Map.Entry<String, String> e : yanit.headers.entrySet()) {
                if (e.getKey() != null && e.getKey().equalsIgnoreCase("content-length")) {
                    try {
                        return Long.parseLong(e.getValue().trim());
                    } catch (Exception ignored) {
                    }
                }
            }
        }
        return -1;
    }

    /** GeckoView'dan gelen dosya indirmesini başlatır (ağ işi arka planda). */
    public static void baslat(final Context c, final WebResponse yanit) {
        if (yanit == null || yanit.body == null) return;
        final Context uyg = c.getApplicationContext();
        final String ad = baslik(yanit);
        final long toplam = uzunluk(yanit);
        Bildirim.indirme(uyg, 0, ad);
        new Thread(new Runnable() {
            @Override
            public void run() {
                File hedef = new File(klasor(uyg), ad);
                File gecici = new File(klasor(uyg), ad + ".parca");
                long yazilan = 0;
                long sonBildirim = 0;
                try {
                    InputStream in = yanit.body;
                    FileOutputStream o = new FileOutputStream(gecici);
                    byte[] b = new byte[64 * 1024];
                    int r;
                    while ((r = in.read(b)) > 0) {
                        o.write(b, 0, r);
                        yazilan += r;
                        long simdi = System.currentTimeMillis();
                        if (simdi - sonBildirim > 250) {
                            sonBildirim = simdi;
                            int yuzde = toplam > 0 ? (int) (yazilan * 100 / toplam) : 0;
                            Bildirim.indirme(uyg, yuzde, ad);
                        }
                    }
                    o.close();
                    in.close();
                    if (hedef.exists()) hedef.delete();
                    gecici.renameTo(hedef);
                    Bildirim.indirmeBitti(uyg);
                    if (ad.toLowerCase(Locale.ROOT).endsWith(".apk")) {
                        kurulumBildirimi(uyg, hedef);
                    } else {
                        Bildirim.uygulamaya(uyg, Bildirim.ID_INDIRME, "İndirme tamamlandı", ad);
                    }
                } catch (Exception e) {
                    try {
                        gecici.delete();
                    } catch (Exception ignored) {
                    }
                    Bildirim.indirmeBitti(uyg);
                    Bildirim.uygulamaya(uyg, Bildirim.ID_INDIRME, "İndirme başarısız",
                            ad + ": " + e.getClass().getSimpleName());
                }
            }
        }, "ox-indirme").start();
    }

    private static void kurulumBildirimi(Context c, File apk) {
        Intent kur = kurulumNiyeti(c, apk);
        PendingIntent pi = PendingIntent.getActivity(c, Bildirim.ID_KURULUM, kur,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Bildirim.kurulum(c, "OX Browser güncellemesi indi",
                apk.getName() + " — dokunup kur", pi);
    }

    /** APK kurulum ekranını açan niyet (içerik URI'si + okuma izni). */
    public static Intent kurulumNiyeti(Context c, File apk) {
        Uri u = DosyaSaglayici.uri(apk);
        Intent i = new Intent(Intent.ACTION_VIEW);
        i.setDataAndType(u, "application/vnd.android.package-archive");
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK
                | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        return i;
    }
}
