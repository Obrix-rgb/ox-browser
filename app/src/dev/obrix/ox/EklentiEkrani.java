package dev.obrix.ox;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.CompoundButton;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import org.mozilla.geckoview.GeckoResult;
import org.mozilla.geckoview.WebExtension;
import org.mozilla.geckoview.WebExtensionController;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Eklenti yöneticisi (WebExtensions / .xpi).
 *
 * · "Firefox Eklentileri" kartı: addons.mozilla.org sayfasını tarayıcıda açar.
 *   Sayfada bir eklentinin "Add to Firefox / İndir" düğmesine basınca .xpi iner;
 *   inen dosya bildirimle gelir ya da bu ekrandaki "İndirilen eklenti dosyaları"
 *   listesinde görünür, dokununca izin sorusuyla kurulur.
 * · Dosyadan kur (.xpi): cihazdaki bir .xpi dosyasını seçip kur.
 * · Adresten kur: .xpi (ya da AMO sayfası) adresini yazarak kur.
 *
 * Kurulu eklentiler cihazda kalır, hiçbir hesaba bağlanmaz.
 */
public class EklentiEkrani extends Activity {

    private static final int ISTEK_XPI = 7401;

    /** Firefox eklenti sayfası (addons.mozilla.org). */
    static final String AMO_ADRES = "https://addons.mozilla.org/firefox/extensions/";
    /** Bildirimden açıldığında kurulacak .xpi dosyasının tam yolu. */
    static final String EK_XPI = "xpi";

    private LinearLayout kok;
    private LinearLayout kuruluKutu;
    private LinearLayout xpiKutu;
    private TextView durumKutusu;

    private final List<WebExtension> eklentiler = new ArrayList<>();

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    private int renk(int id) {
        return getResources().getColor(id, getTheme());
    }

    private WebExtensionController denetleyici() {
        if (Uygulama.calismaZamani == null) return null;
        return Uygulama.calismaZamani.getWebExtensionController();
    }

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        durumCubugu();

        ScrollView kaydirma = new ScrollView(this);
        kaydirma.setBackgroundColor(renk(R.color.ox_zemin));
        kaydirma.setFillViewport(true);

        kok = new LinearLayout(this);
        kok.setOrientation(LinearLayout.VERTICAL);
        kok.setFitsSystemWindows(true);
        kok.setPadding(dp(16), dp(14), dp(16), dp(24));
        kaydirma.addView(kok);

