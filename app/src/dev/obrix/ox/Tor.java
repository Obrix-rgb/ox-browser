package dev.obrix.ox;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.net.Uri;

import java.net.InetSocketAddress;
import java.net.Socket;

/**
 * Tor ağı desteği — Orbot (Guardian Project) ile birlikte çalışır.
 *
 * OX Browser Tor'u kendi içinde barındırmaz; Orbot'un yerel SOCKS proxy'sine
 * (127.0.0.1:9050) bağlanır. GeckoView tarafında proxy ayarları açılışta okunan
 * YAML yapılandırma dosyasıyla verilir (bkz. Uygulama.torYapilandirmasi) ve
 * değiştirmek uygulamanın yeniden başlatılmasını gerektirir.
 */
final class Tor {

    /** Orbot uygulamasının paket adı. */
    static final String ORBOT_PAKET = "org.torproject.android";
    static final String SOCKS_HOST = "127.0.0.1";
    static final int SOCKS_PORT = 9050;
    /** Orbot'un eski sürümlerden beri desteklediği "başla" yayını. */
    static final String BASLA_ACTION = "org.torproject.android.intent.action.START";
    static final String EK_PAKET = "org.torproject.android.intent.extra.PACKAGE_NAME";
    /** Orbot kurulum sayfası (F-Droid). */
    static final String KURULUM_ADRESI = "https://f-droid.org/packages/org.torproject.android/";

    private Tor() {
    }

    /** Orbot bu cihazda kurulu mu? */
    static boolean orbotKurulu(Context c) {
        try {
            c.getPackageManager().getPackageInfo(ORBOT_PAKET, 0);
            return true;
        } catch (Throwable e) {
            return false;
        }
    }

    /** Orbot'un SOCKS portu dinliyor mu? (Tor bağlantısı hazır sayılır) — ağ işi, arka planda çağır. */
    static boolean socksAcik() {
        Socket s = new Socket();
        try {
            s.connect(new InetSocketAddress(SOCKS_HOST, SOCKS_PORT), 900);
            return true;
        } catch (Throwable e) {
            return false;
        } finally {
            try {
                s.close();
            } catch (Throwable ignored) {
            }
        }
    }

    /**
     * Orbot'u başlatmayı dener: kuruluysa "başla" yayını gönderir ve Orbot'u öne getirir;
     * kurulu değilse kurulum sayfasını tarayıcıda açar.
     */
    static void orbotBaslat(Activity a) {
        if (a == null) return;
        if (!orbotKurulu(a)) {
            kurulumuAc(a);
            return;
        }
        try {
            Intent i = new Intent(BASLA_ACTION);
            i.setPackage(ORBOT_PAKET);
            i.putExtra(EK_PAKET, a.getPackageName());
            a.sendBroadcast(i);
        } catch (Throwable ignored) {
        }
        try {
            Intent l = a.getPackageManager().getLaunchIntentForPackage(ORBOT_PAKET);
            if (l != null) {
                l.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                a.startActivity(l);
            }
        } catch (Throwable ignored) {
        }
    }

    /** Orbot kurulum sayfasını OX Browser'da açar. */
    static void kurulumuAc(Activity a) {
        if (a == null) return;
        try {
            Intent i = new Intent(a, AnaEkran.class);
            i.setAction(Intent.ACTION_VIEW);
            i.setData(Uri.parse(KURULUM_ADRESI));
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
            a.startActivity(i);
        } catch (Throwable ignored) {
        }
    }

    /** Orbot sürümü (bilgi amaçlı; kurulu değilse null). */
    static String orbotSurum(Context c) {
        try {
            PackageInfo pi = c.getPackageManager().getPackageInfo(ORBOT_PAKET, 0);
            return pi.versionName;
        } catch (Throwable e) {
            return null;
        }
    }
}
