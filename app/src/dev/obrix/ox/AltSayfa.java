package dev.obrix.ox;

import android.app.Activity;
import android.graphics.Color;
import android.graphics.Typeface;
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
 * Alt sayfa (bottom sheet): ekranın altından açılan, Chrome tarzı madde listesi.
 * Menü, sekmeler, geçmiş, yer imleri, site bilgisi gibi listeler bunu kullanır.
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

    /** Liste içeriğini üreten sağlayıcı (menü listesi, sekme listesi ...). */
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
     * @param koyu      gizli sekmede koyu görünüm
     * @param kapaninca kapatıldığında çağrılır (geri tuşu için durumu sıfırlar)
     */
    static void ac(final Activity act, final FrameLayout katman, final String baslik,
                   final boolean koyu, final Saglayici saglayici, final Runnable kapaninca) {
        final int zemin = Ui.renk(act, koyu ? R.color.ox_koyu_yuzey : R.color.ox_zemin);
        final int metin = Ui.renk(act, koyu ? R.color.ox_koyu_metin : R.color.ox_metin);
        final int ikincil = Ui.renk(act, koyu ? R.color.ox_koyu_ikincil : R.color.ox_ikincil);
        final int cizgi = koyu ? 0x1FFFFFFF : 0x14000000;

        katman.removeAllViews();
        katman.setVisibility(View.VISIBLE);
        katman.setBackgroundColor(0x99000000);
        katman.setClickable(true);
        katman.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                kapat(katman, kapaninca);
            }
        });

        final LinearLayout kutu = new LinearLayout(act);
        kutu.setOrientation(LinearLayout.VERTICAL);
        kutu.setBackground(Ui.ustYuvarlak(act, zemin, 18));
        kutu.setClickable(true);

        // Başlık satırı
        LinearLayout bas = new LinearLayout(act);
        bas.setOrientation(LinearLayout.HORIZONTAL);
        bas.setGravity(Gravity.CENTER_VERTICAL);
        bas.setPadding(Ui.dp(act, 18), Ui.dp(act, 14), Ui.dp(act, 10), Ui.dp(act, 6));
        TextView b = Ui.kalinMetin(act, baslik == null ? "" : baslik, 17, metin);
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
        liste.setSelector(new android.graphics.drawable.ColorDrawable(0x1F000000));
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

        int icerikYuksekligi = Math.min(Ui.dp(act, 64) * Math.max(1, saglayici.adet()) + Ui.dp(act, 64),
                (int) (Ui.ekranYuksekligi(act) * 0.76f));
        kutu.addView(liste, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, icerikYuksekligi));

        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.gravity = Gravity.BOTTOM;
        katman.addView(kutu, lp);

        // yukarıdan kayma
        kutu.setTranslationY(icerikYuksekligi + Ui.dp(act, 80));
        kutu.animate().translationY(0f).setDuration(170).setInterpolator(new DecelerateInterpolator()).start();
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
    static Saglayici maddeler(final Activity act, final List<Madde> maddeler, final boolean koyu,
                              final Runnable kapatKomutu) {
        final int metin = Ui.renk(act, koyu ? R.color.ox_koyu_metin : R.color.ox_metin);
        final int ikincil = Ui.renk(act, koyu ? R.color.ox_koyu_ikincil : R.color.ox_ikincil);
        final int mavi = Ui.renk(act, R.color.ox_mavi);
        final int cizgi = koyu ? 0x1FFFFFFF : 0x14000000;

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
                satir.setPadding(Ui.dp(act, 18), Ui.dp(act, 12), Ui.dp(act, 18), Ui.dp(act, 12));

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
