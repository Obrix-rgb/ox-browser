package dev.obrix.ox;

import android.app.Activity;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AbsListView;
import android.widget.BaseAdapter;
import android.widget.FrameLayout;
import android.widget.GridView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.List;

/**
 * Sekmeler ekranı (IronFox tarzı): tam ekran kart ızgarası.
 *
 * Üstte gizli sekme · sekmeler · tümünü kapat; ortada iki sütunlu sekme kartları;
 * altta "Sekme ara" hapı ve yeni sekme (+) düğmesi.
 */
final class SekmePaneli {

    private SekmePaneli() {
    }

    /** Bir sekme kartının gösterilecek bilgileri. */
    static final class SekmeBilgi {
        String baslik;
        String adres;
        boolean gizli;
        boolean etkin;
        Bitmap resim;
    }

    interface Dinleyici {
        void sec(int sira);

        void kapat(int sira);

        void yeniSekme(boolean gizli);

        void tumuKapat();

        void arama();
    }

    static void ac(final Activity act, final FrameLayout katman, final List<SekmeBilgi> liste,
                   final Dinleyici dinleyici, final Runnable kapaninca) {
        final int zemin = Ui.renk(act, R.color.ox_zemin);
        final int metin = Ui.renk(act, R.color.ox_metin);
        final int ikincil = Ui.renk(act, R.color.ox_ikincil);
        final int kart = Ui.renk(act, R.color.ox_kart);
        final int kartSecili = Ui.renk(act, R.color.ox_kart_secili);
        final int mavi = Ui.renk(act, R.color.ox_mavi);
        final int yuzey = Ui.renk(act, R.color.ox_yuzey);

        katman.removeAllViews();
        katman.setVisibility(View.VISIBLE);
        katman.setBackgroundColor(zemin);
        katman.setClickable(true);
        katman.setOnClickListener(null);

        LinearLayout kok = new LinearLayout(act);
        kok.setOrientation(LinearLayout.VERTICAL);
        kok.setBackgroundColor(zemin);
        kok.setFitsSystemWindows(true);

        // ---- üst çubuk ----
        LinearLayout ust = new LinearLayout(act);
        ust.setOrientation(LinearLayout.HORIZONTAL);
        ust.setGravity(Gravity.CENTER_VERTICAL);
        ust.setBackgroundColor(zemin);
        ust.setPadding(Ui.dp(act, 6), 0, Ui.dp(act, 6), 0);

        ImageView gizliD = Ui.ikon(act, R.drawable.ic_gizli, 24, metin);
        LinearLayout.LayoutParams glp = new LinearLayout.LayoutParams(Ui.dp(act, 48), Ui.dp(act, 48));
        gizliD.setLayoutParams(glp);
        gizliD.setScaleType(ImageView.ScaleType.CENTER);
        gizliD.setContentDescription("Yeni gizli sekme");
        gizliD.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                dinleyici.yeniSekme(true);
            }
        });
        ust.addView(gizliD);

        // orta: başlık + alt çizgi
        LinearLayout orta = new LinearLayout(act);
        orta.setOrientation(LinearLayout.VERTICAL);
        orta.setGravity(Gravity.CENTER);
        orta.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f));
        TextView sayi = Ui.kalinMetin(act, liste.size() + " sekme", 16, metin);
        sayi.setGravity(Gravity.CENTER);
        orta.addView(sayi);
        View altCizgi = new View(act);
        altCizgi.setBackgroundColor(mavi);
        LinearLayout.LayoutParams aclp = new LinearLayout.LayoutParams(Ui.dp(act, 28), Ui.dp(act, 3));
        aclp.topMargin = Ui.dp(act, 6);
        orta.addView(altCizgi, aclp);
        ust.addView(orta);

        ImageView silD = Ui.ikon(act, R.drawable.ic_sil, 24, metin);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(Ui.dp(act, 48), Ui.dp(act, 48));
        silD.setLayoutParams(slp);
        silD.setScaleType(ImageView.ScaleType.CENTER);
        silD.setContentDescription("Tüm sekmeleri kapat");
        silD.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                dinleyici.tumuKapat();
            }
        });
        ust.addView(silD);
        kok.addView(ust, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(act, 52)));

        // ---- kart ızgarası ----
        GridView izgara = new GridView(act);
        izgara.setNumColumns(2);
        izgara.setHorizontalSpacing(Ui.dp(act, 10));
        izgara.setVerticalSpacing(Ui.dp(act, 10));
        izgara.setPadding(Ui.dp(act, 10), Ui.dp(act, 6), Ui.dp(act, 10), Ui.dp(act, 10));
        izgara.setClipToPadding(false);
        izgara.setSelector(new ColorDrawable(Color.TRANSPARENT));
        izgara.setBackgroundColor(Color.TRANSPARENT);
        izgara.setStretchMode(GridView.STRETCH_COLUMN_WIDTH);

        final int kartYuksekligi = Math.max(Ui.dp(act, 132), (int) (Ui.ekranGenisligi(act) * 0.30f));

        izgara.setAdapter(new BaseAdapter() {
            @Override
            public int getCount() {
                return liste.size();
            }

            @Override
            public Object getItem(int i) {
                return liste.get(i);
            }

            @Override
            public long getItemId(int i) {
                return i;
            }

            @Override
            public View getView(final int i, View donustur, ViewGroup ana) {
                final SekmeBilgi s = liste.get(i);
                FrameLayout dis = new FrameLayout(act);
                dis.setLayoutParams(new AbsListView.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, kartYuksekligi));

                LinearLayout kutu = new LinearLayout(act);
                kutu.setOrientation(LinearLayout.VERTICAL);
                kutu.setBackground(Ui.cerceveli(act, s.etkin ? kartSecili : kart,
                        s.etkin ? mavi : Ui.renk(act, R.color.ox_cizgi), 14, s.etkin ? 2f : 1f));
                kutu.setClipToOutline(true);
                kutu.setPadding(Ui.dp(act, 12), Ui.dp(act, 10), Ui.dp(act, 12), Ui.dp(act, 10));

                if (s.resim != null) {
                    ImageView res = new ImageView(act);
                    res.setImageBitmap(s.resim);
                    res.setScaleType(ImageView.ScaleType.CENTER_CROP);
                    kutu.addView(res, new LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(act, 68)));
                }

                LinearLayout ustSatir = new LinearLayout(act);
                ustSatir.setOrientation(LinearLayout.HORIZONTAL);
                ustSatir.setGravity(Gravity.CENTER_VERTICAL);
                if (s.gizli) {
                    ImageView g = Ui.ikon(act, R.drawable.ic_gizli, 14, ikincil);
                    LinearLayout.LayoutParams glp2 = new LinearLayout.LayoutParams(Ui.dp(act, 16), Ui.dp(act, 16));
                    glp2.rightMargin = Ui.dp(act, 5);
                    ustSatir.addView(g, glp2);
                }
                TextView ad = Ui.metin(act,
                        s.baslik == null || s.baslik.trim().isEmpty() ? "Yeni sekme" : s.baslik,
                        13.5f, metin);
                ad.setTypeface(Typeface.DEFAULT_BOLD);
                ad.setMaxLines(2);
                ad.setEllipsize(TextUtils.TruncateAt.END);
                ustSatir.addView(ad, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                kutu.addView(ustSatir);

                TextView host = Ui.metin(act, kisaHost(s.adres), 11.5f, ikincil);
                host.setSingleLine(true);
                host.setEllipsize(TextUtils.TruncateAt.END);
                LinearLayout.LayoutParams hlp2 = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                hlp2.topMargin = Ui.dp(act, 3);
                kutu.addView(host, hlp2);

                dis.addView(kutu, new FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

                // kapat düğmesi (sağ üst)
                ImageView kapatD = Ui.ikon(act, R.drawable.ic_kapat, 16, ikincil);
                FrameLayout.LayoutParams klp2 = new FrameLayout.LayoutParams(Ui.dp(act, 30), Ui.dp(act, 30));
                klp2.gravity = Gravity.TOP | Gravity.END;
                klp2.topMargin = Ui.dp(act, 2);
                klp2.rightMargin = Ui.dp(act, 2);
                kapatD.setLayoutParams(klp2);
                kapatD.setScaleType(ImageView.ScaleType.CENTER);
                kapatD.setBackground(Ui.yuvarlak(act, Ui.renk(act, R.color.ox_kart), 15));
                kapatD.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        dinleyici.kapat(i);
                    }
                });
                dis.addView(kapatD);

                dis.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        dinleyici.sec(i);
                    }
                });
                return dis;
            }
        });
        kok.addView(izgara, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        // ---- alt çubuk: arama hapı + yeni sekme ----
        LinearLayout alt = new LinearLayout(act);
        alt.setOrientation(LinearLayout.HORIZONTAL);
        alt.setGravity(Gravity.CENTER_VERTICAL);
        alt.setPadding(Ui.dp(act, 14), Ui.dp(act, 8), Ui.dp(act, 14), Ui.dp(act, 14));

        LinearLayout hap = new LinearLayout(act);
        hap.setOrientation(LinearLayout.HORIZONTAL);
        hap.setGravity(Gravity.CENTER_VERTICAL);
        hap.setBackground(Ui.yuvarlak(act, yuzey, 26));
        hap.setMinimumHeight(Ui.dp(act, 50));
        hap.setPadding(Ui.dp(act, 16), 0, Ui.dp(act, 16), 0);
        hap.setClickable(true);
        ImageView araIkon = Ui.ikon(act, R.drawable.ic_arama, 20, ikincil);
        LinearLayout.LayoutParams ailp = new LinearLayout.LayoutParams(Ui.dp(act, 20), Ui.dp(act, 20));
        ailp.rightMargin = Ui.dp(act, 12);
        hap.addView(araIkon, ailp);
        TextView araYazi = Ui.metin(act, "Sekme ara", 15, ikincil);
        hap.addView(araYazi);
        hap.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                dinleyici.arama();
            }
        });
        LinearLayout.LayoutParams hlp3 = new LinearLayout.LayoutParams(0, Ui.dp(act, 50), 1f);
        hlp3.rightMargin = Ui.dp(act, 12);
        alt.addView(hap, hlp3);

        FrameLayout artiKutu = new FrameLayout(act);
        artiKutu.setBackground(Ui.yuvarlak(act, mavi, 18));
        artiKutu.setLayoutParams(new LinearLayout.LayoutParams(Ui.dp(act, 52), Ui.dp(act, 52)));
        ImageView arti = Ui.ikon(act, R.drawable.ic_arti, 26, zemin);
        arti.setLayoutParams(new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        arti.setScaleType(ImageView.ScaleType.CENTER);
        artiKutu.addView(arti);
        artiKutu.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                dinleyici.yeniSekme(false);
            }
        });
        alt.addView(artiKutu);

        kok.addView(alt, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        katman.addView(kok, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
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

    private static String kisaHost(String adres) {
        if (adres == null || adres.trim().isEmpty()) return "Başlangıç sayfası";
        String u = adres.replace("https://", "").replace("http://", "");
        if (u.startsWith("www.")) u = u.substring(4);
        int kes = u.indexOf('/');
        if (kes > 0) u = u.substring(0, kes);
        return u.length() > 40 ? u.substring(0, 40) + "…" : u;
    }
}
