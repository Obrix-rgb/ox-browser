package dev.obrix.ox;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Bundle;
import android.text.InputType;
import android.text.SpannableString;
import android.text.TextUtils;
import android.text.style.ForegroundColorSpan;
import android.text.style.StyleSpan;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import org.mozilla.geckoview.AllowOrDeny;
import org.mozilla.geckoview.ContentBlocking;
import org.mozilla.geckoview.ContentBlockingController;
import org.mozilla.geckoview.GeckoResult;
import org.mozilla.geckoview.GeckoRuntime;
import org.mozilla.geckoview.GeckoSession;
import org.mozilla.geckoview.GeckoSessionSettings;
import org.mozilla.geckoview.GeckoView;
import org.mozilla.geckoview.StorageController;
import org.mozilla.geckoview.WebResponse;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * OX Browser ana ekranı (Chrome tarzı arayüz).
 *
 * Üstte yuvarlak adres çubuğu, altta ana sayfa / yeni sekme / sekmeler / menü.
 * Hesap, sunucu, telemetri yoktur; geçmiş, yer imleri ve ayarlar cihazda kalır.
 */
public class AnaEkran extends Activity {

    private static final int ISTEK_DOSYA = 7301;
    private static final int ISTEK_IZIN = 7302;

    private GeckoRuntime rt;

    // ---- arayüz ----
    private FrameLayout kok;          // en dış katman (alt sayfa katmanı dahil)
    private LinearLayout ana;         // dikey düzen
    private LinearLayout ustDis;      // üst çubuk + ilerleme
    private LinearLayout ustSatir;
    private LinearLayout hap;         // yuvarlak adres çubuğu
    private ImageView geriDugme;
    private ImageView siteDugmesi;
    private ImageView paylasDugmesi;
    private EditText adresKutusu;
    private ProgressBar ilerleme;
    private GeckoView gorunum;
    private LinearLayout altCubuk;
    private ImageView anaDugmesi;
    private ImageView artiDugmesi;
    private ImageView menuDugmesi;
    private TextView sekmeSayaci;
    private FrameLayout sayfaKatmani; // alt sayfa (bottom sheet) katmanı

    // ---- durum ----
    private final List<Sekme> sekmeler = new ArrayList<>();
    private int etkin = -1;
    private boolean tamEkran;
    private GeckoSession.PromptDelegate.FilePrompt bekleyenDosya;
    private GeckoResult<GeckoSession.PromptDelegate.PromptResponse> bekleyenDosyaSonucu;

    /** Açık bir sekme. */
    static final class Sekme {
        GeckoSession oturum;
        boolean gizli;
        boolean masaustu;
        boolean baslangic;
        boolean guvenli;
        String baslik = "";
        String adres = "";
        int kalkan;
        boolean yukleniyor;
        boolean geri;
        boolean ileri;
    }

