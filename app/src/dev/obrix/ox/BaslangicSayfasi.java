package dev.obrix.ox;

import android.content.Context;
import android.graphics.Typeface;
import android.text.Editable;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.TextUtils;
import android.text.style.ForegroundColorSpan;
import android.text.style.StyleSpan;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * Başlangıç sayfası (yeni sekme): OX logosu, arama kutusu (solunda arama motoru seçici)
 * ve kısayol döşemeleri. Tamamen yerel Android görünümleridir; web motoruna bağımlı değildir,
 * bu yüzden açılışta asla boş/ beyaz ekran kalmaz ve açık/koyu temaya kendiliğinden uyar.
 */
final class BaslangicSayfasi extends android.widget.ScrollView {

    interface Dinleyici {
        /** Arama kutusunda Enter'a basıldı ya da arama düğmesine dokunuldu. */
        void ara(String metin);

        /** Arama motoru simgesine dokunuldu (seçim sayfası açılır). */
        void motorSec();

        /** Kısayol döşemesine dokunuldu. */
        void kisayol(String adres);
    }

    static final String[][] KISAYOLLAR = {
            {"G", "Google", "https://www.google.com"},
            {"Y", "YouTube", "https://www.youtube.com"},
            {"W", "Vikipedi", "https://tr.wikipedia.org"},
            {"H", "GitHub", "https://github.com"},
            {"D", "DuckDuckGo", "https://duckduckgo.com"},
            {"X", "X", "https://x.com"},
            {"I", "Instagram", "https://www.instagram.com"},
            {"R", "Reddit", "https://www.reddit.com"},
    };

    private final Dinleyici dinleyici;
    private final TextView motorDugmesi;
    private final EditText kutu;
    private final LinearLayout ic;

