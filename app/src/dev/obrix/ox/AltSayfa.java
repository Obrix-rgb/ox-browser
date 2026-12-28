package dev.obrix.ox;

import android.app.Activity;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.DecelerateInterpolator;
import android.widget.BaseAdapter;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;

import java.util.List;

/**
 * Alt sayfa (bottom sheet): ekranın altından açılan madde listesi.
 * Açık/koyu temaya renk kaynakları üzerinden uyum sağlar.
 */
final class AltSayfa {

    private AltSayfa() {
    }

    /** Tek bir liste maddesi: ikon + başlık + açıklama (+ seçili işareti) + eylem. */
    static final class Madde {
        final int ikon;
        final String ad;
        final String aciklama;
        final boolean secili;
        final Runnable eylem;

        Madde(int ikon, String ad, String aciklama, boolean secili, Runnable eylem) {
            this.ikon = ikon;
            this.ad = ad;
            this.aciklama = aciklama;
            this.secili = secili;
            this.eylem = eylem;
        }

        static Madde ayirici() {
            return new Madde(0, null, null, false, null);
        }
    }

    /** Liste içeriğini üreten sağlayıcı. */
    interface Saglayici {
        int adet();

        View gorunum(int sira, View donustur, ViewGroup ana);

        void tiklandi(int sira);
    }

