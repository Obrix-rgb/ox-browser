package dev.obrix.ox;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.graphics.Typeface;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/** İndirilenler ekranı: dosya türü simgesi, ad, boyut, tarih; dokun=aç, uzun bas=seçenekler. */
public class IndirmelerEkrani extends Activity {

    private LinearLayout icerik;
    private LinearLayout aktifKutu;
    private TextView aktifYazi;
    private ProgressBar aktifCubuk;
    private final Handler zamanlayici = new Handler(Looper.getMainLooper());
    private boolean acik;
    private int sonDosyaSayisi = -1;
    private boolean sonAktifVardi;

    private int dp(float v) {
        return Ui.dp(this, v);
    }

    private int renk(int id) {
        return Ui.renk(this, id);
    }

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        ScrollView sc = new ScrollView(this);
        sc.setBackgroundColor(renk(R.color.ox_zemin));
        sc.setFitsSystemWindows(true);
        icerik = new LinearLayout(this);
        icerik.setOrientation(LinearLayout.VERTICAL);
        icerik.setPadding(dp(16), dp(12), dp(16), dp(30));
        sc.addView(icerik);
        setContentView(sc);
    }

    @Override
    protected void onResume() {
        super.onResume();
        Ekran.gorundu(this);
        acik = true;
        ciz();
        zamanlayici.postDelayed(aktifDongu, 400);
    }

    @Override
    protected void onPause() {
        super.onPause();
        Ekran.gizlendi(this);
        acik = false;
        zamanlayici.removeCallbacks(aktifDongu);
    }

    private final Runnable aktifDongu = new Runnable() {
        @Override
        public void run() {
            if (!acik) return;
            aktifGuncelle();
            zamanlayici.postDelayed(this, 400);
        }
    };

    /**
     * İndirme sürerken ilerleme kartını günceller. İndirme bitince (ya da dosya listesi
     * değişince) listeyi yeniden çizer — önceden yalnızca aktifKutu gizlenirdi, ekran
     * "İndirilenler" başlığıyla boş kalırdı (kullanıcı çıkıp geri girince dosya görünüyordu).
     */
    private void aktifGuncelle() {
        String ad = Indirme.aktifAd;
        boolean aktifVardi = ad != null;
        int sayi = 0;
        try {
            sayi = Indirme.dosyalar(this).size();
        } catch (Throwable ignored) {
        }
        if (sayi != sonDosyaSayisi || (sonAktifVardi && !aktifVardi)) {
            sonAktifVardi = aktifVardi;
            ciz();
            return;
        }
        sonAktifVardi = aktifVardi;
        if (ad == null) {
            if (aktifKutu != null) aktifKutu.setVisibility(View.GONE);
            return;
        }
        if (aktifKutu == null) {
            ciz();
            return;
        }
        aktifKutu.setVisibility(View.VISIBLE);
        int y = Indirme.aktifYuzde;
        aktifYazi.setText("İndiriliyor: " + ad + (y >= 0 ? " · %" + y : ""));
        if (y >= 0) {
            aktifCubuk.setIndeterminate(false);
            aktifCubuk.setProgress(y);
        } else {
            aktifCubuk.setIndeterminate(true);
        }
    }

    private void ciz() {
        icerik.removeAllViews();

        // başlık satırı
        LinearLayout bas = new LinearLayout(this);
        bas.setOrientation(LinearLayout.HORIZONTAL);
        bas.setGravity(Gravity.CENTER_VERTICAL);
        bas.setPadding(0, dp(8), 0, dp(10));

        ImageView geri = Ui.ikon(this, R.drawable.ic_geri, 24, renk(R.color.ox_metin));
        geri.setLayoutParams(new LinearLayout.LayoutParams(dp(34), dp(40)));
        geri.setScaleType(ImageView.ScaleType.CENTER);
        geri.setContentDescription("Geri");
        geri.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                finish();
            }
        });
        bas.addView(geri);

        TextView b = Ui.kalinMetin(this, "İndirilenler", 22, renk(R.color.ox_metin));
        bas.addView(b, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        final List<File> dosyalar = Indirme.dosyalar(this);
        sonDosyaSayisi = dosyalar.size();
        if (!dosyalar.isEmpty()) {
            TextView temizle = Ui.metin(this, "Tümünü sil", 14, renk(R.color.ox_mavi));
            temizle.setPadding(dp(10), dp(8), dp(4), dp(8));
            temizle.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    tumunuSil();
                }
            });
            bas.addView(temizle);
        }
        icerik.addView(bas);

        // devam eden indirme kartı
        aktifKutu = new LinearLayout(this);
        aktifKutu.setOrientation(LinearLayout.VERTICAL);
        aktifKutu.setBackground(Ui.yuvarlak(this, renk(R.color.ox_yuzey), 14));
        aktifKutu.setPadding(dp(14), dp(12), dp(14), dp(14));
        aktifYazi = Ui.metin(this, "İndiriliyor…", 14, renk(R.color.ox_metin));
        aktifKutu.addView(aktifYazi);
        aktifCubuk = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        aktifCubuk.setMax(100);
        aktifCubuk.setProgressTintList(android.content.res.ColorStateList.valueOf(renk(R.color.ox_mavi)));
        LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(4));
        alp.topMargin = dp(10);
        aktifKutu.addView(aktifCubuk, alp);
        aktifKutu.setVisibility(View.GONE);
        icerik.addView(aktifKutu);

        if (dosyalar.isEmpty()) {
            if (Indirme.aktifAd == null) {
                TextView bos = Ui.metin(this,
                        "Henüz indirilen dosya yok.\n\nBir bağlantıya dokunduğunda indirilen PDF, resim, APK gibi dosyalar burada listelenir.",
                        14, renk(R.color.ox_ikincil));
                bos.setPadding(dp(4), dp(40), dp(4), 0);
                bos.setLineSpacing(dp(3), 1f);
                icerik.addView(bos);
            } else {
                aktifKutu.setVisibility(View.VISIBLE);
            }
            return;
        }

        SimpleDateFormat tar = new SimpleDateFormat("d MMM yyyy HH:mm", new Locale("tr", "TR"));

        for (final File f : dosyalar) {
            LinearLayout satir = new LinearLayout(this);
            satir.setOrientation(LinearLayout.HORIZONTAL);
            satir.setGravity(Gravity.CENTER_VERTICAL);
            satir.setPadding(dp(6), dp(12), dp(6), dp(12));
            satir.setBackgroundResource(android.R.drawable.list_selector_background);
            satir.setClickable(true);

            // tür dairesi
            TextView tur = Ui.kalinMetin(this, Indirme.turKisaltma(f), 11, renk(R.color.ox_mavi));
            tur.setGravity(Gravity.CENTER);
            tur.setBackground(Ui.yuvarlak(this, renk(R.color.ox_kart), 22));
            LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(dp(44), dp(44));
            tlp.rightMargin = dp(14);
            satir.addView(tur, tlp);

            LinearLayout yazi = new LinearLayout(this);
            yazi.setOrientation(LinearLayout.VERTICAL);
            TextView ad = Ui.metin(this, f.getName(), 15, renk(R.color.ox_metin));
            ad.setMaxLines(2);
            ad.setEllipsize(android.text.TextUtils.TruncateAt.MIDDLE);
            ad.setTypeface(Typeface.DEFAULT_BOLD);
            yazi.addView(ad);
            TextView alt = Ui.metin(this,
                    Indirme.boyutYazi(f.length()) + " · " + tar.format(new Date(f.lastModified())),
                    12, renk(R.color.ox_ikincil));
            LinearLayout.LayoutParams ylp2 = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            ylp2.topMargin = dp(2);
            yazi.addView(alt, ylp2);
            satir.addView(yazi, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            ImageView nokta = Ui.ikon(this, R.drawable.ic_uc_nokta, 20, renk(R.color.ox_ikincil));
            LinearLayout.LayoutParams nlp = new LinearLayout.LayoutParams(dp(36), dp(44));
            nokta.setLayoutParams(nlp);
            nokta.setScaleType(ImageView.ScaleType.CENTER);
            nokta.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    secenekler(f);
                }
            });
            satir.addView(nokta);

            satir.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    ac(f);
                }
            });
            satir.setOnLongClickListener(new View.OnLongClickListener() {
                @Override
                public boolean onLongClick(View v) {
                    secenekler(f);
                    return true;
                }
            });
            icerik.addView(satir);

            View cizgi = new View(this);
            cizgi.setBackgroundColor(renk(R.color.ox_cizgi));
            icerik.addView(cizgi, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, dp(0.7f))));
        }
    }

    private void ac(File f) {
        try {
            Intent i = Indirme.acmaNiyeti(this, f);
            if (f.getName().toLowerCase(Locale.ROOT).endsWith(".apk")) {
                startActivity(i);
            } else {
                startActivity(Intent.createChooser(i, "Aç"));
            }
        } catch (Exception e) {
            Toast.makeText(this, "Açacak uygulama bulunamadı", Toast.LENGTH_SHORT).show();
        }
    }

    private void secenekler(final File f) {
        String[] sec = {"Aç", "Paylaş", "Sil"};
        new AlertDialog.Builder(this)
                .setTitle(f.getName())
                .setItems(sec, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int w) {
                        if (w == 0) {
                            ac(f);
                        } else if (w == 1) {
                            try {
                                startActivity(Intent.createChooser(Indirme.paylasmaNiyeti(IndirmelerEkrani.this, f), "Paylaş"));
                            } catch (Exception e) {
                                Toast.makeText(IndirmelerEkrani.this, "Paylaşılamadı", Toast.LENGTH_SHORT).show();
                            }
                        } else {
                            if (f.delete()) {
                                Toast.makeText(IndirmelerEkrani.this, "Silindi", Toast.LENGTH_SHORT).show();
                                ciz();
                            }
                        }
                    }
                })
                .setNegativeButton("İptal", null)
                .show();
    }

    private void tumunuSil() {
        new AlertDialog.Builder(this)
                .setTitle("Tüm dosyalar silinsin mi?")
                .setMessage("İndirilenler klasöründeki bütün dosyalar silinecek.")
                .setPositiveButton("Sil", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int w) {
                        List<File> l = Indirme.dosyalar(IndirmelerEkrani.this);
                        for (File f : l) {
                            try {
                                f.delete();
                            } catch (Throwable ignored) {
                            }
                        }
                        ciz();
                    }
                })
                .setNegativeButton("İptal", null)
                .show();
    }
}
