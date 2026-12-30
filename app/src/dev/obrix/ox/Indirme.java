package dev.obrix.ox;

import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Environment;
import android.webkit.MimeTypeMap;

import org.mozilla.geckoview.WebResponse;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * İndirme yöneticisi: GeckoView'ın dış yanıtlarını (PDF, APK, zip, resim ...) karşılar,
 * uygulamaya özel İndirilenler klasörüne yazar.
 *
 * Tüm akış okuma/yazma arka plan iş parçacığında ve her katman try/catch(Throwable) içinde
 * yapılır: büyük dosyalar ya da bozuk yanıtlar uygulamayı kapatmaz.
 */
public final class Indirme {

    /** Devam eden indirme bilgisi (İndirilenler ekranında ve sayfa içi çubukta gösterilir). */
    public static volatile String aktifAd;
    public static volatile int aktifYuzde = -1;
    public static volatile long aktifToplam = -1;
    public static volatile long aktifYazilan = 0;
    /** Kullanıcı iptal etti mi? */
    public static volatile boolean iptal = false;
    /** Son işlemin mesajı (ekran içi çubuk): "İndirme tamamlandı: x" / "İndirme başarısız: …" */
    public static volatile String sonMesaj;
    public static volatile String sonDosyaYolu;
    public static volatile long sonMesajZaman;
    /** İndirme denemesi sayacı (geçici akış kopmalarında yeniden deneme için). */
    private static final int EN_FAZLA_DENEME = 3;

    /** İndirme bitince AnaEkran'ın güncelleme çubuğunu tazelemesi için geri çağırma. */
    public static volatile Runnable dinleyici;