    /**
     * Alt sayfayı açar.
     *
     * @param katman    ekranın en üstündeki karartma katmanı
     * @param baslik    sayfa başlığı (null olabilir)
     * @param kapaninca kapatıldığında çağrılır
     */
    static void ac(final Activity act, final FrameLayout katman, final String baslik,
                   final Saglayici saglayici, final Runnable kapaninca) {
        final int zemin = Ui.renk(act, R.color.ox_sheet);
        final int metin = Ui.renk(act, R.color.ox_metin);
        final int ikincil = Ui.renk(act, R.color.ox_ikincil);

        katman.removeAllViews();
        katman.setVisibility(View.VISIBLE);
        katman.setBackgroundColor(Ui.renk(act, R.color.ox_karartma));
        katman.setClickable(true);
        katman.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                kapat(katman, kapaninca);
            }
        });

        final LinearLayout kutu = new LinearLayout(act);
        kutu.setOrientation(LinearLayout.VERTICAL);
        kutu.setBackground(Ui.ustYuvarlak(act, zemin, 20));
        kutu.setClickable(true);
        kutu.setElevation(Ui.dp(act, 8));

        // Başlık satırı
        LinearLayout bas = new LinearLayout(act);
        bas.setOrientation(LinearLayout.HORIZONTAL);
        bas.setGravity(Gravity.CENTER_VERTICAL);
        bas.setPadding(Ui.dp(act, 20), Ui.dp(act, 16), Ui.dp(act, 10), Ui.dp(act, 8));
        TextView b = Ui.kalinMetin(act, baslik == null ? "" : baslik, 18, metin);
        b.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        bas.addView(b);
        ImageView kapatD = Ui.ikon(act, R.drawable.ic_kapat, 22, ikincil);
        LinearLayout.LayoutParams klp = new LinearLayout.LayoutParams(Ui.dp(act, 40), Ui.dp(act, 40));
        kapatD.setLayoutParams(klp);
        kapatD.setScaleType(ImageView.ScaleType.CENTER);
        kapatD.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                kapat(katman, kapaninca);
            }
        });
        bas.addView(kapatD);
        kutu.addView(bas);

        ListView liste = new ListView(act);
        liste.setDivider(null);
        liste.setDividerHeight(0);
        liste.setCacheColorHint(Color.TRANSPARENT);
        liste.setSelector(new ColorDrawable(Ui.renk(act, R.color.ox_secim)));
        liste.setBackgroundColor(Color.TRANSPARENT);
        final BaseAdapter adapter = new BaseAdapter() {
            @Override
            public int getCount() {
                return saglayici.adet();
            }

            @Override
            public Object getItem(int i) {
                return i;
            }

            @Override
            public long getItemId(int i) {
                return i;
            }

            @Override
            public View getView(int i, View donustur, ViewGroup ana) {
                return saglayici.gorunum(i, donustur, ana);
            }
        };
        liste.setAdapter(adapter);
        liste.setOnItemClickListener(new android.widget.AdapterView.OnItemClickListener() {
            @Override
            public void onItemClick(android.widget.AdapterView<?> p, View v, int sira, long id) {
                saglayici.tiklandi(sira);
            }
        });

        int icerikYuksekligi = Math.min(Ui.dp(act, 62) * Math.max(1, saglayici.adet()) + Ui.dp(act, 70),
                (int) (Ui.ekranYuksekligi(act) * 0.78f));
        kutu.addView(liste, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, icerikYuksekligi));

        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.gravity = Gravity.BOTTOM;
        katman.addView(kutu, lp);

        // alttan kayma animasyonu
        kutu.post(new Runnable() {
            @Override
            public void run() {
                kutu.setTranslationY(kutu.getHeight() + Ui.dp(act, 60));
                kutu.animate().translationY(0f).setDuration(180).setInterpolator(new DecelerateInterpolator()).start();
            }
        });
    }

    static void kapat(FrameLayout katman, Runnable kapaninca) {
        if (katman == null) return;
        katman.removeAllViews();
        katman.setVisibility(View.GONE);
        if (kapaninca != null) kapaninca.run();
    }

    static boolean acikMi(FrameLayout katman) {
        return katman != null && katman.getVisibility() == View.VISIBLE;
    }

    /** Maddeleri çizen sağlayıcı: ikon + başlık + açıklama + seçili işareti. */
    static Saglayici maddeler(final Activity act, final List<Madde> maddeler, final Runnable kapatKomutu) {
        final int metin = Ui.renk(act, R.color.ox_metin);
        final int ikincil = Ui.renk(act, R.color.ox_ikincil);
        final int mavi = Ui.renk(act, R.color.ox_mavi);
        final int cizgi = Ui.renk(act, R.color.ox_cizgi);

        return new Saglayici() {
            @Override
            public int adet() {
                return maddeler.size();
            }

            @Override
            public View gorunum(int sira, View donustur, ViewGroup ana) {
                Madde m = maddeler.get(sira);
                if (m.ad == null) {
                    View v = new View(act);
                    v.setBackgroundColor(cizgi);
                    v.setLayoutParams(new android.widget.AbsListView.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, Ui.dp(act, 0.7f))));
                    return v;
                }
                LinearLayout satir = new LinearLayout(act);
                satir.setOrientation(LinearLayout.HORIZONTAL);
                satir.setGravity(Gravity.CENTER_VERTICAL);
                satir.setPadding(Ui.dp(act, 20), Ui.dp(act, 12), Ui.dp(act, 20), Ui.dp(act, 12));

                if (m.ikon != 0) {
                    ImageView iv = Ui.ikon(act, m.ikon, 24, ikincil);
                    LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(Ui.dp(act, 24), Ui.dp(act, 24));
                    lp.rightMargin = Ui.dp(act, 18);
                    iv.setLayoutParams(lp);
                    satir.addView(iv);
                }

                LinearLayout yazi = new LinearLayout(act);
                yazi.setOrientation(LinearLayout.VERTICAL);
                TextView ad = Ui.metin(act, m.ad, 16, metin);
                yazi.addView(ad);
                if (m.aciklama != null && !m.aciklama.isEmpty()) {
                    TextView acik = Ui.metin(act, m.aciklama, 12.5f, ikincil);
                    acik.setSingleLine(true);
                    acik.setEllipsize(android.text.TextUtils.TruncateAt.MIDDLE);
                    yazi.addView(acik);
                }
                LinearLayout.LayoutParams ylp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                satir.addView(yazi, ylp);

                if (m.secili) {
                    TextView tik = Ui.kalinMetin(act, "✓", 18, mavi);
                    satir.addView(tik);
                }
                return satir;
            }

            @Override
            public void tiklandi(int sira) {
                Madde m = maddeler.get(sira);
                if (m == null || m.eylem == null) return;
                if (kapatKomutu != null) kapatKomutu.run();
                m.eylem.run();
            }
        };
    }
}