    // ================================================================
    // yaşam döngüsü
    // ================================================================

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        rt = Uygulama.calismaZamani;
        if (rt == null) {
            hataEkrani();
            return;
        }
        arayuzKur();
        if (android.os.Build.VERSION.SDK_INT >= 33
                && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            try {
                requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, ISTEK_IZIN);
            } catch (Throwable ignored) {
            }
        }
        String ilk = null;
        Intent i = getIntent();
        if (i != null && Intent.ACTION_VIEW.equals(i.getAction()) && i.getData() != null) {
            ilk = i.getData().toString();
        }
        yeniSekme(ilk, false, false);
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        if (intent != null && Intent.ACTION_VIEW.equals(intent.getAction()) && intent.getData() != null) {
            String u = intent.getData().toString();
            Sekme t = etkinSekme();
            if (t != null && (t.baslangic || t.adres.isEmpty())) {
                t.baslangic = false;
                t.oturum.loadUri(u);
            } else {
                yeniSekme(u, false, false);
            }
        }
    }

    @Override
    protected void onDestroy() {
        for (Sekme t : sekmeler) {
            try {
                t.oturum.close();
            } catch (Throwable ignored) {
            }
        }
        sekmeler.clear();
        super.onDestroy();
    }

    @Override
    public void onBackPressed() {
        if (AltSayfa.acikMi(sayfaKatmani)) {
            sheetKapat();
            return;
        }
        Sekme t = etkinSekme();
        if (t != null && t.geri) {
            t.oturum.goBack();
            return;
        }
        super.onBackPressed();
    }

    /** Motor başlatılamazsa gösterilen sade hata ekranı. */
    private void hataEkrani() {
        ScrollView sc = new ScrollView(this);
        sc.setBackgroundColor(Color.WHITE);
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setPadding(Ui.dp(this, 24), Ui.dp(this, 72), Ui.dp(this, 24), Ui.dp(this, 24));
        l.addView(Ui.kalinMetin(this, "OX Browser açılamadı", 20, Color.parseColor("#202124")));
        TextView m = Ui.metin(this, "Tarayıcı motoru başlatılamadı.\n\n"
                + (Uygulama.hata == null ? "Bilinmeyen hata" : Uygulama.hata), 13, Color.parseColor("#5F6368"));
        m.setPadding(0, Ui.dp(this, 12), 0, 0);
        l.addView(m);
        sc.addView(l);
        setContentView(sc);
    }

    // ================================================================
    // arayüz kurulumu
    // ================================================================

    private void arayuzKur() {
        int ikincil = Ui.renk(this, R.color.ox_ikincil);
        int cubuk = Ui.renk(this, R.color.ox_cubuk);

        kok = new FrameLayout(this);
        kok.setBackgroundColor(Color.WHITE);

        ana = new LinearLayout(this);
        ana.setOrientation(LinearLayout.VERTICAL);
        ana.setBackgroundColor(cubuk);
        ana.setFitsSystemWindows(true);
        ana.setFocusableInTouchMode(true);
        getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_HIDDEN
                | WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);

        // ---- üst çubuk ----
        ustDis = new LinearLayout(this);
        ustDis.setOrientation(LinearLayout.VERTICAL);
        ustDis.setBackgroundColor(cubuk);

        ustSatir = new LinearLayout(this);
        ustSatir.setOrientation(LinearLayout.HORIZONTAL);
        ustSatir.setGravity(Gravity.CENTER_VERTICAL);
        ustSatir.setPadding(Ui.dp(this, 8), Ui.dp(this, 8), Ui.dp(this, 8), Ui.dp(this, 4));

        hap = new LinearLayout(this);
        hap.setOrientation(LinearLayout.HORIZONTAL);
        hap.setGravity(Gravity.CENTER_VERTICAL);
        hap.setBackground(Ui.yuvarlak(this, Color.WHITE, 24));
        hap.setPadding(Ui.dp(this, 4), 0, Ui.dp(this, 4), 0);
        hap.setMinimumHeight(Ui.dp(this, 46));

        geriDugme = Ui.ikon(this, R.drawable.ic_geri, 22, ikincil);
        geriDugme.setLayoutParams(new LinearLayout.LayoutParams(Ui.dp(this, 34), Ui.dp(this, 44)));
        geriDugme.setScaleType(ImageView.ScaleType.CENTER);
        geriDugme.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Sekme t = etkinSekme();
                if (t != null && t.geri) t.oturum.goBack();
            }
        });
        hap.addView(geriDugme);

        siteDugmesi = Ui.ikon(this, R.drawable.ic_ayar, 22, ikincil);
        siteDugmesi.setLayoutParams(new LinearLayout.LayoutParams(Ui.dp(this, 28), Ui.dp(this, 44)));
        siteDugmesi.setScaleType(ImageView.ScaleType.CENTER);
        siteDugmesi.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                siteSayfasiAc();
            }
        });
        hap.addView(siteDugmesi);

        adresKutusu = new EditText(this);
        adresKutusu.setBackground(null);
        adresKutusu.setHint("Ara ya da adres yaz");
        adresKutusu.setHintTextColor(ikincil);
        adresKutusu.setTextColor(Ui.renk(this, R.color.ox_metin));
        adresKutusu.setTextSize(16);
        adresKutusu.setSingleLine(true);
        adresKutusu.setEllipsize(TextUtils.TruncateAt.END);
        adresKutusu.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        adresKutusu.setImeOptions(EditorInfo.IME_ACTION_GO | EditorInfo.IME_FLAG_NO_EXTRACT_UI);
        adresKutusu.setPadding(Ui.dp(this, 4), Ui.dp(this, 8), Ui.dp(this, 4), Ui.dp(this, 8));
        adresKutusu.setSelectAllOnFocus(true);
        adresKutusu.setOnEditorActionListener(new TextView.OnEditorActionListener() {
            @Override
            public boolean onEditorAction(TextView v, int actionId, KeyEvent event) {
                if (actionId == EditorInfo.IME_ACTION_GO || actionId == EditorInfo.IME_ACTION_DONE
                        || actionId == EditorInfo.IME_ACTION_SEARCH
                        || (event != null && event.getKeyCode() == KeyEvent.KEYCODE_ENTER)) {
                    gezin(adresKutusu.getText().toString());
                    return true;
                }
                return false;
            }
        });
        adresKutusu.setOnFocusChangeListener(new View.OnFocusChangeListener() {
            @Override
            public void onFocusChange(View v, boolean odakta) {
                Sekme t = etkinSekme();
                if (t == null) return;
                if (odakta) {
                    String s = t.baslangic ? "" : (t.adres == null ? "" : t.adres);
                    adresKutusu.setText(s);
                    adresKutusu.selectAll();
                } else {
                    gosterAdres(t);
                }
            }
        });
        hap.addView(adresKutusu, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        paylasDugmesi = Ui.ikon(this, R.drawable.ic_paylas, 22, ikincil);
        paylasDugmesi.setLayoutParams(new LinearLayout.LayoutParams(Ui.dp(this, 30), Ui.dp(this, 44)));
        paylasDugmesi.setScaleType(ImageView.ScaleType.CENTER);
        paylasDugmesi.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                paylas();
            }
        });
        hap.addView(paylasDugmesi);

        ustSatir.addView(hap, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        ustDis.addView(ustSatir);

        ilerleme = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        ilerleme.setMax(100);
        ilerleme.setVisibility(View.GONE);
        ilerleme.setProgressTintList(ColorStateList.valueOf(Ui.renk(this, R.color.ox_mavi)));
        ustDis.addView(ilerleme, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 3)));
        ana.addView(ustDis);

        // ---- tarayıcı yüzeyi ----
        gorunum = new GeckoView(this);
        gorunum.setBackgroundColor(Color.WHITE);
        ana.addView(gorunum, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        // ---- alt çubuk (Chrome tarzı: ana sayfa · yeni sekme · sekmeler · menü) ----
        altCubuk = new LinearLayout(this);
        altCubuk.setOrientation(LinearLayout.HORIZONTAL);
        altCubuk.setGravity(Gravity.CENTER_VERTICAL);
        altCubuk.setBackgroundColor(cubuk);
        altCubuk.setPadding(Ui.dp(this, 4), 0, Ui.dp(this, 4), 0);

        anaDugmesi = Ui.cubukDugmesi(this, R.drawable.ic_ana, ikincil);
        anaDugmesi.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Sekme t = etkinSekme();
                if (t == null) return;
                if (!t.baslangic) baslangicYukle(t);
                else yeniSekme(null, t.gizli, false);
            }
        });
        altCubuk.addView(anaDugmesi);

        artiDugmesi = Ui.cubukDugmesi(this, R.drawable.ic_arti, ikincil);
        artiDugmesi.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Sekme t = etkinSekme();
                yeniSekme(null, t != null && t.gizli, false);
            }
        });
        altCubuk.addView(artiDugmesi);

        LinearLayout sekmeKabi = new LinearLayout(this);
        sekmeKabi.setOrientation(LinearLayout.HORIZONTAL);
        sekmeKabi.setGravity(Gravity.CENTER);
        sekmeKabi.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f));
        sekmeKabi.setBackgroundResource(android.R.drawable.list_selector_background);
        sekmeKabi.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                sekmelerSayfasiAc();
            }
        });
        sekmeSayaci = Ui.kalinMetin(this, "1", 12, Ui.renk(this, R.color.ox_metin));
        sekmeSayaci.setGravity(Gravity.CENTER);
        sekmeSayaci.setSingleLine(true);
        sekmeSayaci.setMinWidth(Ui.dp(this, 20));
        sekmeSayaci.setPadding(Ui.dp(this, 4), 0, Ui.dp(this, 4), 0);
        sekmeSayaci.setBackground(Ui.cerceveli(this, Color.TRANSPARENT, ikincil, 5, 1.8f));
        LinearLayout.LayoutParams sslp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, Ui.dp(this, 20));
        sslp.gravity = Gravity.CENTER;
        sekmeKabi.addView(sekmeSayaci, sslp);
        altCubuk.addView(sekmeKabi);

        menuDugmesi = Ui.cubukDugmesi(this, R.drawable.ic_menu, ikincil);
        menuDugmesi.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                menuSayfasiAc();
            }
        });
        altCubuk.addView(menuDugmesi);

        ana.addView(altCubuk, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 52)));

        kok.addView(ana, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        sayfaKatmani = new FrameLayout(this);
        sayfaKatmani.setVisibility(View.GONE);
        kok.addView(sayfaKatmani, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        setContentView(kok);
        ana.requestFocus();
    }

    /** Gizli sekmede koyu, normalde açık Chrome paleti. */
    private void temaUygula(Sekme t) {
        boolean koyu = t != null && t.gizli;
        int cubuk = Ui.renk(this, koyu ? R.color.ox_koyu : R.color.ox_cubuk);
        int hapZemin = Ui.renk(this, koyu ? R.color.ox_koyu_yuzey : R.color.ox_zemin);
        int metin = Ui.renk(this, koyu ? R.color.ox_koyu_metin : R.color.ox_metin);
        int ikincil = Ui.renk(this, koyu ? R.color.ox_koyu_ikincil : R.color.ox_ikincil);

        ana.setBackgroundColor(cubuk);
        ustDis.setBackgroundColor(cubuk);
        ustSatir.setBackgroundColor(cubuk);
        altCubuk.setBackgroundColor(cubuk);
        hap.setBackground(Ui.yuvarlak(this, hapZemin, 24));
        adresKutusu.setTextColor(metin);
        adresKutusu.setHintTextColor(ikincil);
        geriDugme.setColorFilter(ikincil);
        siteDugmesi.setColorFilter(ikincil);
        paylasDugmesi.setColorFilter(ikincil);
        anaDugmesi.setColorFilter(ikincil);
        artiDugmesi.setColorFilter(ikincil);
        menuDugmesi.setColorFilter(ikincil);
        sekmeSayaci.setTextColor(metin);
        sekmeSayaci.setBackground(Ui.cerceveli(this, Color.TRANSPARENT, ikincil, 5, 1.8f));
        gorunum.setBackgroundColor(Ui.renk(this, koyu ? R.color.ox_koyu : R.color.ox_zemin));

        Window w = getWindow();
        w.setStatusBarColor(cubuk);
        w.setNavigationBarColor(cubuk);
        View d = w.getDecorView();
        int f = d.getSystemUiVisibility();
        if (koyu) {
            f &= ~(View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
        } else {
            f |= View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
        }
        d.setSystemUiVisibility(f);
    }

    // ================================================================
    // sekmeler
    // ================================================================

    private Sekme etkinSekme() {
        if (etkin < 0 || etkin >= sekmeler.size()) return null;
        return sekmeler.get(etkin);
    }

    private GeckoSessionSettings oturumAyarlari(boolean gizli, boolean masaustu) {
        return new GeckoSessionSettings.Builder()
                .usePrivateMode(gizli)
                .useTrackingProtection(true)
                .viewportMode(masaustu ? GeckoSessionSettings.VIEWPORT_MODE_DESKTOP
                        : GeckoSessionSettings.VIEWPORT_MODE_MOBILE)
                .userAgentMode(masaustu ? GeckoSessionSettings.USER_AGENT_MODE_DESKTOP
                        : GeckoSessionSettings.USER_AGENT_MODE_MOBILE)
                .displayMode(GeckoSessionSettings.DISPLAY_MODE_BROWSER)
                .suspendMediaWhenInactive(true)
                .build();
    }

    private Sekme yeniSekme(String url, boolean gizli, boolean arkaPlanda) {
        final Sekme t = new Sekme();
        t.gizli = gizli;
        t.oturum = new GeckoSession(oturumAyarlari(gizli, false));
        bagla(t);
        t.oturum.open(rt);
        sekmeler.add(t);
        if (arkaPlanda) {
            t.oturum.setActive(false);
            sekmeSayaci.setText(String.valueOf(sekmeler.size()));
        } else {
            sekmeSec(sekmeler.size() - 1);
        }
        if (url == null || url.isEmpty()) {
            baslangicYukle(t);
        } else {
            t.oturum.loadUri(url);
        }
        return t;
    }

    private void sekmeSec(int sira) {
        if (sira < 0 || sira >= sekmeler.size()) return;
        etkin = sira;
        for (int k = 0; k < sekmeler.size(); k++) {
            try {
                sekmeler.get(k).oturum.setActive(k == sira);
            } catch (Throwable ignored) {
            }
        }
        Sekme t = sekmeler.get(sira);
        try {
            gorunum.setSession(t.oturum);
        } catch (Throwable ignored) {
        }
        temaUygula(t);
        arayuzTazele();
    }

    private void sekmeKapat(int sira) {
        if (sira < 0 || sira >= sekmeler.size()) return;
        Sekme t = sekmeler.remove(sira);
        try {
            t.oturum.close();
        } catch (Throwable ignored) {
        }
        if (sekmeler.isEmpty()) {
            etkin = -1;
            yeniSekme(null, false, false);
            return;
        }
        if (sira < etkin) {
            // aktif sekmeden önceki bir sekme kapandı: aktif sekme aynı kalır
            etkin--;
        } else if (sira == etkin) {
            etkin = -1;
            sekmeSec(Math.min(sira, sekmeler.size() - 1));
            return;
        }
        sekmeSayaci.setText(String.valueOf(sekmeler.size()));
    }

    private void arayuzTazele() {
        Sekme t = etkinSekme();
        if (t == null) return;
        gosterAdres(t);
        geriDugme.setAlpha(t.geri ? 1f : 0.4f);
        sekmeSayaci.setText(String.valueOf(sekmeler.size()));
    }

    /** Adres çubuğunda gösterilecek kısa adres (alan adı kalın, yol gri). */
    private void gosterAdres(Sekme t) {
        if (adresKutusu.hasFocus()) return;
        if (t == null || t.baslangic || t.adres == null || t.adres.isEmpty()) {
            adresKutusu.setText("");
            return;
        }
        String g = t.adres;
        if (g.startsWith("https://")) g = g.substring(8);
        else if (g.startsWith("http://")) g = g.substring(7);
        if (g.startsWith("www.")) g = g.substring(4);
        int kes = g.indexOf('/');
        String host = kes < 0 ? g : g.substring(0, kes);
        String yol = kes < 0 ? "" : g.substring(kes);
        if (host.length() > 40) host = host.substring(0, 40) + "…";
        if (yol.length() > 30) yol = yol.substring(0, 30) + "…";
        String tam = host + yol;
        SpannableString sp = new SpannableString(tam);
        try {
            sp.setSpan(new StyleSpan(Typeface.BOLD), 0, host.length(), 0);
            sp.setSpan(new ForegroundColorSpan(Ui.renk(this,
                    t.gizli ? R.color.ox_koyu_ikincil : R.color.ox_ikincil)),
                    host.length(), tam.length(), 0);
        } catch (Throwable ignored) {
        }
        adresKutusu.setText(sp);
    }

    // ================================================================
    // gezinme
    // ================================================================

    private void gezin(String girdi) {
        Sekme t = etkinSekme();
        if (t == null) return;
        String uri = coz(girdi);
        if (uri == null) return;
        t.baslangic = false;
        t.adres = uri;
        adresKutusu.clearFocus();
        klavyeyiKapat();
        gosterAdres(t);
        t.oturum.loadUri(uri);
    }

    /** Girilen metin adres mi arama mı? */
    private String coz(String girdi) {
        String s = girdi == null ? "" : girdi.trim();
        if (s.isEmpty()) return null;
        String k = s.toLowerCase(Locale.ROOT);
        if (k.startsWith("http://") || k.startsWith("https://") || k.startsWith("about:")
                || k.startsWith("file:") || k.startsWith("data:") || k.startsWith("view-source:")) {
            return s;
        }
        if (!s.contains(" ") && (k.equals("localhost") || k.startsWith("localhost:")
                || (s.contains(".") && !s.startsWith(".") && !s.endsWith(".")))) {
            return "https://" + s;
        }
        return Ayarlar.aramaAdresi(s);
    }

    private void baslangicYukle(final Sekme t) {
        t.baslangic = true;
        t.adres = "";
        t.baslik = "";
        String html = baslangicHtml(t.gizli);
        try {
            t.oturum.load(new GeckoSession.Loader()
                    .data(html, "text/html")
                    .flags(GeckoSession.LOAD_FLAGS_FORCE_ALLOW_DATA_URI));
        } catch (Throwable ignored) {
        }
        if (t == etkinSekme()) gosterAdres(t);
    }

    /** Başlangıç sayfası (chrome://newtab tarzı, cihazda üretilen HTML). */
    private String baslangicHtml(boolean koyu) {
        String zemin = koyu ? "#202124" : "#ffffff";
        String metin = koyu ? "#E8EAED" : "#202124";
        String ikincil = koyu ? "#9AA0A6" : "#5F6368";
        String daire = koyu ? "#35363A" : "#F1F3F4";
        StringBuilder sb = new StringBuilder();
        sb.append("<!doctype html><html><head><meta charset='utf-8'>")
                .append("<meta name='viewport' content='width=device-width,initial-scale=1'>")
                .append("<style>")
                .append("html,body{margin:0;padding:0;height:100%;background:").append(zemin)
                .append(";color:").append(metin).append(";font-family:-apple-system,Roboto,sans-serif}")
                .append(".kutu{display:flex;flex-direction:column;align-items:center;padding-top:20vh}")
                .append(".logo{font-size:64px;font-weight:800;letter-spacing:-3px;line-height:1}")
                .append(".logo i{font-style:normal;color:#FF6A00}")
                .append(".alt{color:").append(ikincil).append(";font-size:13px;margin-top:10px}")
                .append(".izgara{display:grid;grid-template-columns:repeat(4,1fr);gap:14px 14px;")
                .append("margin-top:40px;padding:0 22px;width:100%;box-sizing:border-box;max-width:430px}")
                .append("a{text-decoration:none;color:").append(metin).append(";font-size:12px;")
                .append("text-align:center;display:block}")
                .append(".daire{width:46px;height:46px;border-radius:50%;background:").append(daire)
                .append(";display:flex;align-items:center;justify-content:center;font-size:18px;")
                .append("font-weight:600;color:").append(ikincil).append(";margin:0 auto 6px}")
                .append("</style></head><body><div class='kutu'>")
                .append("<div class='logo'>O<i>X</i></div>")
                .append("<div class='alt'>Gizlilik odaklı tarayıcı</div>")
                .append("<div class='izgara'>")
                .append(kisayol("https://www.google.com", "G", "Google"))
                .append(kisayol("https://www.youtube.com", "Y", "YouTube"))
                .append(kisayol("https://tr.wikipedia.org", "W", "Vikipedi"))
                .append(kisayol("https://github.com", "H", "GitHub"))
                .append(kisayol("https://duckduckgo.com", "D", "DuckDuckGo"))
                .append(kisayol("https://x.com", "X", "X"))
                .append(kisayol("https://www.instagram.com", "I", "Instagram"))
                .append(kisayol("https://www.reddit.com", "R", "Reddit"))
                .append("</div></div></body></html>");
        return sb.toString();
    }

    private String kisayol(String adres, String harf, String ad) {
        return "<a href='" + adres + "'><div class='daire'>" + harf + "</div>" + ad + "</a>";
    }

    /** Açık sayfanın tam adresine git. */
    private void acAdres(String url) {
        Sekme t = etkinSekme();
        if (t == null) {
            yeniSekme(url, false, false);
            return;
        }
        t.baslangic = false;
        t.oturum.loadUri(url);
    }

    private void masaustuDegistir(final Sekme t) {
        String adres = t.adres;
        boolean yeni = !t.masaustu;
        t.masaustu = yeni;
        GeckoSession eski = t.oturum;
        t.oturum = new GeckoSession(oturumAyarlari(t.gizli, yeni));
        bagla(t);
        t.oturum.open(rt);
        if (t == etkinSekme()) {
            try {
                gorunum.setSession(t.oturum);
            } catch (Throwable ignored) {
            }
        }
        try {
            eski.close();
        } catch (Throwable ignored) {
        }
        if (adres == null || adres.isEmpty() || t.baslangic) baslangicYukle(t);
        else t.oturum.loadUri(adres);
        toast(yeni ? "Masaüstü sitesi açık" : "Masaüstü sitesi kapalı");
    }

    private void tamEkranAyarla(boolean girdi) {
        tamEkran = girdi;
        int g = girdi ? View.GONE : View.VISIBLE;
        ustDis.setVisibility(g);
        altCubuk.setVisibility(g);
    }

    // ================================================================
    // GeckoView geri çağrıları
    // ================================================================

    private void bagla(final Sekme t) {
        final GeckoSession oturum = t.oturum;

        oturum.setNavigationDelegate(new GeckoSession.NavigationDelegate() {
            @Override
            public void onLocationChange(GeckoSession s, String url,
                                         List<GeckoSession.PermissionDelegate.ContentPermission> perms,
                                         Boolean ayniBelge) {
                if (t.oturum != s) return;
                boolean baslangic = url != null && url.startsWith("data:");
                t.baslangic = baslangic;
                t.adres = (baslangic || url == null) ? "" : url;
                if (t == etkinSekme() && !adresKutusu.hasFocus()) gosterAdres(t);
                if (!baslangic && url != null && url.startsWith("http") && !t.gizli) {
                    // geçmiş dosyasına yazmak UI iş parçacığını meşgul etmesin
                    final Context uyg = getApplicationContext();
                    final String gecmisAdres = url;
                    final String gecmisBaslik = t.baslik;
                    new Thread(new Runnable() {
                        @Override
                        public void run() {
                            Depo.gecmiseEkle(uyg, gecmisAdres, gecmisBaslik);
                        }
                    }, "ox-gecmis").start();
                }
            }

            @Override
            public void onCanGoBack(GeckoSession s, boolean olur) {
                if (t.oturum != s) return;
                t.geri = olur;
                if (t == etkinSekme()) arayuzTazele();
            }

            @Override
            public void onCanGoForward(GeckoSession s, boolean olur) {
                if (t.oturum != s) return;
                t.ileri = olur;
            }

            @Override
            public GeckoResult<AllowOrDeny> onLoadRequest(GeckoSession s,
                                                          GeckoSession.NavigationDelegate.LoadRequest istek) {
                String uri = istek.uri == null ? "" : istek.uri;
                String k = uri.toLowerCase(Locale.ROOT);
                if (k.startsWith("http://") || k.startsWith("https://") || k.startsWith("about:")
                        || k.startsWith("data:") || k.startsWith("blob:") || k.startsWith("file:")
                        || k.startsWith("javascript:") || k.startsWith("view-source:")) {
                    return GeckoResult.allow();
                }
                try {
                    Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse(uri));
                    i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                    startActivity(i);
                } catch (Exception e) {
                    toast("Açılamadı: " + uri);
                }
                return GeckoResult.deny();
            }

            @Override
            public GeckoResult<GeckoSession> onNewSession(GeckoSession s, String uri) {
                // target=_blank / window.open: arka planda yeni sekme, aktif sekme değişmez
                Sekme yeni = yeniSekme(uri, t.gizli, true);
                return GeckoResult.fromValue(yeni.oturum);
            }
        });

        oturum.setProgressDelegate(new GeckoSession.ProgressDelegate() {
            @Override
            public void onPageStart(GeckoSession s, String url) {
                if (t.oturum != s) return;
                t.yukleniyor = true;
                if (t == etkinSekme()) {
                    ilerleme.setVisibility(View.VISIBLE);
                    ilerleme.setProgress(6);
                }
            }

            @Override
            public void onPageStop(GeckoSession s, boolean basarili) {
                if (t.oturum != s) return;
                t.yukleniyor = false;
                if (t == etkinSekme()) {
                    ilerleme.setVisibility(View.GONE);
                    ilerleme.setProgress(0);
                    arayuzTazele();
                }
            }

            @Override
            public void onProgressChange(GeckoSession s, int yuzde) {
                if (t.oturum != s) return;
                if (t == etkinSekme()) {
                    if (yuzde >= 100) {
                        ilerleme.setVisibility(View.GONE);
                    } else {
                        ilerleme.setVisibility(View.VISIBLE);
                        ilerleme.setProgress(yuzde);
                    }
                }
            }

            @Override
            public void onSecurityChange(GeckoSession s, SecurityInformation bilgi) {
                if (t.oturum != s) return;
                t.guvenli = bilgi != null && bilgi.isSecure;
            }
        });

        oturum.setContentDelegate(new GeckoSession.ContentDelegate() {
            @Override
            public void onTitleChange(GeckoSession s, String baslik) {
                if (t.oturum != s) return;
                t.baslik = baslik == null ? "" : baslik;
            }

            @Override
            public void onCloseRequest(GeckoSession s) {
                int i = sekmeler.indexOf(t);
                if (i >= 0) sekmeKapat(i);
            }

            @Override
            public void onExternalResponse(GeckoSession s, WebResponse yanit) {
                Indirme.baslat(AnaEkran.this, yanit);
                toast("İndirme başladı");
            }

            @Override
            public void onCrash(GeckoSession s) {
                toast("Sayfa çöktü — yeniden yükleniyor");
                if (t.oturum == s) {
                    try {
                        s.reload();
                    } catch (Throwable ignored) {
                    }
                }
            }

            @Override
            public void onKill(GeckoSession s) {
                toast("Sayfa kapatıldı");
            }

            @Override
            public void onFullScreen(GeckoSession s, boolean girdi) {
                tamEkranAyarla(girdi);
            }
        });

        oturum.setContentBlockingDelegate(new ContentBlocking.Delegate() {
            @Override
            public void onContentBlocked(GeckoSession s, ContentBlocking.BlockEvent olay) {
                if (t.oturum != s) return;
                t.kalkan++;
            }
        });

        oturum.setPermissionDelegate(new GeckoSession.PermissionDelegate() {
            @Override
            public void onAndroidPermissionsRequest(GeckoSession session, String[] permissions,
                                                    final Callback callback) {
                // Kamera/mikrofon gibi Android izinleri bu sürümde verilmez.
                callback.reject();
            }

            @Override
            public GeckoResult<Integer> onContentPermissionRequest(final GeckoSession session,
                                                                   final ContentPermission perm) {
                // Konum: Android iznimiz yok → reddet. Otomatik oynatma: izin ver.
                if (perm.permission == PERMISSION_GEOLOCATION) {
                    return GeckoResult.fromValue(ContentPermission.VALUE_DENY);
                }
                if (perm.permission == PERMISSION_AUTOPLAY_INAUDIBLE
                        || perm.permission == PERMISSION_AUTOPLAY_AUDIBLE) {
                    return GeckoResult.fromValue(ContentPermission.VALUE_ALLOW);
                }
                if (perm.permission == PERMISSION_TRACKING) {
                    return GeckoResult.fromValue(ContentPermission.VALUE_DENY);
                }
                final GeckoResult<Integer> sonuc = new GeckoResult<>();
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        new AlertDialog.Builder(AnaEkran.this)
                                .setTitle("Site izin istiyor")
                                .setMessage(kisaAdres(perm.uri) + "\n\n" + izinAdi(perm.permission))
                                .setPositiveButton("İzin ver", new DialogInterface.OnClickListener() {
                                    @Override
                                    public void onClick(DialogInterface d, int w) {
                                        try {
                                            rt.getStorageController().setPermission(perm, ContentPermission.VALUE_ALLOW);
                                        } catch (Throwable ignored) {
                                        }
                                        sonuc.complete(ContentPermission.VALUE_ALLOW);
                                    }
                                })
                                .setNegativeButton("Engelle", new DialogInterface.OnClickListener() {
                                    @Override
                                    public void onClick(DialogInterface d, int w) {
                                        sonuc.complete(ContentPermission.VALUE_DENY);
                                    }
                                })
                                .setOnCancelListener(new DialogInterface.OnCancelListener() {
                                    @Override
                                    public void onCancel(DialogInterface d) {
                                        sonuc.complete(ContentPermission.VALUE_DENY);
                                    }
                                })
                                .show();
                    }
                });
                return sonuc;
            }

            @Override
            public void onMediaPermissionRequest(GeckoSession session, String uri,
                                                 MediaSource[] video, MediaSource[] audio,
                                                 MediaCallback callback) {
                callback.reject();
            }
        });

        oturum.setPromptDelegate(new GeckoSession.PromptDelegate() {
            @Override
            public GeckoResult<PromptResponse> onAlertPrompt(GeckoSession session, final AlertPrompt p) {
                final GeckoResult<PromptResponse> r = new GeckoResult<>();
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        new AlertDialog.Builder(AnaEkran.this)
                                .setTitle(p.title == null ? kisaAdres(t.adres) : p.title)
                                .setMessage(p.message)
                                .setPositiveButton("Tamam", new DialogInterface.OnClickListener() {
                                    @Override
                                    public void onClick(DialogInterface d, int w) {
                                        r.complete(p.dismiss());
                                    }
                                })
                                .setOnCancelListener(new DialogInterface.OnCancelListener() {
                                    @Override
                                    public void onCancel(DialogInterface d) {
                                        r.complete(p.dismiss());
                                    }
                                })
                                .show();
                    }
                });
                return r;
            }

            @Override
            public GeckoResult<PromptResponse> onButtonPrompt(GeckoSession session, final ButtonPrompt p) {
                final GeckoResult<PromptResponse> r = new GeckoResult<>();
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        new AlertDialog.Builder(AnaEkran.this)
                                .setTitle(p.title == null ? kisaAdres(t.adres) : p.title)
                                .setMessage(p.message)
                                .setPositiveButton("Tamam", new DialogInterface.OnClickListener() {
                                    @Override
                                    public void onClick(DialogInterface d, int w) {
                                        r.complete(p.confirm(ButtonPrompt.Type.POSITIVE));
                                    }
                                })
                                .setNegativeButton("İptal", new DialogInterface.OnClickListener() {
                                    @Override
                                    public void onClick(DialogInterface d, int w) {
                                        r.complete(p.confirm(ButtonPrompt.Type.NEGATIVE));
                                    }
                                })
                                .setOnCancelListener(new DialogInterface.OnCancelListener() {
                                    @Override
                                    public void onCancel(DialogInterface d) {
                                        r.complete(p.dismiss());
                                    }
                                })
                                .show();
                    }
                });
                return r;
            }

            @Override
            public GeckoResult<PromptResponse> onTextPrompt(GeckoSession session, final TextPrompt p) {
                final GeckoResult<PromptResponse> r = new GeckoResult<>();
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        final EditText giris = new EditText(AnaEkran.this);
                        giris.setText(p.defaultValue == null ? "" : p.defaultValue);
                        giris.setTextColor(Ui.renk(AnaEkran.this, R.color.ox_metin));
                        new AlertDialog.Builder(AnaEkran.this)
                                .setTitle(p.title == null ? kisaAdres(t.adres) : p.title)
                                .setMessage(p.message)
                                .setView(giris)
                                .setPositiveButton("Tamam", new DialogInterface.OnClickListener() {
                                    @Override
                                    public void onClick(DialogInterface d, int w) {
                                        r.complete(p.confirm(giris.getText().toString()));
                                    }
                                })
                                .setNegativeButton("İptal", new DialogInterface.OnClickListener() {
                                    @Override
                                    public void onClick(DialogInterface d, int w) {
                                        r.complete(p.dismiss());
                                    }
                                })
                                .show();
                    }
                });
                return r;
            }

            @Override
            public GeckoResult<PromptResponse> onChoicePrompt(GeckoSession session, final ChoicePrompt p) {
                final GeckoResult<PromptResponse> r = new GeckoResult<>();
                final List<String> etiketler = new ArrayList<>();
                final List<ChoicePrompt.Choice> secenekler = new ArrayList<>();
                if (p.choices != null) {
                    for (ChoicePrompt.Choice c : p.choices) {
                        if (c.separator) continue;
                        etiketler.add(c.label);
                        secenekler.add(c);
                    }
                }
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        new AlertDialog.Builder(AnaEkran.this)
                                .setTitle(p.title == null ? kisaAdres(t.adres) : p.title)
                                .setItems(etiketler.toArray(new String[0]),
                                        new DialogInterface.OnClickListener() {
                                            @Override
                                            public void onClick(DialogInterface d, int w) {
                                                r.complete(p.confirm(secenekler.get(w)));
                                            }
                                        })
                                .setNegativeButton("İptal", new DialogInterface.OnClickListener() {
                                    @Override
                                    public void onClick(DialogInterface d, int w) {
                                        r.complete(p.dismiss());
                                    }
                                })
                                .show();
                    }
                });
                return r;
            }

            @Override
            public GeckoResult<PromptResponse> onFilePrompt(GeckoSession session, FilePrompt p) {
                final GeckoResult<PromptResponse> r = new GeckoResult<>();
                bekleyenDosya = p;
                bekleyenDosyaSonucu = r;
                try {
                    Intent i;
                    if (p.type == FilePrompt.Type.FOLDER) {
                        i = new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
                    } else {
                        i = new Intent(Intent.ACTION_GET_CONTENT);
                        i.addCategory(Intent.CATEGORY_OPENABLE);
                        i.setType("*/*");
                        if (p.type == FilePrompt.Type.MULTIPLE) {
                            i.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
                        }
                    }
                    startActivityForResult(Intent.createChooser(i, "Dosya seç"), ISTEK_DOSYA);
                } catch (Exception e) {
                    r.complete(p.dismiss());
                }
                return r;
            }

            @Override
            public GeckoResult<PromptResponse> onPopupPrompt(GeckoSession session, PopupPrompt p) {
                return GeckoResult.fromValue(p.confirm(AllowOrDeny.ALLOW));
            }

            @Override
            public GeckoResult<PromptResponse> onBeforeUnloadPrompt(GeckoSession session, BeforeUnloadPrompt p) {
                return GeckoResult.fromValue(p.confirm(AllowOrDeny.ALLOW));
            }

            @Override
            public GeckoResult<PromptResponse> onRepostConfirmPrompt(GeckoSession session, RepostConfirmPrompt p) {
                return GeckoResult.fromValue(p.confirm(AllowOrDeny.ALLOW));
            }
        });
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == ISTEK_DOSYA && bekleyenDosya != null && bekleyenDosyaSonucu != null) {
            GeckoSession.PromptDelegate.FilePrompt p = bekleyenDosya;
            GeckoResult<GeckoSession.PromptDelegate.PromptResponse> r = bekleyenDosyaSonucu;
            bekleyenDosya = null;
            bekleyenDosyaSonucu = null;
            try {
                if (resultCode != RESULT_OK || data == null || data.getData() == null) {
                    r.complete(p.dismiss());
                } else if (data.getClipData() != null) {
                    ClipData cd = data.getClipData();
                    Uri[] uriListesi = new Uri[cd.getItemCount()];
                    for (int i = 0; i < cd.getItemCount(); i++) {
                        uriListesi[i] = cd.getItemAt(i).getUri();
                    }
                    r.complete(p.confirm(this, uriListesi));
                } else {
                    r.complete(p.confirm(this, data.getData()));
                }
            } catch (Exception e) {
                try {
                    r.complete(p.dismiss());
                } catch (Exception ignored) {
                }
            }
        }
    }

    // ================================================================
    // alt sayfalar
    // ================================================================

    private void sheetKapat() {
        AltSayfa.kapat(sayfaKatmani, null);
    }

    private Runnable kapatKomutu() {
        return new Runnable() {
            @Override
            public void run() {
                sheetKapat();
            }
        };
    }

    private void menuSayfasiAc() {
        final Sekme t = etkinSekme();
        if (t == null) return;
        final boolean koyu = t.gizli;
        List<AltSayfa.Madde> m = new ArrayList<>();
        m.add(new AltSayfa.Madde(R.drawable.ic_arti, "Yeni sekme", null, false, new Runnable() {
            @Override
            public void run() {
                yeniSekme(null, false, false);
            }
        }));
        m.add(new AltSayfa.Madde(R.drawable.ic_gizli, "Yeni gizli sekme", null, false, new Runnable() {
            @Override
            public void run() {
                yeniSekme(null, true, false);
            }
        }));
        m.add(AltSayfa.Madde.ayirici());
        m.add(new AltSayfa.Madde(R.drawable.ic_yildiz, "Yer imleri", null, false, new Runnable() {
            @Override
            public void run() {
                yerImleriSayfasiAc();
            }
        }));
        m.add(new AltSayfa.Madde(R.drawable.ic_gecmis, "Geçmiş", null, false, new Runnable() {
            @Override
            public void run() {
                gecmisSayfasiAc();
            }
        }));
        m.add(new AltSayfa.Madde(R.drawable.ic_indir, "İndirilenler", null, false, new Runnable() {
            @Override
            public void run() {
                indirmelerSayfasiAc();
            }
        }));
        m.add(new AltSayfa.Madde(R.drawable.ic_eklenti, "Eklentiler", null, false, new Runnable() {
            @Override
            public void run() {
                startActivity(new Intent(AnaEkran.this, EklentiEkrani.class));
            }
        }));
        m.add(AltSayfa.Madde.ayirici());
        m.add(new AltSayfa.Madde(R.drawable.ic_bul, "Sayfada bul", null, false, new Runnable() {
            @Override
            public void run() {
                sayfadaBul();
            }
        }));
        final boolean kayitli = !t.adres.isEmpty() && Depo.yerImiVarMi(this, t.adres);
        m.add(new AltSayfa.Madde(R.drawable.ic_yildiz, kayitli ? "Yer iminden çıkar" : "Yer imine ekle",
                null, false, new Runnable() {
            @Override
            public void run() {
                yerImiDegistir(t);
            }
        }));
        m.add(new AltSayfa.Madde(R.drawable.ic_ana, "Masaüstü sitesi", t.masaustu ? "Açık" : "Kapalı",
                t.masaustu, new Runnable() {
            @Override
            public void run() {
                masaustuDegistir(t);
            }
        }));
        m.add(new AltSayfa.Madde(R.drawable.ic_paylas, "Paylaş", null, false, new Runnable() {
            @Override
            public void run() {
                paylas();
            }
        }));
        if (t.ileri) {
            m.add(new AltSayfa.Madde(R.drawable.ic_ileri, "İleri", null, false, new Runnable() {
                @Override
                public void run() {
                    t.oturum.goForward();
                }
            }));
        }
        m.add(new AltSayfa.Madde(R.drawable.ic_yenile, "Yenile", null, false, new Runnable() {
            @Override
            public void run() {
                t.oturum.reload();
            }
        }));
        m.add(AltSayfa.Madde.ayirici());
        m.add(new AltSayfa.Madde(R.drawable.ic_ayar, "Ayarlar", null, false, new Runnable() {
            @Override
            public void run() {
                startActivity(new Intent(AnaEkran.this, AyarlarEkrani.class));
            }
        }));
        final boolean guncVar = Guncelleme.bekleyenVar(this);
        m.add(new AltSayfa.Madde(R.drawable.ic_bilgi, guncVar
                ? "Güncelleme var: v" + Guncelleme.bekleyenSurum(this) : "Güncellemeyi denetle",
                null, false, new Runnable() {
            @Override
            public void run() {
                guncellemeDenetle();
            }
        }));
        AltSayfa.ac(this, sayfaKatmani, "Menü", koyu, AltSayfa.maddeler(this, m, koyu, kapatKomutu()), null);
    }

    private void sekmelerSayfasiAc() {
        Sekme t = etkinSekme();
        final boolean koyu = t != null && t.gizli;
        final int metin = Ui.renk(this, koyu ? R.color.ox_koyu_metin : R.color.ox_metin);
        final int ikincil = Ui.renk(this, koyu ? R.color.ox_koyu_ikincil : R.color.ox_ikincil);
        AltSayfa.ac(this, sayfaKatmani, "Sekmeler (" + sekmeler.size() + ")", koyu, new AltSayfa.Saglayici() {
            @Override
            public int adet() {
                return sekmeler.size();
            }

            @Override
            public View gorunum(int sira, View donustur, ViewGroup ana) {
                final Sekme s = sekmeler.get(sira);
                LinearLayout satir = new LinearLayout(AnaEkran.this);
                satir.setOrientation(LinearLayout.HORIZONTAL);
                satir.setGravity(Gravity.CENTER_VERTICAL);
                satir.setPadding(Ui.dp(AnaEkran.this, 18), Ui.dp(AnaEkran.this, 12),
                        Ui.dp(AnaEkran.this, 10), Ui.dp(AnaEkran.this, 12));

                boolean secili = s == etkinSekme();
                LinearLayout yazi = new LinearLayout(AnaEkran.this);
                yazi.setOrientation(LinearLayout.VERTICAL);
                TextView ad = Ui.metin(AnaEkran.this,
                        s.baslik == null || s.baslik.isEmpty() ? "Yeni sekme" : s.baslik, 15.5f,
                        metin);
                ad.setSingleLine(true);
                ad.setEllipsize(TextUtils.TruncateAt.END);
                yazi.addView(ad);
                String altMetin = s.gizli ? "Gizli sekme"
                        : (s.adres == null || s.adres.isEmpty() ? "Başlangıç sayfası" : kisaAdres(s.adres));
                TextView alt = Ui.metin(AnaEkran.this, altMetin, 12, ikincil);
                alt.setSingleLine(true);
                yazi.addView(alt);
                satir.addView(yazi, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

                if (secili) {
                    TextView im = Ui.kalinMetin(AnaEkran.this, "●", 11, Ui.renk(AnaEkran.this, R.color.ox_mavi));
                    LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                    ilp.rightMargin = Ui.dp(AnaEkran.this, 10);
                    satir.addView(im, ilp);
                }

                ImageView kapatD = Ui.ikon(AnaEkran.this, R.drawable.ic_kapat, 20, ikincil);
                LinearLayout.LayoutParams klp = new LinearLayout.LayoutParams(
                        Ui.dp(AnaEkran.this, 36), Ui.dp(AnaEkran.this, 36));
                kapatD.setLayoutParams(klp);
                kapatD.setScaleType(ImageView.ScaleType.CENTER);
                kapatD.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        int i = sekmeler.indexOf(s);
                        if (i >= 0) sekmeKapat(i);
                        sekmelerSayfasiAc();
                    }
                });
                satir.addView(kapatD);
                return satir;
            }

            @Override
            public void tiklandi(int sira) {
                if (sira < 0 || sira >= sekmeler.size()) return;
                sheetKapat();
                sekmeSec(sira);
            }
        }, null);
    }

    private void siteSayfasiAc() {
        final Sekme t = etkinSekme();
        if (t == null) return;
        final boolean koyu = t.gizli;
        List<AltSayfa.Madde> m = new ArrayList<>();
        m.add(new AltSayfa.Madde(R.drawable.ic_kilit,
                t.baslangic ? "Başlangıç sayfası" : (t.guvenli ? "Güvenli bağlantı" : "Bağlantı güvenli değil"),
                t.baslangic ? "" : kisaAdres(t.adres), false, null));
        m.add(new AltSayfa.Madde(R.drawable.ic_kalkan, "Kalkan",
                t.kalkan + " izleyici engellendi", false, new Runnable() {
            @Override
            public void run() {
                kalkanSayfasiAc(t);
            }
        }));
        m.add(new AltSayfa.Madde(R.drawable.ic_ana, "Masaüstü sitesi",
                t.masaustu ? "Açık" : "Kapalı", t.masaustu, new Runnable() {
            @Override
            public void run() {
                masaustuDegistir(t);
            }
        }));
        m.add(new AltSayfa.Madde(R.drawable.ic_yenile, "Sayfayı yenile", null, false, new Runnable() {
            @Override
            public void run() {
                t.oturum.reload();
            }
        }));
        m.add(new AltSayfa.Madde(R.drawable.ic_bilgi, "Site verilerini temizle",
                "Çerezler ve depolama", false, new Runnable() {
            @Override
            public void run() {
                siteVerileriniTemizle(t);
            }
        }));
        m.add(new AltSayfa.Madde(R.drawable.ic_ayar, "Ayarlar", null, false, new Runnable() {
            @Override
            public void run() {
                startActivity(new Intent(AnaEkran.this, AyarlarEkrani.class));
            }
        }));
        AltSayfa.ac(this, sayfaKatmani, hostAdi(t.adres), koyu,
                AltSayfa.maddeler(this, m, koyu, kapatKomutu()), null);
    }

    private void kalkanSayfasiAc(final Sekme t) {
        try {
            rt.getContentBlockingController().getLog(t.oturum).accept(
                    new GeckoResult.Consumer<List<ContentBlockingController.LogEntry>>() {
                        @Override
                        public void accept(List<ContentBlockingController.LogEntry> girdiler) {
                            final List<AltSayfa.Madde> m = new ArrayList<>();
                            if (girdiler != null) {
                                for (ContentBlockingController.LogEntry e : girdiler) {
                                    if (e == null || e.origin == null) continue;
                                    m.add(new AltSayfa.Madde(R.drawable.ic_kalkan, e.origin, "engellendi", false, null));
                                }
                            }
                            if (m.isEmpty()) {
                                m.add(new AltSayfa.Madde(R.drawable.ic_kalkan, "Engellenen izleyici yok",
                                        null, false, null));
                            }
                            runOnUiThread(new Runnable() {
                                @Override
                                public void run() {
                                    AltSayfa.ac(AnaEkran.this, sayfaKatmani,
                                            "Kalkan — " + t.kalkan + " engellendi", t.gizli,
                                            AltSayfa.maddeler(AnaEkran.this, m, t.gizli, kapatKomutu()), null);
                                }
                            });
                        }
                    },
                    new GeckoResult.Consumer<Throwable>() {
                        @Override
                        public void accept(Throwable e) {
                            runOnUiThread(new Runnable() {
                                @Override
                                public void run() {
                                    toast("Kalkan bilgisi alınamadı");
                                }
                            });
                        }
                    });
        } catch (Throwable e) {
            toast("Kalkan bilgisi alınamadı");
        }
    }

    private void gecmisSayfasiAc() {
        final List<Depo.Kayit> kayitlar = Depo.gecmis(this);
        List<AltSayfa.Madde> m = new ArrayList<>();
        for (final Depo.Kayit k : kayitlar) {
            String baslik = k.baslik == null || k.baslik.isEmpty() ? kisaAdres(k.url) : k.baslik;
            m.add(new AltSayfa.Madde(R.drawable.ic_gecmis, baslik, kisaAdres(k.url), false, new Runnable() {
                @Override
                public void run() {
                    acAdres(k.url);
                }
            }));
        }
        if (m.isEmpty()) m.add(new AltSayfa.Madde(R.drawable.ic_gecmis, "Geçmiş boş", null, false, null));
        m.add(AltSayfa.Madde.ayirici());
        m.add(new AltSayfa.Madde(R.drawable.ic_kapat, "Geçmişi temizle", null, false, new Runnable() {
            @Override
            public void run() {
                Depo.gecmisiTemizle(AnaEkran.this);
                toast("Geçmiş temizlendi");
            }
        }));
        AltSayfa.ac(this, sayfaKatmani, "Geçmiş", false,
                AltSayfa.maddeler(this, m, false, kapatKomutu()), null);
    }

    private void yerImleriSayfasiAc() {
        final List<Depo.Kayit> kayitlar = Depo.yerImleri(this);
        List<AltSayfa.Madde> m = new ArrayList<>();
        for (final Depo.Kayit k : kayitlar) {
            String baslik = k.baslik == null || k.baslik.isEmpty() ? kisaAdres(k.url) : k.baslik;
            m.add(new AltSayfa.Madde(R.drawable.ic_yildiz, baslik, kisaAdres(k.url), false, new Runnable() {
                @Override
                public void run() {
                    acAdres(k.url);
                }
            }));
        }
        if (m.isEmpty()) {
            m.add(new AltSayfa.Madde(R.drawable.ic_yildiz, "Henüz yer imi yok", "Menüden ekleyebilirsin", false, null));
        }
        AltSayfa.ac(this, sayfaKatmani, "Yer imleri", false,
                AltSayfa.maddeler(this, m, false, kapatKomutu()), null);
    }

    private void indirmelerSayfasiAc() {
        final List<File> dosyalar = Indirme.dosyalar(this);
        List<AltSayfa.Madde> m = new ArrayList<>();
        for (final File f : dosyalar) {
            String boyut = (f.length() / 1024) + " KB";
            m.add(new AltSayfa.Madde(R.drawable.ic_indir, f.getName(), boyut, false, new Runnable() {
                @Override
                public void run() {
                    dosyaAc(f);
                }
            }));
        }
        if (m.isEmpty()) m.add(new AltSayfa.Madde(R.drawable.ic_indir, "İndirilen dosya yok", null, false, null));
        AltSayfa.ac(this, sayfaKatmani, "İndirilenler", false,
                AltSayfa.maddeler(this, m, false, kapatKomutu()), null);
    }

    private void dosyaAc(File f) {
        try {
            if (f.getName().toLowerCase(Locale.ROOT).endsWith(".apk")) {
                startActivity(Indirme.kurulumNiyeti(this, f));
            } else {
                Intent i = new Intent(Intent.ACTION_VIEW);
                i.setDataAndType(DosyaSaglayici.uri(f), "application/octet-stream");
                i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK);
                startActivity(Intent.createChooser(i, "Aç"));
            }
        } catch (Exception e) {
            toast("Açılamadı");
        }
    }

    private void sayfadaBul() {
        final Sekme t = etkinSekme();
        if (t == null) return;
        final EditText giris = new EditText(this);
        giris.setHint("Sayfada ara");
        giris.setHintTextColor(Ui.renk(this, R.color.ox_ikincil));
        giris.setTextColor(Ui.renk(this, R.color.ox_metin));
        new AlertDialog.Builder(this)
                .setTitle("Sayfada bul")
                .setView(giris)
                .setPositiveButton("Bul", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int w) {
                        String s = giris.getText().toString();
                        if (s.isEmpty()) return;
                        try {
                            t.oturum.getFinder().find(s, 0);
                        } catch (Throwable ignored) {
                        }
                    }
                })
                .setNegativeButton("Kapat", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int w) {
                        try {
                            t.oturum.getFinder().clear();
                        } catch (Throwable ignored) {
                        }
                    }
                })
                .show();
    }

    // ================================================================
    // eylemler
    // ================================================================

    private void paylas() {
        Sekme t = etkinSekme();
        if (t == null || t.adres == null || t.adres.isEmpty()) {
            toast("Paylaşılacak adres yok");
            return;
        }
        try {
            Intent i = new Intent(Intent.ACTION_SEND);
            i.setType("text/plain");
            i.putExtra(Intent.EXTRA_TEXT, t.adres);
            startActivity(Intent.createChooser(i, "Paylaş"));
        } catch (Exception e) {
            toast("Paylaşılamadı");
        }
    }

    private void yerImiDegistir(Sekme t) {
        if (t.adres == null || !t.adres.startsWith("http")) {
            toast("Bu sayfa yer imine eklenemez");
            return;
        }
        if (Depo.yerImiVarMi(this, t.adres)) {
            Depo.yerImiSil(this, t.adres);
            toast("Yer iminden çıkarıldı");
        } else {
            Depo.yerImiEkle(this, t.adres, t.baslik);
            toast("Yer imlerine eklendi");
        }
    }

    private void siteVerileriniTemizle(Sekme t) {
        String host = hostAdi(t.adres);
        if (host == null || host.isEmpty()) {
            toast("Temizlenecek site yok");
            return;
        }
        try {
            rt.getStorageController().clearDataFromHost(host, StorageController.ClearFlags.ALL);
            toast("Site verileri silindi: " + host);
        } catch (Throwable e) {
            toast("Temizlenemedi");
        }
    }

    private void guncellemeDenetle() {
        toast("Güncelleme denetleniyor…");
        new Thread(new Runnable() {
            @Override
            public void run() {
                final Guncelleme.Sonuc s = Guncelleme.denetleVeIsaretle(AnaEkran.this, true);
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        if (s.ok && !s.guncel) {
                            new AlertDialog.Builder(AnaEkran.this)
                                    .setTitle("Yeni sürüm: " + s.surum)
                                    .setMessage(s.notlar == null || s.notlar.isEmpty()
                                            ? "Güncelleme hazır." : s.notlar)
                                    .setPositiveButton("İndir", new DialogInterface.OnClickListener() {
                                        @Override
                                        public void onClick(DialogInterface d, int w) {
                                            Guncelleme.indir(AnaEkran.this, s.url);
                                        }
                                    })
                                    .setNegativeButton("Sonra", null)
                                    .show();
                        } else if (s.ok) {
                            toast("En güncel sürümdesin (" + s.mevcut + ")");
                        } else {
                            toast("Denetlenemedi: " + s.hata);
                        }
                    }
                });
            }
        }, "ox-guncelleme").start();
    }

    private void klavyeyiKapat() {
        try {
            InputMethodManager im = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
            if (im != null) im.hideSoftInputFromWindow(adresKutusu.getWindowToken(), 0);
        } catch (Throwable ignored) {
        }
    }

    private void toast(String s) {
        Toast.makeText(this, s, Toast.LENGTH_SHORT).show();
    }

    private String kisaAdres(String uri) {
        if (uri == null) return "";
        String u = uri.replace("https://", "").replace("http://", "");
        if (u.startsWith("www.")) u = u.substring(4);
        return u.length() > 60 ? u.substring(0, 60) + "…" : u;
    }

    /** Adresin alan adı (host). */
    private String hostAdi(String uri) {
        if (uri == null || uri.isEmpty()) return "Sayfa bilgisi";
        try {
            String u = uri;
            int p = u.indexOf("://");
            if (p > 0) u = u.substring(p + 3);
            int kes = u.indexOf('/');
            if (kes > 0) u = u.substring(0, kes);
            int iki = u.lastIndexOf('@');
            if (iki >= 0) u = u.substring(iki + 1);
            int ikiN = u.indexOf(':');
            if (ikiN > 0) u = u.substring(0, ikiN);
            if (u.startsWith("www.")) u = u.substring(4);
            return u;
        } catch (Throwable e) {
            return "Sayfa bilgisi";
        }
    }

    private String izinAdi(int izin) {
        if (izin == GeckoSession.PermissionDelegate.PERMISSION_DESKTOP_NOTIFICATION) return "Bildirim göndermek";
        if (izin == GeckoSession.PermissionDelegate.PERMISSION_PERSISTENT_STORAGE) return "Kalıcı depolama";
        if (izin == GeckoSession.PermissionDelegate.PERMISSION_TRACKING) return "İzleme koruması istisnası";
        if (izin == GeckoSession.PermissionDelegate.PERMISSION_MEDIA_KEY_SYSTEM_ACCESS) return "DRM (medya)";
        if (izin == GeckoSession.PermissionDelegate.PERMISSION_STORAGE_ACCESS) return "Depolama erişimi";
        return "İzin isteniyor";
    }
}
