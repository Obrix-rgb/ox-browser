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

import java.util.ArrayList;
import java.util.List;

/**
 * Sekmeler ekranı (IronFox tarzı): iki ayrı pencere — Normal ve Gizli.
 *
 * Üstte "Normal · Gizli" pencere seçici ve tümünü kapat; ortada seçili pencerenin
 * iki sütunlu sekme kartları; altta "Sekme ara" hapı ve yeni sekme (+) düğmesi.
 * + düğmesi seçili pencerede yeni sekme açar (Normal penceresindeyken normal,
 * Gizli penceresindeyken gizli sekme).
 */
final class SekmePaneli {

    private SekmePaneli() {
    }

    /** Bir sekme kartının gösterilecek bilgileri. */
    static final class SekmeBilgi {
        /** Sekmenin AnaEkran sekmeler listesindeki sırası. */
        int sira;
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

        void tumuKapat(boolean gizli);

        void arama();

        /** Pencere değişti (Normal ↔ Gizli). */
        void pencere(boolean gizli);
    }

    /**
     * Sekmeler ekranını açar.
     *
     * @param liste    tüm sekmeler (gizli ve normal birlikte)
     * @param gizliMod açılışta hangi pencere görünsün (true = Gizli)
     */
    static void ac(final Activity act, final FrameLayout katman, final List<SekmeBilgi> liste,
                   boolean gizliMod, final Dinleyici dinleyici, final Runnable kapaninca) {
        final int zemin = Ui.renk(act, R.color.ox_zemin);
        final int metin = Ui.renk(act, R.color.ox_metin);
        final int ikincil = Ui.renk(act, R.color.ox_ikincil);
        final int mavi = Ui.renk(act, R.color.ox_mavi);
        final int yuzey = Ui.renk(act, R.color.ox_yuzey);

        katman.removeAllViews();
        katman.setVisibility(View.VISIBLE);
        katman.setBackgroundColor(zemin);
        katman.setClickable(true);
        katman.setOnClickListener(null);

        final boolean[] mod = {gizliMod};
        final FrameLayout[] icerikKabiRef = new FrameLayout[1];

        LinearLayout kok = new LinearLayout(act);
        kok.setOrientation(LinearLayout.VERTICAL);
        kok.setBackgroundColor(zemin);
        kok.setFitsSystemWindows(true);

        // ---- üst çubuk: Normal | Gizli pencereleri + tümünü kapat ----
        LinearLayout ust = new LinearLayout(act);
        ust.setOrientation(LinearLayout.HORIZONTAL);
        ust.setGravity(Gravity.CENTER_VERTICAL);
        ust.setBackgroundColor(zemin);
        ust.setPadding(Ui.dp(act, 4), 0, Ui.dp(act, 4), 0);

        final TextView normalYazi = Ui.metin(act, "Normal (" + say(liste, false) + ")", 14, ikincil);
        final View normalCizgi = new View(act);
        normalCizgi.setBackgroundColor(mavi);
        final LinearLayout normalDugme = paneDugmesi(act, normalYazi, normalCizgi);

        final TextView gizliYazi = Ui.metin(act, "Gizli (" + say(liste, true) + ")", 14, ikincil);
        final View gizliCizgi = new View(act);
        gizliCizgi.setBackgroundColor(mavi);
        final LinearLayout gizliDugme = paneDugmesi(act, gizliYazi, gizliCizgi);

        normalDugme.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (!mod[0]) return;
                mod[0] = false;
                paneDugmesiTazele(normalYazi, normalCizgi, true, metin, ikincil);
                paneDugmesiTazele(gizliYazi, gizliCizgi, false, metin, ikincil);
                paneYenile(act, icerikKabiRef[0], liste, false, dinleyici);
                dinleyici.pencere(false);
            }
        });
        ust.addView(normalDugme, new LinearLayout.LayoutParams(0, Ui.dp(act, 52), 1f));

        gizliDugme.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (mod[0]) return;
                mod[0] = true;
                paneDugmesiTazele(gizliYazi, gizliCizgi, true, metin, ikincil);
                paneDugmesiTazele(normalYazi, normalCizgi, false, metin, ikincil);
                paneYenile(act, icerikKabiRef[0], liste, true, dinleyici);
                dinleyici.pencere(true);
            }
        });
        ust.addView(gizliDugme, new LinearLayout.LayoutParams(0, Ui.dp(act, 52), 1f));

        ImageView silD = Ui.ikon(act, R.drawable.ic_sil, 24, metin);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(Ui.dp(act, 48), Ui.dp(act, 48));
        silD.setLayoutParams(slp);
        silD.setScaleType(ImageView.ScaleType.CENTER);
        silD.setContentDescription("Bu penceredeki sekmeleri kapat");
        silD.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                dinleyici.tumuKapat(mod[0]);
            }
        });
        ust.addView(silD);
        kok.addView(ust, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(act, 52)));

        paneDugmesiTazele(normalYazi, normalCizgi, !gizliMod, metin, ikincil);
        paneDugmesiTazele(gizliYazi, gizliCizgi, gizliMod, metin, ikincil);

        // ---- pencere içeriği (seçili pencereye göre değişir) ----
        FrameLayout icerikKabi = new FrameLayout(act);
        icerikKabiRef[0] = icerikKabi;
        kok.addView(icerikKabi, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        paneYenile(act, icerikKabi, liste, gizliMod, dinleyici);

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
        artiKutu.setContentDescription("Yeni sekme");
        ImageView arti = Ui.ikon(act, R.drawable.ic_arti, 26, zemin);
        arti.setLayoutParams(new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        arti.setScaleType(ImageView.ScaleType.CENTER);
        artiKutu.addView(arti);
        artiKutu.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                dinleyici.yeniSekme(mod[0]);
            }
        });
        alt.addView(artiKutu);

        kok.addView(alt, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        katman.addView(kok, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
    }

    /** Pencere düğmesi: etiket + alt çizgi. */
    private static LinearLayout paneDugmesi(Activity act, TextView yazi, View cizgi) {
        LinearLayout d = new LinearLayout(act);
        d.setOrientation(LinearLayout.VERTICAL);
        d.setGravity(Gravity.CENTER);
        d.setClickable(true);
        yazi.setGravity(Gravity.CENTER);
        d.addView(yazi);
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(act, 3));
        clp.topMargin = Ui.dp(act, 6);
        clp.leftMargin = Ui.dp(act, 26);
        clp.rightMargin = Ui.dp(act, 26);
        d.addView(cizgi, clp);
        return d;
    }

    private static void paneDugmesiTazele(TextView yazi, View cizgi, boolean secili,
                                          int metin, int ikincil) {
        if (yazi != null) {
            yazi.setTextColor(secili ? metin : ikincil);
            yazi.setTypeface(secili ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
        }
        if (cizgi != null) cizgi.setVisibility(secili ? View.VISIBLE : View.INVISIBLE);
    }

    private static int say(List<SekmeBilgi> liste, boolean gizli) {
        int n = 0;
        for (SekmeBilgi b : liste) {
            if (b.gizli == gizli) n++;
        }
        return n;
    }

    /** Seçili pencerenin içeriğini (kart ızgarası ya da boş durum) yeniler. */
    private static void paneYenile(final Activity act, final FrameLayout kap,
                                   final List<SekmeBilgi> tumListe, final boolean gizli,
                                   final Dinleyici dinleyici) {
        if (kap == null) return;
        final List<SekmeBilgi> liste = new ArrayList<>();
        for (SekmeBilgi b : tumListe) {
            if (b.gizli == gizli) liste.add(b);
        }
        kap.removeAllViews();

        if (liste.isEmpty()) {
            LinearLayout bos = new LinearLayout(act);
            bos.setOrientation(LinearLayout.VERTICAL);
            bos.setGravity(Gravity.CENTER);
            bos.setPadding(Ui.dp(act, 32), Ui.dp(act, 40), Ui.dp(act, 32), Ui.dp(act, 40));
            ImageView im = Ui.ikon(act, gizli ? R.drawable.ic_gizli : R.drawable.ic_tab, 40,
                    Ui.renk(act, R.color.ox_ikincil));
            im.setAlpha(0.55f);
            bos.addView(im, new LinearLayout.LayoutParams(Ui.dp(act, 40), Ui.dp(act, 40)));
            TextView b1 = Ui.kalinMetin(act, gizli ? "Gizli sekme yok" : "Açık sekme yok", 16,
                    Ui.renk(act, R.color.ox_metin));
            b1.setGravity(Gravity.CENTER);
            LinearLayout.LayoutParams lp1 = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp1.topMargin = Ui.dp(act, 14);
            bos.addView(b1, lp1);
            TextView b2 = Ui.metin(act, "Aşağıdaki + düğmesiyle "
                    + (gizli ? "gizli sekme" : "sekme") + " aç", 13, Ui.renk(act, R.color.ox_ikincil));
            b2.setGravity(Gravity.CENTER);
            LinearLayout.LayoutParams lp2 = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp2.topMargin = Ui.dp(act, 6);
            bos.addView(b2, lp2);
            kap.addView(bos, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                    Gravity.CENTER));
            return;
        }

        final int metin = Ui.renk(act, R.color.ox_metin);
        final int ikincil = Ui.renk(act, R.color.ox_ikincil);
        final int kart = Ui.renk(act, R.color.ox_kart);
        final int kartSecili = Ui.renk(act, R.color.ox_kart_secili);
        final int mavi = Ui.renk(act, R.color.ox_mavi);
        final int cizgi = Ui.renk(act, R.color.ox_cizgi);

        GridView izgara = new GridView(act);
        izgara.setNumColumns(2);
        izgara.setHorizontalSpacing(Ui.dp(act, 10));
        izgara.setVerticalSpacing(Ui.dp(act, 10));
        izgara.setPadding(Ui.dp(act, 10), Ui.dp(act, 6), Ui.dp(act, 10), Ui.dp(act, 10));
        izgara.setClipToPadding(false);
        izgara.setSelector(new ColorDrawable(Color.TRANSPARENT));
        izgara.setBackgroundColor(Color.TRANSPARENT);
        izgara.setStretchMode(GridView.STRETCH_COLUMN_WIDTH);
        izgara.setVerticalScrollBarEnabled(false);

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
                return liste.get(i).sira;
            }

            @Override
            public View getView(int i, View donustur, ViewGroup ana) {
                final SekmeBilgi s = liste.get(i);
                FrameLayout dis = new FrameLayout(act);
                dis.setLayoutParams(new AbsListView.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, kartYuksekligi));

                LinearLayout kutu = new LinearLayout(act);
                kutu.setOrientation(LinearLayout.VERTICAL);
                kutu.setBackground(Ui.cerceveli(act, s.etkin ? kartSecili : kart,
                        s.etkin ? mavi : cizgi, 14, s.etkin ? 2f : 1f));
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
                kapatD.setBackground(Ui.yuvarlak(act, kart, 15));
                kapatD.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        dinleyici.kapat(s.sira);
                    }
                });
                dis.addView(kapatD);

                dis.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        dinleyici.sec(s.sira);
                    }
                });
                return dis;
            }
        });
        kap.addView(izgara, new FrameLayout.LayoutParams(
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
