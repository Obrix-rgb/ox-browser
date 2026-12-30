package dev.obrix.ox;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;

/** Bildirim yardımcıları — kanallar ve basit bildirimler (yerel, push yok). */
public final class Bildirim {

    public static final String KANAL_GENEL = "ox_genel";
    public static final String KANAL_INDIRME = "ox_indirme";
    public static final int ID_GUNCELLEME = 1001;
    public static final int ID_INDIRME = 1002;
    public static final int ID_KURULUM = 1003;

    private Bildirim() {
    }

    public static void kanallariOlustur(Context c) {
        try {
            NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm == null) return;
            NotificationChannel g = new NotificationChannel(KANAL_GENEL, "Genel", NotificationManager.IMPORTANCE_DEFAULT);
            g.setDescription("Güncelleme ve tarayıcı bildirimleri");
            nm.createNotificationChannel(g);
            NotificationChannel i = new NotificationChannel(KANAL_INDIRME, "İndirmeler", NotificationManager.IMPORTANCE_LOW);
            i.setDescription("Devam eden indirmeler");
            nm.createNotificationChannel(i);
        } catch (Throwable ignored) {
        }
    }

    private static PendingIntent niyet(Context c, Intent i, int kod) {
        return PendingIntent.getActivity(c, kod, i,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    private static Notification kur(Context c, String kanal, String baslik, String metin, PendingIntent pi) {
        Notification.Builder b = new Notification.Builder(c, kanal)
                .setSmallIcon(R.drawable.ikon_bildirim)
                .setContentTitle(baslik)
                .setContentText(metin)
                .setAutoCancel(true);
        if (pi != null) b.setContentIntent(pi);
        return b.build();
    }

    public static void goster(Context c, int id, String kanal, String baslik, String metin, PendingIntent pi) {
        try {
            NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm != null) nm.notify(id, kur(c, kanal, baslik, metin, pi));
        } catch (Throwable ignored) {
        }
    }

    /** Uygulamayı öne getiren bildirim. */
    public static void uygulamaya(Context c, int id, String baslik, String metin) {
        Intent ac = new Intent(c, AnaEkran.class);
        ac.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        goster(c, id, KANAL_GENEL, baslik, metin, niyet(c, ac, id));
    }

    /** Güncelleme bildirimi: dokununca tarayıcı açılır ve APK adresine gider. */
    public static void guncelleme(Context c, String surum, String url) {
        Intent ac = new Intent(c, AnaEkran.class);
        ac.setAction(Intent.ACTION_VIEW);
        ac.setData(android.net.Uri.parse(url));
        ac.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        goster(c, ID_GUNCELLEME, KANAL_GENEL, "OX Browser " + surum + " hazır",
                "Dokun: tarayıcı açılsın ve APK indirilsin", niyet(c, ac, ID_GUNCELLEME));
    }

    // (Güncelleme bildirimi artık uygulama içi çubukla gösterilir — bkz. AnaEkran.)

    /** İlerleme bildirimi (indirme sürerken). */
    public static void indirme(Context c, int yuzde, String ad) {
        try {
            NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm == null) return;
            nm.notify(ID_INDIRME, indirmeBildirimi(c, yuzde, ad));
        } catch (Throwable ignored) {
        }
    }

    /** İndirme ilerleme bildirimi (ön planda servis için de kullanılır). */
    public static Notification indirmeBildirimi(Context c, int yuzde, String ad) {
        boolean belirsiz = yuzde < 0;
        return new Notification.Builder(c, KANAL_INDIRME)
                .setSmallIcon(R.drawable.ikon_bildirim)
                .setContentTitle("İndiriliyor: " + ad)
                .setContentText(belirsiz ? "Başlıyor…" : "%" + yuzde)
                .setProgress(100, belirsiz ? 0 : Math.max(0, Math.min(100, yuzde)), belirsiz)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .build();
    }

    public static void indirmeBitti(Context c) {
        try {
            NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm != null) nm.cancel(ID_INDIRME);
        } catch (Throwable ignored) {
        }
    }

    public static void kurulum(Context c, String baslik, String metin, PendingIntent pi) {
        goster(c, ID_KURULUM, KANAL_GENEL, baslik, metin, pi);
    }
}
