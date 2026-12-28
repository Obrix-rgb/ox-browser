package dev.obrix.ox;

import android.app.Activity;
import android.os.Handler;
import android.os.Looper;

import java.lang.ref.WeakReference;

/**
 * O an ön planda olan (canlı) ekranın takibi.
 *
 * Uygulama düzeyindeki geri çağrımlar (eklenti izin pencereleri, indirme bitişleri)
 * bir ekrana bağlı yaşamaz; pencere gösterecekleri zaman buradan canlı ekranı alırlar.
 * Böylece kapanmış bir ekran üzerinde pencere açmaya çalışıp çökmek mümkün olmaz.
 */
final class Ekran {

    private static final Handler ANA = new Handler(Looper.getMainLooper());
    private static WeakReference<Activity> etkin;

    private Ekran() {
    }

    /** Ekran ön plana geldi (onResume). */
    static void gorundu(Activity a) {
        etkin = new WeakReference<>(a);
    }

    /** Ekran ön plandan çıktı (onPause). */
    static void gizlendi(Activity a) {
        Activity e = etkin == null ? null : etkin.get();
        if (e == a) etkin = null;
    }

    /** Canlı (bitmemiş, yok edilmemiş) ekran; yoksa null. */
    static Activity etkin() {
        Activity a = etkin == null ? null : etkin.get();
        if (a == null) return null;
        try {
            if (a.isFinishing() || a.isDestroyed()) return null;
        } catch (Throwable ignored) {
            return null;
        }
        return a;
    }

    /** Ana iş parçacığında güvenle çalıştırır; istisna yakalanır ve çökme olmaz. */
    static void sonra(final Runnable r) {
        if (r == null) return;
        ANA.post(new Runnable() {
            @Override
            public void run() {
                try {
                    r.run();
                } catch (Throwable e) {
                    Cokme.kaydet(e);
                }
            }
        });
    }
}
