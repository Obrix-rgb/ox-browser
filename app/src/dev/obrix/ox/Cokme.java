package dev.obrix.ox;

import android.content.Context;

import java.io.File;
import java.io.FileOutputStream;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * Çökme günlüğü: yakalanmamış istisnaları cihazda küçük bir dosyaya yazar.
 * Bir sonraki açılışta kullanıcı görebilir (Ayarlar → Son çökme). Sunucuya hiçbir şey gitmez.
 */
public final class Cokme {

    private static final String AD = "ox-son-cokme.txt";
    private static volatile boolean kuruldu;

    private Cokme() {
    }

    public static void kur(final Context c) {
        if (kuruldu) return;
        kuruldu = true;
        final Context uyg = c.getApplicationContext();
        final Thread.UncaughtExceptionHandler eski = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler(new Thread.UncaughtExceptionHandler() {
            @Override
            public void uncaughtException(Thread t, Throwable e) {
                yaz(uyg, t, e);
                if (eski != null) eski.uncaughtException(t, e);
            }
        });
    }

    private static void yaz(Context c, Thread t, Throwable e) {
        try {
            StringWriter sw = new StringWriter();
            PrintWriter pw = new PrintWriter(sw);
            pw.println("Zaman: " + new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.ROOT).format(new Date()));
            pw.println("Süreç: " + (Uygulama.anaSurecMi(c) ? "ana" : "yardımcı"));
            pw.println("Sürüm: " + Guncelleme.mevcutAd(c));
            pw.println("İş parçacığı: " + t.getName());
            e.printStackTrace(pw);
            pw.flush();
            File f = new File(c.getFilesDir(), AD);
            FileOutputStream o = new FileOutputStream(f);
            o.write(sw.toString().getBytes(StandardCharsets.UTF_8));
            o.close();
        } catch (Throwable ignored) {
        }
    }

    /** Son çökme metnini okur; yoksa null. */
    public static String oku(Context c) {
        try {
            File f = new File(c.getFilesDir(), AD);
            if (!f.exists()) return null;
            byte[] b = new byte[(int) f.length()];
            java.io.FileInputStream in = new java.io.FileInputStream(f);
            int k = 0;
            while (k < b.length) {
                int r = in.read(b, k, b.length - k);
                if (r < 0) break;
                k += r;
            }
            in.close();
            return new String(b, 0, k, StandardCharsets.UTF_8);
        } catch (Throwable e) {
            return null;
        }
    }

    public static void sil(Context c) {
        try {
            new File(c.getFilesDir(), AD).delete();
        } catch (Throwable ignored) {
        }
    }
}