    private static void dinleyiciBildir() {
        final Runnable r = dinleyici;
        if (r == null) return;
        try {
            new android.os.Handler(android.os.Looper.getMainLooper()).post(r);
        } catch (Throwable ignored) {
        }
    }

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
        try {
            File[] f = klasor(c).listFiles();
            if (f != null) {
                for (File x : f) {
                    if (x.isFile() && !x.getName().endsWith(".parca")) l.add(x);
                }
            }
        } catch (Throwable ignored) {
        }
        Collections.sort(l, new Comparator<File>() {
            @Override
            public int compare(File a, File b) {
                return Long.compare(b.lastModified(), a.lastModified());
            }
        });
        return l;
    }

    /** Dosya türüne göre MIME (açma/paylaşma için). */
    public static String mime(File f) {
        String ad = f.getName();
        int nokta = ad.lastIndexOf('.');
        if (nokta >= 0 && nokta < ad.length() - 1) {
            String uz = ad.substring(nokta + 1).toLowerCase(Locale.ROOT);
            if (uz.equals("apk")) return "application/vnd.android.package-archive";
            if (uz.equals("pdf")) return "application/pdf";
            String m = MimeTypeMap.getSingleton().getMimeTypeFromExtension(uz);
            if (m != null) return m;
        }
        return "application/octet-stream";
    }

    /** Dosya türü kısaltması (kart üzerinde: PDF, APK, IMG ...). */
    public static String turKisaltma(File f) {
        String ad = f.getName();
        int nokta = ad.lastIndexOf('.');
        String uz = nokta >= 0 ? ad.substring(nokta + 1).toUpperCase(Locale.ROOT) : "DOSYA";
        if (uz.equals("JPEG") || uz.equals("JPG") || uz.equals("PNG") || uz.equals("WEBP")) uz = "IMG";
        if (uz.length() > 4) uz = uz.substring(0, 4);
        return uz;
    }

    public static String boyutYazi(long b) {
        if (b < 1024) return b + " B";
        if (b < 1024 * 1024) return String.format(Locale.ROOT, "%.1f KB", b / 1024.0);
        if (b < 1024L * 1024 * 1024) return String.format(Locale.ROOT, "%.1f MB", b / 1048576.0);
        return String.format(Locale.ROOT, "%.2f GB", b / 1073741824.0);
    }

    public static Intent acmaNiyeti(Context c, File f) {
        if (f.getName().toLowerCase(Locale.ROOT).endsWith(".apk")) {
            return kurulumNiyeti(c, f);
        }
        Intent i = new Intent(Intent.ACTION_VIEW);
        i.setDataAndType(DosyaSaglayici.uri(f), mime(f));
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK);
        return i;
    }

    public static Intent paylasmaNiyeti(Context c, File f) {
        Intent i = new Intent(Intent.ACTION_SEND);
        i.setType(mime(f));
        i.putExtra(Intent.EXTRA_STREAM, DosyaSaglayici.uri(f));
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        return i;
    }

    private static String baslik(WebResponse yanit) {
        try {
            String d = baslikBasligi(yanit);
            if (d != null) {
                for (String parca : d.split(";")) {
                    String p = parca.trim();
                    String kucuk = p.toLowerCase(Locale.ROOT);
                    String ham = null;
                    if (kucuk.startsWith("filename=")) ham = p.substring("filename=".length());
                    else if (kucuk.startsWith("filename*=")) {
                        // filename*=UTF-8''ad.pdf
                        int iki = p.indexOf("''");
                        ham = iki >= 0 ? p.substring(iki + 2) : p.substring("filename*=".length());
                        try {
                            ham = Uri.decode(ham);
                        } catch (Throwable ignored) {
                        }
                    }
                    if (ham != null) {
                        ham = ham.trim().replace("\"", "");
                        ham = temizle(ham);
                        if (!ham.isEmpty()) return ham;
                    }
                }
            }
            String yol = Uri.parse(yanit.uri == null ? "" : yanit.uri).getLastPathSegment();
            if (yol != null) {
                String ad = temizle(yol);
                if (!ad.isEmpty()) return ad;
            }
        } catch (Throwable ignored) {
        }
        return "indirme-" + System.currentTimeMillis() + ".bin";
    }

    private static String baslikBasligi(WebResponse yanit) {
        try {
            if (yanit.headers == null) return null;
            for (Map.Entry<String, String> e : yanit.headers.entrySet()) {
                if (e == null || e.getKey() == null || e.getValue() == null) continue;
                if (e.getKey().equalsIgnoreCase("content-disposition")) return e.getValue();
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    private static String temizle(String ad) {
        if (ad == null) return "";
        ad = ad.replaceAll("[\\\\/:*?\"<>|\\p{Cntrl}]", "_").replace("..", "_").trim();
        if (ad.length() > 120) ad = ad.substring(0, 120);
        return ad;
    }

    private static long uzunluk(WebResponse yanit) {
        try {
            if (yanit.headers == null) return -1;
            for (Map.Entry<String, String> e : yanit.headers.entrySet()) {
                if (e == null || e.getKey() == null || e.getValue() == null) continue;
                if (e.getKey().equalsIgnoreCase("content-length")) {
                    return Long.parseLong(e.getValue().trim());
                }
            }
        } catch (Throwable ignored) {
        }
        return -1;
    }

    private static String adCakismazYap(File klasor, String ad) {
        File f = new File(klasor, ad);
        if (!f.exists()) return ad;
        String taban = ad, uzanti = "";
        int nokta = ad.lastIndexOf('.');
        if (nokta > 0) {
            taban = ad.substring(0, nokta);
            uzanti = ad.substring(nokta);
        }
        for (int i = 1; i < 500; i++) {
            String yeni = taban + " (" + i + ")" + uzanti;
            if (!new File(klasor, yeni).exists()) return yeni;
        }
        return ad + "-" + System.currentTimeMillis();
    }

    public static void iptalEt() {
        iptal = true;
    }

    private static void durumYaz(String mesaj, String dosyaYolu) {
        sonMesaj = mesaj;
        sonDosyaYolu = dosyaYolu;
        sonMesajZaman = System.currentTimeMillis();
    }

    /**
     * GeckoView'dan gelen dosya indirmesini başlatır (ağ işi arka planda).
     * Ön planda bir servis başlatılır: uygulama arka plana geçse bile süreç öldürülmez,
     * böylece yanıt akışı kapanmaz ve indirme yarıda kesilmez.
     */
    public static void baslat(final Context c, final WebResponse yanit) {
        try {
            if (c == null || yanit == null) return;
            final Context uyg = c.getApplicationContext();
            final String ad = baslik(yanit);
            final long toplam = uzunluk(yanit);
            final InputStream giris;
            try {
                giris = yanit.body;
            } catch (Throwable t) {
                disaridaAc(uyg, yanit.uri);
                return;
            }
            if (giris == null) {
                // Akış yoksa (ör. bağlantı dış uygulamaya ait) adresi sistemde aç
                disaridaAc(uyg, yanit.uri);
                return;
            }
            iptal = false;
            aktifAd = ad;
            aktifYuzde = 0;
            aktifToplam = toplam;
            aktifYazilan = 0;
            sonMesaj = null;
            Bildirim.indirme(uyg, 0, ad);
            IndirmeServisi.baslat(uyg, ad);

            Thread t = new Thread(new Runnable() {
                @Override
                public void run() {
                    kopyala(uyg, giris, yanit.uri, ad, toplam);
                }
            }, "ox-indirme");
            t.setDaemon(true);
            t.start();
        } catch (Throwable t) {
            aktifAd = null;
            aktifYuzde = -1;
        }
    }

    private static void disaridaAc(Context c, String adres) {
        try {
            if (adres == null || adres.isEmpty()) return;
            Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse(adres));
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            c.startActivity(i);
        } catch (Throwable ignored) {
        }
    }

    /**
     * Akışı dosyaya kopyalar. Asla istisna fırlatmaz.
     *
     * Akış koparsa (ör. GeckoSession kapanmış / yanıt gövdesi kapanmış → IOException)
     * veya dosya yarım kalırsa, adres doğrudan HTTP(S) ile (Range ile kaldığı yerden)
     * birkaç kez daha denenir. Uygulama arka plana geçince indirme yarıda kalmaz.
     */
    private static void kopyala(Context uyg, InputStream in, String uri, String ad, long toplam) {
        FileOutputStream o = null;
        File gecici = null;
        File hedef = null;
        long yazilan = 0;
        boolean tamam = false;
        Throwable sonHata = null;
        try {
            File klasor = klasor(uyg);
            hedef = new File(klasor, adCakismazYap(klasor, ad));
            gecici = new File(klasor, "." + hedef.getName() + ".parca");

            // 1) GeckoView yanıt akışı
            try {
                o = new FileOutputStream(gecici);
                yazilan = akisKopyala(uyg, in, o, hedef, 0, toplam);
                try {
                    o.flush();
                } catch (Throwable ignored) {
                }
                try {
                    o.close();
                } catch (Throwable ignored) {
                }
                o = null;
                try {
                    in.close();
                } catch (Throwable ignored) {
                }
            } catch (Throwable e) {
                sonHata = e;
                try {
                    if (o != null) o.close();
                } catch (Throwable ignored) {
                }
                o = null;
                try {
                    in.close();
                } catch (Throwable ignored) {
                }
            }

            boolean eksik = toplam > 0 && yazilan < toplam;
            if (!iptal && (sonHata != null || eksik) && uri != null && uri.startsWith("http")) {
                // 2) Doğrudan HTTP(S) ile kaldığı yerden devam (Range)
                long gecerliToplam = toplam;
                for (int deneme = 0; deneme < EN_FAZLA_DENEME && !iptal; deneme++) {
                    try {
                        yazilan = urlKopyala(uyg, uri, gecici, yazilan, gecerliToplam, hedef);
                        sonHata = null;
                        if (gecerliToplam <= 0 || yazilan >= gecerliToplam) break;
                    } catch (Throwable e2) {
                        sonHata = e2;
                        try {
                            Thread.sleep(700L * (deneme + 1));
                        } catch (InterruptedException ignored) {
                            break;
                        }
                    }
                }
            }

            if (iptal) throw new java.io.IOException("İptal edildi");
            if (sonHata != null && (toplam <= 0 || yazilan < toplam)) throw sonHata;
            if (gecici == null || !gecici.exists() || gecici.length() == 0) {
                throw new java.io.IOException("Veri alınamadı");
            }

            if (hedef.exists()) {
                // aynı adlı eski dosya varsa üzerine yaz
                hedef.delete();
            }
            if (!gecici.renameTo(hedef)) {
                throw new java.io.IOException("Dosya taşınamadı");
            }
            tamam = true;
            aktifAd = null;
            aktifYuzde = -1;
            Bildirim.indirmeBitti(uyg);
            IndirmeServisi.durdur(uyg);

            String kucukAd = hedef.getName().toLowerCase(Locale.ROOT);
            if (kucukAd.endsWith(".apk")) {
                kurulumBildirimi(uyg, hedef);
            } else if (kucukAd.endsWith(".xpi")) {
                // Firefox eklentisi indi: bildirime dokununca Eklentiler ekranı açılır,
                // izin sorusuyla kurulur (addons.mozilla.org'dan gelen "Add to Firefox" akışı)
                xpiBildirimi(uyg, hedef);
            } else {
                bitenBildirimi(uyg, hedef);
            }
            durumYaz("İndirme tamamlandı: " + hedef.getName(), hedef.getAbsolutePath());
            dinleyiciBildir();
        } catch (Throwable e) {
            try {
                if (o != null) o.close();
            } catch (Throwable ignored) {
            }
            try {
                if (in != null) in.close();
            } catch (Throwable ignored) {
            }
            if (!tamam) {
                try {
                    if (gecici != null) gecici.delete();
                } catch (Throwable ignored) {
                }
            }
            aktifAd = null;
            aktifYuzde = -1;
            Bildirim.indirmeBitti(uyg);
            IndirmeServisi.durdur(uyg);
            boolean kullaniciIptal = iptal;
            String neden = kullaniciIptal ? "İptal edildi"
                    : (e.getClass().getSimpleName()
                    + (e.getMessage() == null || e.getMessage().isEmpty() ? "" : ": " + e.getMessage()));
            durumYaz(kullaniciIptal ? "İndirme iptal edildi: " + ad : "İndirme başarısız: " + ad + " · " + neden,
                    null);
            if (!kullaniciIptal) {
                Bildirim.uygulamaya(uyg, Bildirim.ID_INDIRME, "İndirme başarısız", ad + " · " + neden);
            }
            dinleyiciBildir();
        }
    }

    /** GeckoView akışını dosyaya yazar ve toplam yazılan baytı döndürür. */
    private static long akisKopyala(Context uyg, InputStream in, FileOutputStream o, File hedef,
                                    long yazilan, long toplam) throws java.io.IOException {
        byte[] b = new byte[128 * 1024];
        long sonBildirim = 0;
        int r;
        while ((r = in.read(b)) > 0) {
            if (iptal) throw new java.io.IOException("İptal edildi");
            o.write(b, 0, r);
            yazilan += r;
            aktifYazilan = yazilan;
            long simdi = System.currentTimeMillis();
            if (simdi - sonBildirim > 300) {
                sonBildirim = simdi;
                int yuzde = toplam > 0 ? (int) Math.min(99, yazilan * 100 / toplam) : -1;
                aktifYuzde = yuzde;
                Bildirim.indirme(uyg, yuzde, hedef.getName());
            }
        }
        return yazilan;
    }

    /**
     * Adresi doğrudan HTTP(S) ile indirir; yazilan > 0 ise Range ile kaldığı yerden devam eder.
     * Tor modu açıksa SOCKS proxy'si kullanılır. Yazılan toplam baytı döndürür.
     */
    private static long urlKopyala(Context uyg, String uri, File gecici, long yazilan,
                                   long toplam, File hedef) throws Exception {
        java.net.HttpURLConnection h;
        java.net.URL u = new java.net.URL(uri);
        if (Ayarlar.tor()) {
            java.net.Proxy p = new java.net.Proxy(java.net.Proxy.Type.SOCKS,
                    new java.net.InetSocketAddress(Tor.SOCKS_HOST, Tor.SOCKS_PORT));
            h = (java.net.HttpURLConnection) u.openConnection(p);
        } else {
            h = (java.net.HttpURLConnection) u.openConnection();
        }
        h.setInstanceFollowRedirects(true);
        h.setConnectTimeout(20000);
        h.setReadTimeout(30000);
        h.setRequestProperty("User-Agent",
                "Mozilla/5.0 (Android 14; Mobile; rv:128.0) Gecko/128.0 OX-Browser/2.9");
        h.setRequestProperty("Accept", "*/*");
        if (yazilan > 0) h.setRequestProperty("Range", "bytes=" + yazilan + "-");
        int kod = h.getResponseCode();
        if (kod != 200 && kod != 206) {
            try {
                h.disconnect();
            } catch (Throwable ignored) {
            }
            throw new java.io.IOException("HTTP " + kod);
        }
        boolean ekleme = kod == 206 && yazilan > 0;
        if (!ekleme) yazilan = 0;
        InputStream in = h.getInputStream();
        FileOutputStream o = new FileOutputStream(gecici, ekleme);
        try {
            yazilan = akisKopyala(uyg, in, o, hedef, yazilan, toplam);
            o.flush();
        } finally {
            try {
                o.close();
            } catch (Throwable ignored) {
            }
            try {
                in.close();
            } catch (Throwable ignored) {
            }
            try {
                h.disconnect();
            } catch (Throwable ignored) {
            }
        }
        return yazilan;
    }

    private static void bitenBildirimi(Context c, File dosya) {
        try {
            Intent ac = new Intent(c, IndirmelerEkrani.class);
            ac.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            PendingIntent pi = PendingIntent.getActivity(c, Bildirim.ID_INDIRME, ac,
                    PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
            Bildirim.goster(c, Bildirim.ID_INDIRME, Bildirim.KANAL_GENEL,
                    "İndirme tamamlandı", dosya.getName() + " · " + boyutYazi(dosya.length()), pi);
        } catch (Throwable ignored) {
        }
    }

    private static void xpiBildirimi(Context c, File xpi) {
        try {
            Intent ac = new Intent(c, EklentiEkrani.class);
            ac.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            ac.putExtra(EklentiEkrani.EK_XPI, xpi.getAbsolutePath());
            PendingIntent pi = PendingIntent.getActivity(c, Bildirim.ID_INDIRME, ac,
                    PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
            Bildirim.goster(c, Bildirim.ID_INDIRME, Bildirim.KANAL_GENEL,
                    "Eklenti indi", xpi.getName() + " — kurmak için dokun", pi);
        } catch (Throwable ignored) {
        }
    }

    private static void kurulumBildirimi(Context c, File apk) {
        try {
            Intent kur = kurulumNiyeti(c, apk);
            PendingIntent pi = PendingIntent.getActivity(c, Bildirim.ID_KURULUM, kur,
                    PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
            Bildirim.kurulum(c, "OX Browser güncellemesi indi",
                    apk.getName() + " — kurmak için dokun", pi);
        } catch (Throwable ignored) {
        }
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