        // ---- başlık ----
        LinearLayout ust = new LinearLayout(this);
        ust.setOrientation(LinearLayout.HORIZONTAL);
        ust.setGravity(Gravity.CENTER_VERTICAL);
        ImageView geri = Ui.ikon(this, R.drawable.ic_geri, 24, renk(R.color.ox_metin));
        geri.setLayoutParams(new LinearLayout.LayoutParams(dp(40), dp(40)));
        geri.setScaleType(ImageView.ScaleType.CENTER);
        geri.setContentDescription("Geri");
        geri.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                finish();
            }
        });
        ust.addView(geri);
        TextView baslik = Ui.kalinMetin(this, "Eklentiler", 22, renk(R.color.ox_metin));
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        blp.leftMargin = dp(4);
        ust.addView(baslik, blp);
        kok.addView(ust);
        TextView altBaslik = Ui.metin(this, "GeckoView (Firefox) eklenti altyapısı · hesap yok, "
                + "kurdukların yalnız bu cihazda", 12.5f, renk(R.color.ox_ikincil));
        LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        alp.topMargin = dp(2);
        alp.bottomMargin = dp(14);
        kok.addView(altBaslik, alp);

        // ---- Firefox eklenti sayfası kartı ----
        kok.addView(amoKarti());

        // ---- dosyadan / adresten kur ----
        LinearLayout dugmeler = new LinearLayout(this);
        dugmeler.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        dlp.topMargin = dp(12);
        kok.addView(dugmeler, dlp);

        TextView dosyadan = yanDugme("Dosyadan kur (.xpi)");
        dosyadan.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                xpiSec();
            }
        });
        dugmeler.addView(dosyadan);
        TextView adresten = yanDugme("Adresten kur");
        adresten.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                adrestenKur();
            }
        });
        dugmeler.addView(adresten);

        // ---- durum ----
        durumKutusu = Ui.metin(this, "", 12.5f, renk(R.color.ox_turuncu));
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        slp.topMargin = dp(10);
        kok.addView(durumKutusu, slp);

        // ---- gizli sekmelerde çalışma anahtarı (tüm eklentiler için varsayılan) ----
        kok.addView(gizliAnahtari());

        // ---- kurulu eklentiler ----
        kuruluKutu = new LinearLayout(this);
        kuruluKutu.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams klp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        klp.topMargin = dp(16);
        kok.addView(kuruluKutu, klp);

        // ---- indirilen eklenti dosyaları ----
        xpiKutu = new LinearLayout(this);
        xpiKutu.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams xlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        xlp.topMargin = dp(18);
        kok.addView(xpiKutu, xlp);

        // ---- nasıl çalışır ----
        TextView nasil = Ui.metin(this,
                "Nasıl kurulur?\n"
                        + "1) Yukarıdaki karta dokun → addons.mozilla.org tarayıcıda açılır.\n"
                        + "2) Eklentinin “Add to Firefox / İndir” düğmesine bas → .xpi dosyası iner.\n"
                        + "3) “Eklenti indi” bildirimine ya da aşağıdaki listeye dokun → izin sorusunu "
                        + "onayla → eklenti kurulur.\n\n"
                        + "Dosyadan kur: cihazında bulunan imzalı bir .xpi dosyasını seç. "
                        + "Adresten kur: doğrudan bir .xpi ya da AMO sayfası adresi yaz.",
                12, renk(R.color.ox_ikincil));
        LinearLayout.LayoutParams nlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        nlp.topMargin = dp(22);
        kok.addView(nasil, nlp);

        setContentView(kaydirma);

        // İzin pencereleri uygulama düzeyinde (her zaman canlı ekrana bağlanır)
        EklentiPrompt.kur();

        tazele();

        // Bildirimden geldiyse: o .xpi'yi kurmayı öner
        try {
            String yol = getIntent() == null ? null : getIntent().getStringExtra(EK_XPI);
            if (yol != null && !yol.isEmpty()) {
                File f = new File(yol);
                if (f.exists()) sorKur(f);
            }
        } catch (Throwable ignored) {
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        Ekran.gorundu(this);
        tazele();
    }

    @Override
    protected void onPause() {
        Ekran.gizlendi(this);
        super.onPause();
    }

    // ================================================================
    // görünüm parçaları
    // ================================================================

    /** "Firefox Eklentileri" kartı — AMO sayfasını tarayıcıda açar. */
    private View amoKarti() {
        LinearLayout kart = new LinearLayout(this);
        kart.setOrientation(LinearLayout.HORIZONTAL);
        kart.setGravity(Gravity.CENTER_VERTICAL);
        kart.setBackground(Ui.cerceveli(this, renk(R.color.ox_kart_secili),
                renk(R.color.ox_mavi), 14, 1.2f));
        kart.setPadding(dp(14), dp(14), dp(14), dp(14));
        kart.setClickable(true);
        kart.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                amoAc();
            }
        });

        ImageView ik = Ui.ikon(this, R.drawable.ic_eklenti, 26, renk(R.color.ox_mavi));
        LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(dp(26), dp(26));
        ilp.rightMargin = dp(14);
        kart.addView(ik, ilp);

        LinearLayout yazi = new LinearLayout(this);
        yazi.setOrientation(LinearLayout.VERTICAL);
        TextView b = Ui.kalinMetin(this, "Firefox Eklentilerini keşfet", 15.5f, renk(R.color.ox_metin));
        yazi.addView(b);
        TextView a = Ui.metin(this, "addons.mozilla.org — eklenti sayfasını tarayıcıda aç",
                12, renk(R.color.ox_ikincil));
        yazi.addView(a);
        kart.addView(yazi, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        ImageView ok = Ui.ikon(this, R.drawable.ic_ileri, 20, renk(R.color.ox_ikincil));
        kart.addView(ok, new LinearLayout.LayoutParams(dp(20), dp(20)));
        return kart;
    }

    private TextView yanDugme(String ad) {
        TextView t = new TextView(this);
        t.setText(ad);
        t.setTextColor(renk(R.color.ox_mavi));
        t.setTextSize(13.5f);
        t.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        t.setGravity(Gravity.CENTER);
        t.setPadding(dp(10), dp(12), dp(10), dp(12));
        t.setBackground(Ui.cerceveli(this, renk(R.color.ox_kart), renk(R.color.ox_cizgi), 12, 1f));
        t.setClickable(true);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        lp.rightMargin = dp(8);
        t.setLayoutParams(lp);
        return t;
    }

    /** "Gizli sekmede de çalışsın" anahtarı: tüm eklentiler + yeni kurulanlar için varsayılan. */
    private View gizliAnahtari() {
        LinearLayout kutu = new LinearLayout(this);
        kutu.setOrientation(LinearLayout.HORIZONTAL);
        kutu.setGravity(Gravity.CENTER_VERTICAL);
        kutu.setBackground(Ui.cerceveli(this, renk(R.color.ox_kart), renk(R.color.ox_cizgi), 12, 1f));
        kutu.setPadding(dp(12), dp(10), dp(12), dp(10));
        LinearLayout.LayoutParams klp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        klp.topMargin = dp(14);
        kutu.setLayoutParams(klp);

        ImageView ik = Ui.ikon(this, R.drawable.ic_gizli, 20, renk(R.color.ox_ikincil));
        LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(dp(20), dp(20));
        ilp.rightMargin = dp(12);
        kutu.addView(ik, ilp);

        LinearLayout yazi = new LinearLayout(this);
        yazi.setOrientation(LinearLayout.VERTICAL);
        TextView ad = Ui.kalinMetin(this, "Gizli sekmede de çalışsın", 14.5f, renk(R.color.ox_metin));
        yazi.addView(ad);
        TextView alt = Ui.metin(this,
                "Kapalıyken eklentiler özel pencerelerde devre dışı kalır (önerilir). Açıkken tüm eklentiler ve yeni kurulanlar gizli sekmelerde de çalışır.",
                11.5f, renk(R.color.ox_ikincil));
        alt.setLineSpacing(dp(2), 1f);
        yazi.addView(alt);
        kutu.addView(yazi, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        Switch sw = new Switch(this);
        sw.setChecked(Ayarlar.eklentiGizli());
        sw.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(CompoundButton v, boolean secili) {
                Ayarlar.eklentiGizli(secili);
                gizliTerkibiUygula(EklentiEkrani.this, secili);
                durum(secili ? "Eklentiler gizli sekmelerde etkin" : "Eklentiler gizli sekmelerde devre dışı");
                tazele();
            }
        });
        kutu.addView(sw);
        return kutu;
    }

    /**
     * Tüm kurulu eklentiler için gizli sekme iznini topluca uygular.
     * Ayarlar ekranından da çağrılır (anahtar orada da var).
     */
    static void gizliTerkibiUygula(Context c, boolean izin) {
        try {
            if (Uygulama.calismaZamani == null) return;
            final WebExtensionController d = Uygulama.calismaZamani.getWebExtensionController();
            d.list().accept(new GeckoResult.Consumer<List<WebExtension>>() {
                @Override
                public void accept(List<WebExtension> sonuc) {
                    if (sonuc == null) return;
                    for (WebExtension e : sonuc) {
                        try {
                            if (e.metaData != null && e.metaData.allowedInPrivateBrowsing == izin) continue;
                            d.setAllowedInPrivateBrowsing(e, izin);
                        } catch (Throwable ignored) {
                        }
                    }
                }
            }, new GeckoResult.Consumer<Throwable>() {
                @Override
                public void accept(Throwable e) {
                    Cokme.kaydet(e);
                }
            });
        } catch (Throwable e) {
            Cokme.kaydet(e);
        }
    }

    private void bolumBasligi(LinearLayout ana, String baslik, int ustBosluk) {
        TextView t = Ui.kalinMetin(this, baslik, 14, renk(R.color.ox_metin));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(ustBosluk);
        lp.bottomMargin = dp(8);
        ana.addView(t, lp);
    }

    private void bosMesaj(LinearLayout ana, String metin) {
        TextView t = Ui.metin(this, metin, 13, renk(R.color.ox_ikincil));
        t.setPadding(dp(4), dp(2), dp(4), dp(10));
        ana.addView(t);
    }

    // ================================================================
    // eylemler
    // ================================================================

    /** AMO sayfasını OX Browser'da açar; bu ekran kapanır (geri tuşu tarayıcıya döner). */
    private void amoAc() {
        try {
            Intent i = new Intent(this, AnaEkran.class);
            i.setAction(Intent.ACTION_VIEW);
            i.setData(Uri.parse(AMO_ADRES));
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
            startActivity(i);
            finish();
        } catch (Throwable e) {
            EklentiPrompt.bilgi(this, "Sayfa açılamadı");
        }
    }

    private void durum(String s) {
        try {
            if (durumKutusu != null) durumKutusu.setText(s == null ? "" : s);
        } catch (Throwable ignored) {
        }
    }

    /** Kurulu eklentileri ve indirilen .xpi dosyalarını yeniler. */
    private void tazele() {
        kuruluKutuyuTazele();
        xpiKutusunuTazele();
    }

    /** Gecikmeli tazeleme: Gecko eklenti durumunu birkaç yüz ms içinde yayabiliyor. */
    private void tazeleGecikmeli() {
        try {
            new android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(new Runnable() {
                @Override
                public void run() {
                    if (!isFinishing() && !isDestroyed()) tazele();
                }
            }, 900L);
        } catch (Throwable ignored) {
        }
    }

    private void kuruluKutuyuTazele() {
        if (kuruluKutu == null) return;
        kuruluKutu.removeAllViews();
        bolumBasligi(kuruluKutu, "Kurulu eklentiler", 0);

        WebExtensionController d = denetleyici();
        if (d == null) {
            bosMesaj(kuruluKutu, "GeckoView eklenti altyapısı hazır değil.");
            return;
        }
        try {
            d.list().accept(new GeckoResult.Consumer<List<WebExtension>>() {
                @Override
                public void accept(final List<WebExtension> sonuc) {
                    Ekran.sonra(new Runnable() {
                        @Override
                        public void run() {
                            eklentileriYerlestir(sonuc);
                        }
                    });
                }
            }, new GeckoResult.Consumer<Throwable>() {
                @Override
                public void accept(final Throwable e) {
                    Ekran.sonra(new Runnable() {
                        @Override
                        public void run() {
                            bosMesaj(kuruluKutu, "Eklentiler okunamadı: " + e.getClass().getSimpleName());
                        }
                    });
                }
            });
        } catch (Throwable e) {
            Cokme.kaydet(e);
            bosMesaj(kuruluKutu, "Eklentiler okunamadı.");
        }
    }

    private void eklentileriYerlestir(List<WebExtension> sonuc) {
        if (kuruluKutu == null) return;
        // başlığı koru, satırları yeniden kur
        while (kuruluKutu.getChildCount() > 1) kuruluKutu.removeViewAt(kuruluKutu.getChildCount() - 1);
        eklentiler.clear();
        if (sonuc != null) eklentiler.addAll(sonuc);
        if (eklentiler.isEmpty()) {
            bosMesaj(kuruluKutu, "Henüz kurulu eklenti yok.");
            return;
        }
        for (int i = 0; i < eklentiler.size(); i++) {
            kuruluKutu.addView(eklentiSatiri(eklentiler.get(i), i));
        }
    }

    private View eklentiSatiri(final WebExtension e, final int sira) {
        final WebExtension.MetaData m = e.metaData;
        boolean acik = m == null || m.enabled;

        LinearLayout satir = new LinearLayout(this);
        satir.setOrientation(LinearLayout.HORIZONTAL);
        satir.setGravity(Gravity.CENTER_VERTICAL);
        satir.setBackground(Ui.yuvarlak(this, renk(R.color.ox_kart), 12));
        satir.setPadding(dp(12), dp(11), dp(12), dp(11));
        satir.setClickable(true);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        slp.bottomMargin = dp(8);
        satir.setLayoutParams(slp);

        ImageView ik = Ui.ikon(this, R.drawable.ic_eklenti, 22,
                acik ? renk(R.color.ox_mavi) : renk(R.color.ox_ikincil));
        LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(dp(22), dp(22));
        ilp.rightMargin = dp(12);
        satir.addView(ik, ilp);

        LinearLayout yazi = new LinearLayout(this);
        yazi.setOrientation(LinearLayout.VERTICAL);
        String ad = EklentiPrompt.eklentiAdi(e);
        TextView adT = Ui.kalinMetin(this, ad, 15, renk(R.color.ox_metin));
        adT.setSingleLine(true);
        adT.setEllipsize(TextUtils.TruncateAt.END);
        yazi.addView(adT);

        String surum = m != null && m.version != null ? "v" + m.version : "";
        String aciklama = m != null && m.description != null ? m.description : "";
        String alt = (surum + (aciklama.isEmpty() ? "" : " · " + aciklama)).trim();
        if (alt.isEmpty()) alt = e.id;
        TextView altT = Ui.metin(this, alt, 12, renk(R.color.ox_ikincil));
        altT.setSingleLine(true);
        altT.setEllipsize(TextUtils.TruncateAt.END);
        yazi.addView(altT);
        satir.addView(yazi, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView durumT = Ui.metin(this, acik ? "Açık" : "Kapalı", 11.5f,
                acik ? renk(R.color.ox_mavi) : renk(R.color.ox_ikincil));
        durumT.setPadding(dp(8), dp(3), dp(8), dp(3));
        durumT.setBackground(Ui.yuvarlak(this, renk(R.color.ox_zemin), 10));
        satir.addView(durumT);

        if (m != null && m.allowedInPrivateBrowsing) {
            TextView gizliT = Ui.metin(this, "Gizli", 11.5f, renk(R.color.ox_turuncu));
            gizliT.setPadding(dp(8), dp(3), dp(0), dp(3));
            satir.addView(gizliT);
        }

        satir.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (sira >= 0 && sira < eklentiler.size()) eylemMenusu(eklentiler.get(sira));
            }
        });
        return satir;
    }

    private void xpiKutusunuTazele() {
        if (xpiKutu == null) return;
        xpiKutu.removeAllViews();
        File klasor = null;
        try {
            klasor = Indirme.klasor(this);
        } catch (Throwable ignored) {
        }
        if (klasor == null) return;
        File[] dosyalar = klasor.listFiles();
        List<File> xpiler = new ArrayList<>();
        if (dosyalar != null) {
            for (File f : dosyalar) {
                if (f.isFile() && f.getName().toLowerCase(Locale.ROOT).endsWith(".xpi")) xpiler.add(f);
            }
        }
        if (xpiler.isEmpty()) return;
        bolumBasligi(xpiKutu, "İndirilen eklenti dosyaları (.xpi)", 0);
        for (final File f : xpiler) {
            LinearLayout satir = new LinearLayout(this);
            satir.setOrientation(LinearLayout.HORIZONTAL);
            satir.setGravity(Gravity.CENTER_VERTICAL);
            satir.setBackground(Ui.yuvarlak(this, renk(R.color.ox_kart), 12));
            satir.setPadding(dp(12), dp(11), dp(12), dp(11));
            satir.setClickable(true);
            LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            slp.bottomMargin = dp(8);
            satir.setLayoutParams(slp);

            ImageView ik = Ui.ikon(this, R.drawable.ic_dosya, 22, renk(R.color.ox_turuncu));
            LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(dp(22), dp(22));
            ilp.rightMargin = dp(12);
            satir.addView(ik, ilp);

            LinearLayout yazi = new LinearLayout(this);
            yazi.setOrientation(LinearLayout.VERTICAL);
            TextView adT = Ui.kalinMetin(this, f.getName(), 14, renk(R.color.ox_metin));
            adT.setSingleLine(true);
            adT.setEllipsize(TextUtils.TruncateAt.MIDDLE);
            yazi.addView(adT);
            TextView altT = Ui.metin(this, Indirme.boyutYazi(f.length()) + " · dokun → kur",
                    12, renk(R.color.ox_ikincil));
            yazi.addView(altT);
            satir.addView(yazi, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            satir.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    sorKur(f);
                }
            });
            xpiKutu.addView(satir);
        }
    }

    private void eylemMenusu(final WebExtension e) {
        final WebExtension.MetaData m = e.metaData;
        final boolean acik = m == null || m.enabled;
        final boolean gizliIzinli = m != null && m.allowedInPrivateBrowsing;
        List<String> sec = new ArrayList<>();
        sec.add(acik ? "Devre dışı bırak" : "Etkinleştir");
        sec.add("Kaldır");
        sec.add(gizliIzinli ? "Gizli sekmede çalışmasın" : "Gizli sekmede çalışsın");
        sec.add("Ayrıntılar");
        final String amo = m != null ? m.amoListingUrl : null;
        if (amo != null && !amo.isEmpty()) sec.add("AMO sayfası");

        new AlertDialog.Builder(this)
                .setTitle(EklentiPrompt.eklentiAdi(e))
                .setItems(sec.toArray(new String[0]), new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int w) {
                        WebExtensionController c = denetleyici();
                        if (c == null) return;
                        try {
                            if (w == 0) {
                                // Etkinleştir / devre dışı bırak — sonucu bekleyip öyle tazele.
                                // (Önceden tazele() hemen çağrılıyordu; list() işlem bitmeden eski
                                //  durumu döndürdüğü için eklenti "kapatıldı" görünüp bir daha
                                //  etkinleştirilemiyordu.)
                                try {
                                    GeckoResult<WebExtension> sonuc = acik
                                            ? c.disable(e, WebExtension.DisabledFlags.USER)
                                            : c.enable(e, WebExtensionController.EnableSource.USER);
                                    durum((acik ? "Devre dışı bırakılıyor: " : "Etkinleştiriliyor: ")
                                            + EklentiPrompt.eklentiAdi(e));
                                    sonuc.accept(new GeckoResult.Consumer<WebExtension>() {
                                        @Override
                                        public void accept(final WebExtension yeni) {
                                            Ekran.sonra(new Runnable() {
                                                @Override
                                                public void run() {
                                                    boolean simdiAcik = yeni != null
                                                            && yeni.metaData != null && yeni.metaData.enabled;
                                                    durum(EklentiPrompt.eklentiAdi(e)
                                                            + (simdiAcik ? " etkinleştirildi" : " devre dışı bırakıldı"));
                                                    tazele();
                                                    tazeleGecikmeli();
                                                }
                                            });
                                        }
                                    }, new GeckoResult.Consumer<Throwable>() {
                                        @Override
                                        public void accept(final Throwable hata) {
                                            Ekran.sonra(new Runnable() {
                                                @Override
                                                public void run() {
                                                    Cokme.kaydet(hata);
                                                    String neden = hata == null ? "?"
                                                            : hata.getClass().getSimpleName()
                                                            + (hata.getMessage() == null ? "" : ": " + hata.getMessage());
                                                    durum("İşlem başarısız: " + neden);
                                                    tazele();
                                                }
                                            });
                                        }
                                    });
                                } catch (Throwable ex) {
                                    Cokme.kaydet(ex);
                                    durum("İşlem başarısız: " + ex.getClass().getSimpleName());
                                }
                            } else if (w == 1) {
                                new AlertDialog.Builder(EklentiEkrani.this)
                                        .setTitle("Kaldırılsın mı?")
                                        .setMessage(EklentiPrompt.eklentiAdi(e) + " kaldırılacak.")
                                        .setPositiveButton("Kaldır", new DialogInterface.OnClickListener() {
                                            @Override
                                            public void onClick(DialogInterface d, int w) {
                                                try {
                                                    WebExtensionController cc = denetleyici();
                                                    if (cc != null) {
                                                        cc.uninstall(e).accept(new GeckoResult.Consumer<Void>() {
                                                            @Override
                                                            public void accept(Void v) {
                                                                Ekran.sonra(new Runnable() {
                                                                    @Override
                                                                    public void run() {
                                                                        tazele();
                                                                    }
                                                                });
                                                            }
                                                        }, new GeckoResult.Consumer<Throwable>() {
                                                            @Override
                                                            public void accept(Throwable hata) {
                                                                Ekran.sonra(new Runnable() {
                                                                    @Override
                                                                    public void run() {
                                                                        tazele();
                                                                    }
                                                                });
                                                            }
                                                        });
                                                    }
                                                } catch (Throwable ignored) {
                                                }
                                            }
                                        })
                                        .setNegativeButton("İptal", null)
                                        .show();
                            } else if (w == 2) {
                                // Gizli sekmede çalışma iznini tek eklenti için değiştir
                                try {
                                    c.setAllowedInPrivateBrowsing(e, !gizliIzinli);
                                    durum(EklentiPrompt.eklentiAdi(e)
                                            + (gizliIzinli ? ": gizli sekmede kapatıldı"
                                            : ": gizli sekmede açıldı"));
                                } catch (Throwable ignored) {
                                }
                                tazele();
                            } else if (w == 3) {
                                StringBuilder sb = new StringBuilder();
                                sb.append("Ad: ").append(EklentiPrompt.eklentiAdi(e)).append("\n");
                                sb.append("Kimlik: ").append(e.id).append("\n");
                                sb.append("Sürüm: ").append(m != null ? m.version : "?").append("\n");
                                sb.append("Açıklama: ").append(m != null && m.description != null
                                        ? m.description : "—").append("\n");
                                sb.append("Durum: ").append(acik ? "Açık" : "Kapalı").append("\n");
                                sb.append("Gizli sekmede: ")
                                        .append(gizliIzinli ? "çalışır" : "kapalı").append("\n");
                                sb.append("Kaynak: ").append(e.location);
                                new AlertDialog.Builder(EklentiEkrani.this)
                                        .setTitle("Eklenti ayrıntıları")
                                        .setMessage(sb.toString())
                                        .setPositiveButton("Tamam", null)
                                        .show();
                            } else if (w == 4) {
                                amoAcBasla(amo);
                            }
                        } catch (Throwable ex) {
                            EklentiPrompt.bilgi(EklentiEkrani.this, "İşlem yapılamadı");
                        }
                    }
                })
                .show();
    }

    /** Verilen adresi tarayıcıda açar (bu ekranı kapatmaz). */
    private void amoAcBasla(String adres) {
        try {
            Intent i = new Intent(this, AnaEkran.class);
            i.setAction(Intent.ACTION_VIEW);
            i.setData(Uri.parse(adres));
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
            startActivity(i);
            finish();
        } catch (Throwable ignored) {
        }
    }

    private void xpiSec() {
        try {
            Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            i.addCategory(Intent.CATEGORY_OPENABLE);
            i.setType("*/*");
            startActivityForResult(Intent.createChooser(i, "Eklenti dosyası (.xpi) seç"), ISTEK_XPI);
        } catch (Exception e) {
            Toast.makeText(this, "Dosya seçici açılamadı", Toast.LENGTH_SHORT).show();
        }
    }

    private void adrestenKur() {
        final EditText giris = new EditText(this);
        giris.setHint("https://.../eklenti.xpi  veya  AMO sayfası");
        giris.setTextColor(renk(R.color.ox_metin));
        giris.setHintTextColor(renk(R.color.ox_ikincil));
        new AlertDialog.Builder(this)
                .setTitle("Adresten eklenti kur")
                .setMessage("İmzalı .xpi dosyasının adresini ya da addons.mozilla.org sayfasının adresini yaz.")
                .setView(giris)
                .setPositiveButton("Kur", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int w) {
                        kurAdres(giris.getText().toString().trim());
                    }
                })
                .setNegativeButton("İptal", null)
                .show();
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != ISTEK_XPI || resultCode != RESULT_OK || data == null || data.getData() == null) return;
        try {
            Uri u = data.getData();
            File klasor = new File(getFilesDir(), "eklentiler");
            if (!klasor.exists()) klasor.mkdirs();
            File hedef = new File(klasor, "eklenti-" + System.currentTimeMillis() + ".xpi");
            InputStream in = getContentResolver().openInputStream(u);
            if (in == null) {
                Toast.makeText(this, "Dosya okunamadı", Toast.LENGTH_SHORT).show();
                return;
            }
            FileOutputStream o = new FileOutputStream(hedef);
            byte[] b = new byte[32 * 1024];
            int r;
            while ((r = in.read(b)) > 0) o.write(b, 0, r);
            o.close();
            in.close();
            kurDosya(hedef);
        } catch (Throwable e) {
            Cokme.kaydet(e);
            Toast.makeText(this, "Eklenti okunamadı: " + e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    /** Bir .xpi dosyasını kurmadan önce kullanıcıya sorar. */
    private void sorKur(final File xpi) {
        if (xpi == null || !xpi.exists()) return;
        new AlertDialog.Builder(this)
                .setTitle("Eklenti kurulsun mu?")
                .setMessage(xpi.getName() + "\n" + Indirme.boyutYazi(xpi.length())
                        + "\n\nDosyadan kurulacak. İzinler bir sonraki adımda sorulur.")
                .setPositiveButton("Kur", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int w) {
                        kurDosya(xpi);
                    }
                })
                .setNegativeButton("Vazgeç", null)
                .show();
    }

    private void kurDosya(File xpi) {
        try {
            durum("Kuruluyor: " + xpi.getName());
            kur("file://" + xpi.getAbsolutePath());
        } catch (Throwable e) {
            Cokme.kaydet(e);
            durum("Kurulamadı: " + e.getClass().getSimpleName());
        }
    }

    private void kurAdres(String adres) {
        if (adres == null || adres.isEmpty()) return;
        if (!adres.startsWith("http://") && !adres.startsWith("https://")
                && !adres.startsWith("file://")) {
            Toast.makeText(this, "Adres http(s):// ile başlamalı", Toast.LENGTH_SHORT).show();
            return;
        }
        kur(adres);
    }

    /** Eklentiyi GeckoView'a kurar; izin penceresini EklentiPrompt sorar. */
    private void kur(String adres) {
        WebExtensionController d = denetleyici();
        if (d == null) {
            durum("GeckoView eklenti altyapısı hazır değil.");
            return;
        }
        try {
            durum("Kuruluyor…");
            GeckoResult<WebExtension> sonuc = adres.startsWith("file://")
                    ? d.install(adres, WebExtensionController.INSTALLATION_METHOD_FROM_FILE)
                    : d.install(adres);
            sonuc.accept(new GeckoResult.Consumer<WebExtension>() {
                @Override
                public void accept(final WebExtension e) {
                    Ekran.sonra(new Runnable() {
                        @Override
                        public void run() {
                            durum("Kuruldu: " + EklentiPrompt.eklentiAdi(e));
                            // Yeni eklentiye gizli sekme varsayılanını uygula
                            try {
                                if (Ayarlar.eklentiGizli() && denetleyici() != null) {
                                    denetleyici().setAllowedInPrivateBrowsing(e, true);
                                }
                            } catch (Throwable ignored) {
                            }
                            tazele();
                            EklentiPrompt.bilgi(EklentiEkrani.this, "Eklenti kuruldu");
                        }
                    });
                }
            }, new GeckoResult.Consumer<Throwable>() {
                @Override
                public void accept(final Throwable e) {
                    Ekran.sonra(new Runnable() {
                        @Override
                        public void run() {
                            Cokme.kaydet(e);
                            String neden = e.getClass().getSimpleName()
                                    + (e.getMessage() == null || e.getMessage().isEmpty()
                                    ? "" : " — " + e.getMessage());
                            durum("Kurulamadı: " + neden);
                            EklentiPrompt.bilgi(EklentiEkrani.this,
                                    "Kurulamadı: " + e.getClass().getSimpleName());
                        }
                    });
                }
            });
        } catch (Throwable e) {
            Cokme.kaydet(e);
            durum("Kurulamadı: " + e.getClass().getSimpleName());
        }
    }

    /** Durum çubuğu: zemin tema rengi, simgeler gece/gündüz moduna göre. */
    private void durumCubugu() {
        int zemin = renk(R.color.ox_zemin);
        getWindow().setStatusBarColor(zemin);
        getWindow().setNavigationBarColor(zemin);
        boolean gece = (getResources().getConfiguration().uiMode
                & android.content.res.Configuration.UI_MODE_NIGHT_MASK)
                == android.content.res.Configuration.UI_MODE_NIGHT_YES;
        int f = getWindow().getDecorView().getSystemUiVisibility();
        if (gece) {
            f &= ~(View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
        } else {
            f |= View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
        }
        getWindow().getDecorView().setSystemUiVisibility(f);
    }
}