    BaslangicSayfasi(Context c, Dinleyici dinleyici) {
        super(c);
        this.dinleyici = dinleyici;
        setBackgroundColor(Ui.renk(c, R.color.ox_zemin));
        setFillViewport(true);
        setClipToPadding(false);

        ic = new LinearLayout(c);
        ic.setOrientation(LinearLayout.VERTICAL);
        ic.setGravity(Gravity.CENTER_HORIZONTAL);
        ic.setPadding(Ui.dp(c, 20), Ui.dp(c, 28), Ui.dp(c, 20), Ui.dp(c, 24));
        addView(ic, new android.widget.FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        // ---- logo ----
        TextView logo = new TextView(c);
        SpannableString s = new SpannableString("OX");
        s.setSpan(new StyleSpan(Typeface.BOLD), 0, 2, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        s.setSpan(new ForegroundColorSpan(Ui.renk(c, R.color.ox_metin)), 0, 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        s.setSpan(new ForegroundColorSpan(Ui.renk(c, R.color.ox_turuncu)), 1, 2, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        logo.setText(s);
        logo.setTextSize(58);
        logo.setLetterSpacing(-0.06f);
        logo.setGravity(Gravity.CENTER);
        ic.addView(logo);

        TextView alt = Ui.metin(c, "Gizlilik odaklı tarayıcı", 13, Ui.renk(c, R.color.ox_ikincil));
        LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        alp.topMargin = Ui.dp(c, 2);
        alp.bottomMargin = Ui.dp(c, 22);
        ic.addView(alt, alp);

        // ---- arama kutusu ----
        LinearLayout hap = new LinearLayout(c);
        hap.setOrientation(LinearLayout.HORIZONTAL);
        hap.setGravity(Gravity.CENTER_VERTICAL);
        hap.setBackground(Ui.cerceveli(c, Ui.renk(c, R.color.ox_hap), Ui.renk(c, R.color.ox_cizgi), 27, 1));
        hap.setPadding(Ui.dp(c, 6), 0, Ui.dp(c, 10), 0);
        hap.setMinimumHeight(Ui.dp(c, 54));

        motorDugmesi = new TextView(c);
        motorDugmesi.setGravity(Gravity.CENTER);
        motorDugmesi.setTextSize(15);
        motorDugmesi.setTypeface(Typeface.DEFAULT_BOLD);
        motorDugmesi.setText(Ayarlar.aramaMotoruHarfi());
        motorDugmesi.setTextColor(Ui.renk(c, R.color.ox_mavi));
        motorDugmesi.setBackground(Ui.yuvarlak(c, Ui.renk(c, R.color.ox_kart), 19));
        LinearLayout.LayoutParams mlp = new LinearLayout.LayoutParams(Ui.dp(c, 38), Ui.dp(c, 38));
        mlp.rightMargin = Ui.dp(c, 4);
        motorDugmesi.setLayoutParams(mlp);
        motorDugmesi.setClickable(true);
        motorDugmesi.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                dinleyici.motorSec();
            }
        });
        hap.addView(motorDugmesi);

        kutu = new EditText(c);
        kutu.setBackground(null);
        kutu.setHint("Ara ya da adres yaz");
        kutu.setHintTextColor(Ui.renk(c, R.color.ox_ikincil));
        kutu.setTextColor(Ui.renk(c, R.color.ox_metin));
        kutu.setTextSize(16);
        kutu.setSingleLine(true);
        kutu.setEllipsize(TextUtils.TruncateAt.END);
        kutu.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_VARIATION_URI);
        kutu.setImeOptions(EditorInfo.IME_ACTION_GO | EditorInfo.IME_FLAG_NO_EXTRACT_UI);
        kutu.setPadding(Ui.dp(c, 8), Ui.dp(c, 8), Ui.dp(c, 4), Ui.dp(c, 8));
        kutu.setOnEditorActionListener(new TextView.OnEditorActionListener() {
            @Override
            public boolean onEditorAction(TextView v, int actionId, KeyEvent event) {
                if (actionId == EditorInfo.IME_ACTION_GO || actionId == EditorInfo.IME_ACTION_DONE
                        || actionId == EditorInfo.IME_ACTION_SEARCH
                        || (event != null && event.getKeyCode() == KeyEvent.KEYCODE_ENTER)) {
                    String m = v.getText().toString();
                    if (m != null && !m.trim().isEmpty()) dinleyici.ara(m);
                    return true;
                }
                return false;
            }
        });
        hap.addView(kutu, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        android.widget.ImageView araD = Ui.ikon(c, R.drawable.ic_arama, 22, Ui.renk(c, R.color.ox_ikincil));
        araD.setLayoutParams(new LinearLayout.LayoutParams(Ui.dp(c, 34), Ui.dp(c, 40)));
        araD.setScaleType(android.widget.ImageView.ScaleType.CENTER);
        araD.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                String m = kutu.getText().toString();
                if (m != null && !m.trim().isEmpty()) dinleyici.ara(m);
            }
        });
        hap.addView(araD);

        LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        hlp.leftMargin = Ui.dp(c, 2);
        hlp.rightMargin = Ui.dp(c, 2);
        ic.addView(hap, hlp);

        // ---- kısayollar (4 sütun × 2 satır) ----
        LinearLayout izgara = new LinearLayout(c);
        izgara.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        ilp.topMargin = Ui.dp(c, 26);
        ic.addView(izgara, ilp);

        int satirSayisi = (KISAYOLLAR.length + 3) / 4;
        for (int r = 0; r < satirSayisi; r++) {
            LinearLayout satir = new LinearLayout(c);
            satir.setOrientation(LinearLayout.HORIZONTAL);
            satir.setGravity(Gravity.CENTER_HORIZONTAL);
            for (int k = 0; k < 4; k++) {
                int i = r * 4 + k;
                if (i >= KISAYOLLAR.length) {
                    View bos = new View(c);
                    satir.addView(bos, new LinearLayout.LayoutParams(0, Ui.dp(c, 1), 1f));
                    continue;
                }
                satir.addView(kisayolGorunumu(c, KISAYOLLAR[i]));
            }
            LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            if (r > 0) slp.topMargin = Ui.dp(c, 18);
            izgara.addView(satir, slp);
        }

        TextView dipnot = Ui.metin(c, "Hesap yok · sunucu yok · telemetri yok", 11.5f,
                Ui.renk(c, R.color.ox_ikincil));
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        dlp.topMargin = Ui.dp(c, 26);
        ic.addView(dipnot, dlp);
    }

    private View kisayolGorunumu(final Context c, final String[] k) {
        LinearLayout kutu = new LinearLayout(c);
        kutu.setOrientation(LinearLayout.VERTICAL);
        kutu.setGravity(Gravity.CENTER_HORIZONTAL);
        kutu.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        kutu.setClickable(true);
        kutu.setBackgroundResource(android.R.drawable.list_selector_background);

        TextView daire = new TextView(c);
        daire.setText(k[0]);
        daire.setTextSize(19);
        daire.setTypeface(Typeface.DEFAULT_BOLD);
        daire.setTextColor(Ui.renk(c, R.color.ox_metin));
        daire.setGravity(Gravity.CENTER);
        daire.setBackground(Ui.yuvarlak(c, Ui.renk(c, R.color.ox_kart), 26));
        kutu.addView(daire, new LinearLayout.LayoutParams(Ui.dp(c, 52), Ui.dp(c, 52)));

        TextView ad = Ui.metin(c, k[1], 12, Ui.renk(c, R.color.ox_metin));
        ad.setGravity(Gravity.CENTER);
        ad.setSingleLine(true);
        ad.setEllipsize(TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        alp.topMargin = Ui.dp(c, 7);
        kutu.addView(ad, alp);

        kutu.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                dinleyici.kisayol(k[2]);
            }
        });
        return kutu;
    }

    /** Arama motoru değişince soldaki simgeyi tazeler. */
    void motorTazele() {
        motorDugmesi.setText(Ayarlar.aramaMotoruHarfi());
    }

    /** Kısayol/arama tetiklendikten sonra kutuyu temizler. */
    void temizle() {
        kutu.setText("");
        kutu.clearFocus();
    }

    /** Arama kutusuna odaklanır (klavyeyi açar). */
    void odaklan() {
        kutu.requestFocus();
    }

    EditText kutu() {
        return kutu;
    }

    /** Dışarıdan metin yazma testi için (yok). */
    String metin() {
        Editable e = kutu.getText();
        return e == null ? "" : e.toString();
    }
}
