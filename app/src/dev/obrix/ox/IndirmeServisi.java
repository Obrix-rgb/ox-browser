package dev.obrix.ox;

import android.app.Notification;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.os.IBinder;

/**
 * Ön planda indirme servisi.
 *
 * İndirme sürerken uygulama arka plana geçse (ya da kullanıcı başka uygulamaya geçse)
 * süreç öldürülmesin diye kısa süreli bir "dataSync" ön plan servisi çalıştırır.
 * Böylece GeckoSession'ın yanıt akışı kapanmaz → büyük APK indirmelerinde görülen
 * IOException (stream closed) önlenir. İndirme bitince servis kendini durdurur.
 */
public class IndirmeServisi extends Service {

    private static volatile String ad = "dosya";

    /** Servisi başlatır (indirme başlarken çağrılır). */
    public static void baslat(Context c, String dosyaAdi) {
        try {
            ad = dosyaAdi == null ? "dosya" : dosyaAdi;
            Intent i = new Intent(c.getApplicationContext(), IndirmeServisi.class);
            if (Build.VERSION.SDK_INT >= 26) {
                c.getApplicationContext().startForegroundService(i);
            } else {
                c.getApplicationContext().startService(i);
            }
        } catch (Throwable e) {
            Cokme.kaydet(e);
        }
    }

    /** İndirme bitince/başarısız olunca servisi durdurur. */
    public static void durdur(Context c) {
        try {
            c.getApplicationContext().stopService(
                    new Intent(c.getApplicationContext(), IndirmeServisi.class));
        } catch (Throwable ignored) {
        }
    }

    @Override
    public void onCreate() {
        super.onCreate();
        try {
            Bildirim.kanallariOlustur(this);
            Notification n = Bildirim.indirmeBildirimi(this, -1, ad);
            startForeground(Bildirim.ID_INDIRME, n);
        } catch (Throwable e) {
            Cokme.kaydet(e);
            try {
                stopSelf();
            } catch (Throwable ignored) {
            }
        }
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        try {
            // Bildirimi güncel adla tazele
            android.app.NotificationManager nm =
                    (android.app.NotificationManager) getSystemService(NOTIFICATION_SERVICE);
            if (nm != null) nm.notify(Bildirim.ID_INDIRME, Bildirim.indirmeBildirimi(this, -1, ad));
        } catch (Throwable ignored) {
        }
        return START_NOT_STICKY;
    }

    @Override
    public void onDestroy() {
        try {
            // DETACH: bildirimi kaldırma — aynı kimlikli tamamlanma/kurulum bildirimi
            // biraz önce konmuş olabilir; onu silmeyelim. İlerleme bildirimini İndirme kendisi iptal eder.
            stopForeground(STOP_FOREGROUND_DETACH);
        } catch (Throwable ignored) {
        }
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}
