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
import android.graphics.Bitmap;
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
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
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
 * OX Browser ana ekranı.
 *
 * Üstte yuvarlak adres çubuğu, altında web içeriği (ya da yerel başlangıç sayfası),
 * altta ana sayfa · yeni sekme · sekmeler · menü çubuğu.
 * Sekmeler ekranı IronFox tarzı kart ızgarasıdır; koyu tema sistem ayarına uyar.
 */
public class AnaEkran extends Activity {

    private static final int ISTEK_DOSYA = 7301;
    private static final int ISTEK_IZIN = 7302;

    private GeckoRuntime rt;

    // ---- görünümler ----
    private FrameLayout kok;
    private LinearLayout ana;
    private LinearLayout ustDis;
    private LinearLayout hap;
    private ImageView geriDugme;
    private ImageView siteDugmesi;
    private ImageView paylasDugmesi;
    private EditText adresKutusu;
    private ProgressBar ilerleme;
    private FrameLayout icerikKatmani;
    private TextView cekYenile;          // aşağı çekip yenile göstergesi
    private GeckoView gorunum;
    private BaslangicSayfasi baslangic;
    private LinearLayout altCubuk;
    private ImageView anaDugmesi;
    private ImageView artiDugmesi;
    private ImageView menuDugmesi;
    private TextView sekmeSayaci;
    private TextView kalkanRozeti;      // adres çubuğundaki engellenen izleyici sayacı
    private TextView torRozeti;         // Tor modu açıkken 🧅
    private LinearLayout indirmeCubugu;  // sayfa içi indirme ilerleme çubuğu
    private TextView indirmeYazi;
    private ProgressBar indirmeCubuk;
    private TextView indirmeDugme;
    private FrameLayout sayfaKatmani;   // alt sayfalar (bottom sheet)
    private FrameLayout sekmeKatmani;   // sekmeler ekranı
    private boolean sekmePaneliGizli;   // sekmeler ekranının açık penceresi
    private LinearLayout guncellemeCubugu;  // uygulama içi güncelleme bildirimi
    private TextView guncellemeYazisi;
    private TextView guncellemeDugme;
    private boolean guncellemeKapali;       // bu oturumda kapatıldı

    // ---- durum ----
    private final List<Sekme> sekmeler = new ArrayList<>();
    private int etkin = -1;
    private boolean guvenliEkran;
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
        String oncekiAdres = "";
        int scrollY = 0;
        Bitmap kucukResim;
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
        yeniSekme(ilk, false);
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        if (intent != null && Intent.ACTION_VIEW.equals(intent.getAction()) && intent.getData() != null) {
            String u = intent.getData().toString();
            Sekme t = etkinSekme();
            if (t != null && (t.baslangic || t.adres.isEmpty())) {
                acAdres(u);
            } else {
                yeniSekme(u, false);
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
        // "Uygulama kapanınca geçmişi sil" açıksa geçmiş temizlenir
        try {
            if (Ayarlar.cikistaGecmisSil()) Depo.gecmisiTemizle(getApplicationContext());
        } catch (Throwable ignored) {
        }
        super.onDestroy();
    }

    @Override
    public void onBackPressed() {
        if (AltSayfa.acikMi(sayfaKatmani)) {
            AltSayfa.kapat(sayfaKatmani, null);
            return;
        }
        if (SekmePaneli.acikMi(sekmeKatmani)) {
            sekmePaneliKapat();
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
        sc.setBackgroundColor(Ui.renk(this, R.color.ox_zemin));
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setPadding(Ui.dp(this, 24), Ui.dp(this, 72), Ui.dp(this, 24), Ui.dp(this, 24));
        l.addView(Ui.kalinMetin(this, "OX Browser açılamadı", 20, Ui.renk(this, R.color.ox_metin)));
        TextView m = Ui.metin(this, "Tarayıcı motoru başlatılamadı.\n\n"
                + (Uygulama.hata == null ? "Bilinmeyen hata" : Uygulama.hata), 13,
                Ui.renk(this, R.color.ox_ikincil));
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
        kok.setBackgroundColor(Ui.renk(this, R.color.ox_zemin));

        ana = new LinearLayout(this);
        ana.setOrientation(LinearLayout.VERTICAL);
        ana.setBackgroundColor(cubuk);
        ana.setFitsSystemWindows(true);
        ana.setFocusableInTouchMode(true);
        getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_HIDDEN
                | WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        getWindow().setStatusBarColor(cubuk);
        getWindow().setNavigationBarColor(cubuk);

        // ---- üst çubuk ----
        ustDis = new LinearLayout(this);
        ustDis.setOrientation(LinearLayout.VERTICAL);
        ustDis.setBackgroundColor(cubuk);

        LinearLayout ustSatir = new LinearLayout(this);
        ustSatir.setOrientation(LinearLayout.HORIZONTAL);
        ustSatir.setGravity(Gravity.CENTER_VERTICAL);
        ustSatir.setPadding(Ui.dp(this, 8), Ui.dp(this, 8), Ui.dp(this, 8), Ui.dp(this, 4));

        hap = new LinearLayout(this);
        hap.setOrientation(LinearLayout.HORIZONTAL);
        hap.setGravity(Gravity.CENTER_VERTICAL);
        hap.setBackground(Ui.yuvarlak(this, Ui.renk(this, R.color.ox_hap), 24));
        hap.setPadding(Ui.dp(this, 4), 0, Ui.dp(this, 4), 0);
        hap.setMinimumHeight(Ui.dp(this, 46));

        geriDugme = Ui.ikon(this, R.drawable.ic_geri, 22, ikincil);
        geriDugme.setLayoutParams(new LinearLayout.LayoutParams(Ui.dp(this, 34), Ui.dp(this, 44)));
        geriDugme.setScaleType(ImageView.ScaleType.CENTER);
        geriDugme.setContentDescription("Geri");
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
        siteDugmesi.setContentDescription("Site bilgisi");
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

        // engellenen izleyici sayacı (kalkan): yalnız o sayfada engelleme varsa görünür
        kalkanRozeti = Ui.kalinMetin(this, "", 11.5f, Ui.renk(this, R.color.ox_turuncu));
        kalkanRozeti.setGravity(Gravity.CENTER);
        kalkanRozeti.setPadding(Ui.dp(this, 7), Ui.dp(this, 2), Ui.dp(this, 7), Ui.dp(this, 2));
        kalkanRozeti.setBackground(Ui.yuvarlak(this, Ui.renk(this, R.color.ox_kart), 11));
        kalkanRozeti.setVisibility(View.GONE);
        kalkanRozeti.setContentDescription("Engellenen izleyiciler");
        kalkanRozeti.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Sekme t = etkinSekme();
                if (t != null) kalkanSayfasiAc(t);
            }
        });
        LinearLayout.LayoutParams krlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        krlp.leftMargin = Ui.dp(this, 4);
        krlp.rightMargin = Ui.dp(this, 2);
        hap.addView(kalkanRozeti, krlp);

        // Tor rozeti: Tor modu açıkken adres çubuğunda "🧅" görünür
        torRozeti = Ui.metin(this, "🧅", 13, Ui.renk(this, R.color.ox_turuncu));
        torRozeti.setGravity(Gravity.CENTER);
        torRozeti.setPadding(Ui.dp(this, 4), 0, Ui.dp(this, 4), 0);
        torRozeti.setVisibility(Ayarlar.tor() ? View.VISIBLE : View.GONE);
        torRozeti.setContentDescription("Tor ağı açık");
        torRozeti.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startActivity(new Intent(AnaEkran.this, AyarlarEkrani.class));
            }
        });
        LinearLayout.LayoutParams trlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        trlp.leftMargin = Ui.dp(this, 2);
        hap.addView(torRozeti, trlp);

        paylasDugmesi = Ui.ikon(this, R.drawable.ic_paylas, 22, ikincil);
        paylasDugmesi.setLayoutParams(new LinearLayout.LayoutParams(Ui.dp(this, 30), Ui.dp(this, 44)));
        paylasDugmesi.setScaleType(ImageView.ScaleType.CENTER);
        paylasDugmesi.setContentDescription("Paylaş");
        paylasDugmesi.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                paylas();
            }
        });
        hap.addView(paylasDugmesi);

        ustSatir.addView(hap, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        ustDis.addView(ustSatir);

        // uygulama içi güncelleme bildirimi (en üstte ince şerit)
        guncellemeCubugu = guncellemeCubuguKur();
        ana.addView(guncellemeCubugu, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        ilerleme = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        ilerleme.setMax(100);
        ilerleme.setVisibility(View.GONE);
        ilerleme.setProgressTintList(ColorStateList.valueOf(Ui.renk(this, R.color.ox_mavi)));
        ustDis.addView(ilerleme, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 3)));
        ana.addView(ustDis);

        // ---- içerik: GeckoView + başlangıç sayfası ----
        // ---- içerik: GeckoView + başlangıç sayfası + aşağı çekip yenile ----
        // Sayfa en üstteyken parmağı aşağı çekince (Chrome'daki gibi) sayfa yenilenir.
        icerikKatmani = new FrameLayout(this) {
            private float basY;
            private boolean tutuluyor;
            private boolean basladi;

            @Override
            public boolean dispatchTouchEvent(MotionEvent ev) {
                int action = ev.getActionMasked();
                if (action == MotionEvent.ACTION_DOWN) {
                    basY = ev.getY();
                    tutuluyor = false;
                    basladi = false;
                }
                // Çekme başladıysa: bırakılınca yenile
                if (tutuluyor) {
                    if (action == MotionEvent.ACTION_MOVE) {
                        float dy = ev.getY() - basY;
                        if (dy > Ui.dp(AnaEkran.this, 150)) {
                            cekYenileGoster("↓ Bırakınca yenilenir", true);
                        }
                    } else if (action == MotionEvent.ACTION_UP) {
                        tutuluyor = false;
                        cekYenileGoster("Yenileniyor…", true);
                        sayfaCekYenile();
                    } else if (action == MotionEvent.ACTION_CANCEL) {
                        tutuluyor = false;
                        cekYenileGoster("", false);
                    }
                    return true;
                }
                if (action == MotionEvent.ACTION_MOVE && !basladi) {
                    float dy = ev.getY() - basY;
                    if (dy > Ui.dp(AnaEkran.this, 110)) {
                        Sekme t = etkinSekme();
                        boolean ustte = t != null && !t.baslangic && t.scrollY <= 0;
                        if (ustte) {
                            basladi = true;
                            tutuluyor = true;
                            // Alt görünüme (GeckoView) iptal gönder — kaydırma başlamasın
                            try {
                                MotionEvent iptal = MotionEvent.obtain(ev);
                                iptal.setAction(MotionEvent.ACTION_CANCEL);
                                super.dispatchTouchEvent(iptal);
                                iptal.recycle();
                            } catch (Throwable ignored) {
                            }
                            cekYenileGoster("↓ Bırakınca yenilenir", true);
                            return true;
                        }
                    }
                }
                return super.dispatchTouchEvent(ev);
            }
        };
        icerikKatmani.setBackgroundColor(Ui.renk(this, R.color.ox_zemin));

        gorunum = new GeckoView(this);
        gorunum.setBackgroundColor(Ui.renk(this, R.color.ox_zemin));
        icerikKatmani.addView(gorunum, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        baslangic = new BaslangicSayfasi(this, new BaslangicSayfasi.Dinleyici() {
            @Override
            public void ara(String metin) {
                Sekme t = etkinSekme();
                if (t == null) return;
                String uri = coz(metin);
                if (uri == null) return;
                baslangic.temizle();
                klavyeyiKapat();
                sayfayaGit(t, uri);
            }

            @Override
            public void motorSec() {
                motorSayfasiAc();
            }

            @Override
            public void kisayol(String adres) {
                Sekme t = etkinSekme();
                if (t == null) return;
                sayfayaGit(t, adres);
            }
        });
        baslangic.setVisibility(View.GONE);
        icerikKatmani.addView(baslangic, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        // "Aşağı çekip yenile" göstergesi (sayfanın üstünde, ortada)
        cekYenile = Ui.kalinMetin(this, "", 12.5f, Ui.renk(this, R.color.ox_metin));
        cekYenile.setPadding(Ui.dp(this, 14), Ui.dp(this, 6), Ui.dp(this, 14), Ui.dp(this, 6));
        cekYenile.setBackground(Ui.yuvarlak(this, Ui.renk(this, R.color.ox_kart), 15));
        cekYenile.setElevation(Ui.dp(this, 4));
        cekYenile.setVisibility(View.GONE);
        FrameLayout.LayoutParams ckLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        ckLp.gravity = Gravity.TOP | Gravity.CENTER_HORIZONTAL;
        ckLp.topMargin = Ui.dp(this, 10);
        icerikKatmani.addView(cekYenile, ckLp);

        ana.addView(icerikKatmani, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        // ---- alt çubuk ----
        altCubuk = new LinearLayout(this);
        altCubuk.setOrientation(LinearLayout.HORIZONTAL);
        altCubuk.setGravity(Gravity.CENTER_VERTICAL);
        altCubuk.setBackgroundColor(cubuk);
        altCubuk.setPadding(Ui.dp(this, 4), 0, Ui.dp(this, 4), 0);

        anaDugmesi = Ui.cubukDugmesi(this, R.drawable.ic_ana, ikincil);
        anaDugmesi.setContentDescription("Ana sayfa");
        anaDugmesi.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                anaDugmesiTikla();
            }
        });
        altCubuk.addView(anaDugmesi);

        artiDugmesi = Ui.cubukDugmesi(this, R.drawable.ic_arti, ikincil);
        artiDugmesi.setContentDescription("Yeni sekme");
        artiDugmesi.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Sekme t = etkinSekme();
                yeniSekme(null, t != null && t.gizli);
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
                sekmePaneliAc();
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
        menuDugmesi.setContentDescription("Menü");
        menuDugmesi.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                menuSayfasiAc();
            }
        });
        altCubuk.addView(menuDugmesi);

        ana.addView(altCubuk, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 52)));

        // ---- sayfa içi indirme çubuğu (alt çubukun hemen üstünde) ----
        indirmeCubugu = indirmeCubuguKur();
        ana.addView(indirmeCubugu, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        kok.addView(ana, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        sayfaKatmani = new FrameLayout(this);
        sayfaKatmani.setVisibility(View.GONE);
        kok.addView(sayfaKatmani, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        sekmeKatmani = new FrameLayout(this);
        sekmeKatmani.setVisibility(View.GONE);
        kok.addView(sekmeKatmani, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        setContentView(kok);
        ana.requestFocus();
    }

    // ================================================================
    // uygulama içi güncelleme bildirimi
    // ================================================================

    @Override
    protected void onResume() {
        super.onResume();
        Ekran.gorundu(this);
        Runnable tazele = new Runnable() {
            @Override
            public void run() {
                guncellemeCubugunuTazele();
            }
        };
        Guncelleme.dinleyici = tazele;
        Indirme.dinleyici = tazele;
        guncellemeCubugunuTazele();
        // Sayfa içi indirme çubuğu: 400 ms'de bir ilerlemeyi tazeler
        indirmeHandler.removeCallbacks(indirmeDongu);
        indirmeHandler.post(indirmeDongu);
        // Güncelleme denetimi uygulama açılışında yapılır; ekrana dönüşte de tetiklenir
        // (6 saatten sık çalışmaz) — arka plandan dönerken yeni sürüm kaçmasın.
        try {
            Guncelleme.zamanla(getApplicationContext());
        } catch (Throwable ignored) {
        }
    }

    @Override
    protected void onPause() {
        Guncelleme.dinleyici = null;
        Indirme.dinleyici = null;
        Ekran.gizlendi(this);
        indirmeHandler.removeCallbacks(indirmeDongu);
        super.onPause();
    }

    // ================================================================
    // sayfa içi indirme çubuğu
    // ================================================================

    private final android.os.Handler indirmeHandler = new android.os.Handler(android.os.Looper.getMainLooper());
    private final Runnable indirmeDongu = new Runnable() {
        @Override
        public void run() {
            try {
                indirmeCubugunuTazele();
            } catch (Throwable ignored) {
            }
            indirmeHandler.postDelayed(this, 400);
        }
    };

    private LinearLayout indirmeCubuguKur() {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setBackgroundColor(Ui.renk(this, R.color.ox_kart));
        c.setVisibility(View.GONE);
        c.setPadding(Ui.dp(this, 14), Ui.dp(this, 8), Ui.dp(this, 10), Ui.dp(this, 8));

        LinearLayout satir = new LinearLayout(this);
        satir.setOrientation(LinearLayout.HORIZONTAL);
        satir.setGravity(Gravity.CENTER_VERTICAL);

        ImageView ik = Ui.ikon(this, R.drawable.ic_indir, 18, Ui.renk(this, R.color.ox_mavi));
        LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(Ui.dp(this, 18), Ui.dp(this, 18));
        ilp.rightMargin = Ui.dp(this, 10);
        satir.addView(ik, ilp);

        indirmeYazi = Ui.metin(this, "", 13.5f, Ui.renk(this, R.color.ox_metin));
        indirmeYazi.setSingleLine(true);
        indirmeYazi.setEllipsize(TextUtils.TruncateAt.MIDDLE);
        satir.addView(indirmeYazi, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        indirmeDugme = Ui.kalinMetin(this, "İptal", 12.5f, Color.WHITE);
        indirmeDugme.setGravity(Gravity.CENTER);
        indirmeDugme.setPadding(Ui.dp(this, 12), Ui.dp(this, 5), Ui.dp(this, 12), Ui.dp(this, 5));
        indirmeDugme.setBackground(Ui.yuvarlak(this, Ui.renk(this, R.color.ox_mavi), 14));
        indirmeDugme.setClickable(true);
        indirmeDugme.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                indirmeDugmesi();
            }
        });
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        dlp.leftMargin = Ui.dp(this, 8);
        satir.addView(indirmeDugme, dlp);
        c.addView(satir);

        indirmeCubuk = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        indirmeCubuk.setMax(100);
        indirmeCubuk.setProgressTintList(ColorStateList.valueOf(Ui.renk(this, R.color.ox_mavi)));
        LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 3));
        plp.topMargin = Ui.dp(this, 6);
        c.addView(indirmeCubuk, plp);
        return c;
    }

    /** İndirme durumuna göre alt çubuktaki şeridi günceller. */
    private void indirmeCubugunuTazele() {
        if (indirmeCubugu == null) return;
        String ad = Indirme.aktifAd;
        if (ad != null) {
            int y = Indirme.aktifYuzde;
            long yaz = Indirme.aktifYazilan;
            long top = Indirme.aktifToplam;
            StringBuilder sb = new StringBuilder();
            sb.append("İndiriliyor: ").append(ad);
            if (y >= 0) {
                sb.append(" · %").append(y);
            }
            if (top > 0) {
                sb.append(" (").append(Indirme.boyutYazi(yaz)).append(" / ")
                        .append(Indirme.boyutYazi(top)).append(")");
            }
            indirmeYazi.setText(sb.toString());
            indirmeCubuk.setVisibility(View.VISIBLE);
            if (y >= 0) {
                indirmeCubuk.setIndeterminate(false);
                indirmeCubuk.setProgress(y);
            } else {
                indirmeCubuk.setIndeterminate(true);
            }
            indirmeDugme.setText("İptal");
            indirmeDugme.setTag("iptal");
            indirmeDugme.setVisibility(View.VISIBLE);
            indirmeCubugu.setVisibility(View.VISIBLE);
            return;
        }
        String mesaj = Indirme.sonMesaj;
        long yas = System.currentTimeMillis() - Indirme.sonMesajZaman;
        if (mesaj != null && yas < 15000L) {
            indirmeYazi.setText(mesaj);
            indirmeCubuk.setVisibility(View.GONE);
            if (Indirme.sonDosyaYolu != null) {
                indirmeDugme.setText("Aç");
                indirmeDugme.setTag("ac");
            } else {
                indirmeDugme.setText("Kapat");
                indirmeDugme.setTag("kapat");
            }
            indirmeDugme.setVisibility(View.VISIBLE);
            indirmeCubugu.setVisibility(View.VISIBLE);
            return;
        }
        indirmeCubugu.setVisibility(View.GONE);
    }

    private void indirmeDugmesi() {
        Object etiket = indirmeDugme == null ? null : indirmeDugme.getTag();
        if ("iptal".equals(etiket)) {
            Indirme.iptalEt();
            if (indirmeYazi != null) indirmeYazi.setText("İptal ediliyor…");
            return;
        }
        if ("ac".equals(etiket)) {
            try {
                startActivity(new Intent(AnaEkran.this, IndirmelerEkrani.class));
            } catch (Throwable ignored) {
            }
            Indirme.sonMesaj = null;
            indirmeCubugunuTazele();
            return;
        }
        Indirme.sonMesaj = null;
        indirmeCubugunuTazele();
    }

    /** Üstteki ince şerit: "Yeni sürüm: vX" [İndir] ya da "vX indi" [Kur]. */
    private LinearLayout guncellemeCubuguKur() {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.HORIZONTAL);
        c.setGravity(Gravity.CENTER_VERTICAL);
        c.setPadding(Ui.dp(this, 12), Ui.dp(this, 7), Ui.dp(this, 4), Ui.dp(this, 7));
        c.setBackgroundColor(Ui.renk(this, R.color.ox_kart_secili));
        c.setVisibility(View.GONE);

        ImageView ik = Ui.ikon(this, R.drawable.ic_guncelle, 20, Ui.renk(this, R.color.ox_mavi));
        LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(Ui.dp(this, 20), Ui.dp(this, 20));
        ilp.rightMargin = Ui.dp(this, 10);
        c.addView(ik, ilp);

        guncellemeYazisi = Ui.kalinMetin(this, "", 13.5f, Ui.renk(this, R.color.ox_metin));
        guncellemeYazisi.setSingleLine(true);
        guncellemeYazisi.setEllipsize(TextUtils.TruncateAt.END);
        c.addView(guncellemeYazisi, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        guncellemeDugme = Ui.kalinMetin(this, "İndir", 13, Color.WHITE);
        guncellemeDugme.setGravity(Gravity.CENTER);
        guncellemeDugme.setPadding(Ui.dp(this, 14), Ui.dp(this, 6), Ui.dp(this, 14), Ui.dp(this, 6));
        guncellemeDugme.setBackground(Ui.yuvarlak(this, Ui.renk(this, R.color.ox_mavi), 16));
        guncellemeDugme.setClickable(true);
        guncellemeDugme.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                guncellemeDugmesi();
            }
        });
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        dlp.leftMargin = Ui.dp(this, 8);
        c.addView(guncellemeDugme, dlp);

        ImageView kapatD = Ui.ikon(this, R.drawable.ic_kapat, 16, Ui.renk(this, R.color.ox_ikincil));
        kapatD.setLayoutParams(new LinearLayout.LayoutParams(Ui.dp(this, 36), Ui.dp(this, 36)));
        kapatD.setScaleType(ImageView.ScaleType.CENTER);
        kapatD.setContentDescription("Güncelleme bildirimini gizle");
        kapatD.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                guncellemeKapali = true;
                guncellemeCubugu.setVisibility(View.GONE);
            }
        });
        c.addView(kapatD);
        return c;
    }

    private void guncellemeCubugunuTazele() {
        if (guncellemeCubugu == null || guncellemeDugme == null) return;
        try {
            if (guncellemeKapali || !Guncelleme.bekleyenVar(this)) {
                guncellemeCubugu.setVisibility(View.GONE);
                return;
            }
            String surum = Guncelleme.bekleyenSurum(this);
            File apk = Guncelleme.indirilenApk(this);
            if (apk != null) {
                guncellemeYazisi.setText("OX Browser " + surum + " indi");
                guncellemeDugme.setText("Kur");
                guncellemeDugme.setTag("kur");
            } else {
                guncellemeYazisi.setText("Yeni sürüm: v" + surum);
                guncellemeDugme.setText("İndir");
                guncellemeDugme.setTag("indir");
            }
            guncellemeCubugu.setVisibility(View.VISIBLE);
        } catch (Throwable ignored) {
        }
    }

    private void guncellemeDugmesi() {
        Object etiket = guncellemeDugme == null ? null : guncellemeDugme.getTag();
        if ("kur".equals(etiket)) {
            try {
                File apk = Guncelleme.indirilenApk(this);
                if (apk == null) {
                    toast("APK bulunamadı");
                    guncellemeCubugunuTazele();
                    return;
                }
                // Kullanıcı kendsi kurar: Android kurulum ekranı açılır, onayı o verir
                startActivity(Indirme.kurulumNiyeti(this, apk));
            } catch (Throwable e) {
                toast("Kurulum ekranı açılamadı");
            }
            return;
        }
        guncellemeIndir(Guncelleme.bekleyenUrl(this));
    }

    /** İndir: APK adresi tarayıcıda açılır, indirme tarayıcının indirme yöneticisiyle yapılır. */
    private void guncellemeIndir(String url) {
        if (url == null || url.isEmpty()) url = Guncelleme.SURUM_SAYFASI;
        try {
            Sekme t = etkinSekme();
            if (t != null && t.baslangic) {
                gezin(url);
            } else {
                yeniSekme(url, false);
            }
            if (guncellemeCubugu != null) guncellemeCubugu.setVisibility(View.GONE);
            toast("OX Browser indiriliyor…");
        } catch (Throwable e) {
            toast("İndirme açılamadı");
        }
    }

    /** Ana sayfa düğmesi: sayfadaysa başlangıç sayfasına döner, zaten başlangıçtaysa yeni sekme açar. */
    private void anaDugmesiTikla() {
        Sekme t = etkinSekme();
        if (t == null) return;
        if (!t.baslangic) {
            t.baslangic = true;
            t.adres = "";
            baslangic.motorTazele();
            baslangic.temizle();
            arayuzTazele();
        } else {
            baslangic.odaklan();
        }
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

    /**
     * onNewSession ile verilen oturumu, GeckoView onu açtıktan sonra gerçek bir sekmeye dönüştürür.
     * GeckoView açma işini kendi yaptığı için burada open() çağrlmaz; yalnız oturum açık hâle
     * gelene kadar kısa aralıklarla beklenir, sonra delege ve arayüz bağlanır.
     */
    private void yeniSekmeyiSahiplen(final Sekme nt, final int deneme) {
        uiYap(new Runnable() {
            @Override
            public void run() {
                try {
                    if (nt == null || nt.oturum == null) return;
                    if (!nt.oturum.isOpen()) {
                        // GeckoView oturumu açmadıysa (istek iptal olmuş olabilir) birkac kez bekle
                        if (deneme < 40) {
                            new android.os.Handler(getMainLooper()).postDelayed(new Runnable() {
                                @Override
                                public void run() {
                                    yeniSekmeyiSahiplen(nt, deneme + 1);
                                }
                            }, 50);
                        }
                        return;
                    }
                    // aynı oturum zaten bir sekmeye bağlanmışsa tekrar ekleme
                    if (sekmeler.contains(nt)) return;
                    for (Sekme x : sekmeler) {
                        if (x.oturum == nt.oturum) return;
                    }
                    sekmeler.add(nt);
                    sekmeSec(sekmeler.size() - 1);
                } catch (Throwable e) {
                    Cokme.kaydet(e);
                }
            }
        });
    }

    private Sekme yeniSekme(String url, boolean gizli) {
        final Sekme t = new Sekme();
        t.gizli = gizli;
        t.oturum = new GeckoSession(oturumAyarlari(gizli, false));
        bagla(t);
        t.oturum.open(rt);
        sekmeler.add(t);

        sekmeSec(sekmeler.size() - 1);
        if (url != null && !url.isEmpty()) {
            sayfayaGit(t, url);
        } else {
            t.baslangic = true;
            t.adres = "";
            baslangic.motorTazele();
            baslangic.temizle();
            arayuzTazele();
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
        } catch (Throwable e) {
            Uygulama.hata = "setSession: " + e;
        }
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
            yeniSekme(null, false);
            return;
        }
        if (sira < etkin) {
            etkin--;
        } else if (sira == etkin) {
            etkin = -1;
            sekmeSec(Math.min(sira, sekmeler.size() - 1));
            return;
        }
        sekmeSayaci.setText(String.valueOf(sekmeler.size()));
    }

    private void tumuKapat() {
        for (Sekme t : sekmeler) {
            try {
                t.oturum.close();
            } catch (Throwable ignored) {
            }
        }
        sekmeler.clear();
        etkin = -1;
        sekmePaneliKapat();
        yeniSekme(null, false);
    }

    /** Sayfaya gider; başlangıç sayfası katmanını gizler, adres çubuğunu günceller. */
    private void sayfayaGit(Sekme t, String uri) {
        // .onion adresleri yalnız Tor ağınde açılabilir
        if (uri != null && uri.toLowerCase(Locale.ROOT).contains(".onion") && !Ayarlar.tor()) {
            toast(".onion siteler yalnız Tor modu açıkken açılır");
            return;
        }
        t.scrollY = 0;
        t.baslangic = false;
        t.adres = uri;
        t.baslik = "";
        t.kalkan = 0;
        arayuzTazele();
        try {
            t.oturum.loadUri(uri);
        } catch (Throwable e) {
            toast("Sayfa açılamadı");
        }
    }

    private void arayuzTazele() {
        Sekme t = etkinSekme();
        if (t == null) return;
        if (cekYenile != null) cekYenile.setVisibility(View.GONE);
        if (baslangic != null) {
            baslangic.setVisibility(t.baslangic ? View.VISIBLE : View.GONE);
        }
        gosterAdres(t);
        geriDugme.setAlpha(t.geri ? 1f : 0.4f);
        sekmeSayaci.setText(String.valueOf(sekmeler.size()));
        kalkanRozetiGuncelle(t);
        guvenlikGuncelle();
    }

    /** Aşağı çekip yenile göstergesini gösterir/gizler. */
    private void cekYenileGoster(String metin, boolean goster) {
        try {
            if (cekYenile == null) return;
            if (goster) {
                cekYenile.setText(metin);
                cekYenile.setVisibility(View.VISIBLE);
            } else {
                cekYenile.setVisibility(View.GONE);
            }
        } catch (Throwable ignored) {
        }
    }

    /** Aşağı çekip yenile: etkin sayfayı yeniden yükler. */
    private void sayfaCekYenile() {
        Sekme t = etkinSekme();
        if (t == null || t.baslangic) {
            cekYenileGoster("", false);
            return;
        }
        try {
            t.oturum.reload();
        } catch (Throwable ignored) {
        }
    }

    /** Adres çubuğundaki 🛡 sayacını günceller. */
    private void kalkanRozetiGuncelle(Sekme t) {
        try {
            if (kalkanRozeti == null) return;
            if (t != null && t.kalkan > 0) {
                kalkanRozeti.setText("🛡 " + t.kalkan);
                kalkanRozeti.setVisibility(View.VISIBLE);
            } else {
                kalkanRozeti.setVisibility(View.GONE);
            }
        } catch (Throwable ignored) {
        }
    }

    /** Gizli sekmede ekran görüntüsü / son uygulamalar önizlemesi engellenir. */
    private void guvenlikGuncelle() {
        boolean gerekli = false;
        Sekme t = etkinSekme();
        if (t != null && t.gizli) gerekli = true;
        if (SekmePaneli.acikMi(sekmeKatmani)) {
            for (Sekme s : sekmeler) {
                if (s.gizli) gerekli = true;
            }
        }
        if (gerekli == guvenliEkran) return;
        guvenliEkran = gerekli;
        if (gerekli) {
            getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        } else {
            getWindow().clearFlags(WindowManager.LayoutParams.FLAG_SECURE);
        }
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
            sp.setSpan(new ForegroundColorSpan(Ui.renk(this, R.color.ox_ikincil)),
                    Math.min(host.length(), tam.length()), tam.length(), 0);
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
        adresKutusu.clearFocus();
        klavyeyiKapat();
        sayfayaGit(t, uri);
    }

    /** Girilen metin adres mi arama mı? Adres değilse seçili arama motorunda arar. */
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

    /** Açık sayfanın tam adresine git (kısayol, geçmiş, yer imi). */
    private void acAdres(String url) {
        Sekme t = etkinSekme();
        if (t == null) {
            yeniSekme(url, false);
            return;
        }
        baslangic.temizle();
        sayfayaGit(t, url);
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
        if (adres != null && !adres.isEmpty() && !t.baslangic) {
            t.oturum.loadUri(adres);
        }
        toast(yeni ? "Masaüstü sitesi açık" : "Masaüstü sitesi kapalı");
    }

    private void tamEkranAyarla(boolean girdi) {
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
                if (t.oturum != s || url == null) return;
                if (url.startsWith("about:blank")) return;
                if (url.startsWith("data:")) {
                    // web içeriğiyle açılan data: sayfaları gezinme sayılır
                    t.baslangic = false;
                    t.adres = "";
                    if (t == etkinSekme()) arayuzTazele();
                    return;
                }
                t.baslangic = false;
                t.oncekiAdres = t.adres;
                t.adres = url;
                if (t == etkinSekme()) arayuzTazele();
                if (url.startsWith("http") && !t.gizli) {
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
                if (t == etkinSekme()) geriDugme.setAlpha(olur ? 1f : 0.4f);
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
            public GeckoResult<GeckoSession> onNewSession(final GeckoSession s, String uri) {
                // target=_blank / window.open: GeckoView burada AÇILMAMIŞ bir GeckoSession
                // bekler ve oturumu kendisi açar. Açık bir oturum verilirse GeckoView
                // "Must use an unopened GeckoSession instance" AssertionError'u fırlatır
                // ve uygulama kapanır (2.7.0'a kadar olan davranış).
                try {
                    final boolean gizli = t.gizli;
                    final boolean masaustu = t.masaustu;
                    final GeckoSession yeni = new GeckoSession(oturumAyarlari(gizli, masaustu));
                    // Delege bağları UI işi değildir; GeckoView oturumu açmadan önce bağlanır
                    // ki ilk yükleme olayları kaçmasın.
                    final Sekme nt = new Sekme();
                    nt.gizli = gizli;
                    nt.masaustu = masaustu;
                    nt.oturum = yeni;
                    bagla(nt);
                    // Oturum GeckoView tarafından açıldıktan sonra sekmeye dönüştürülüp öne alınır.
                    yeniSekmeyiSahiplen(nt, 0);
                    return GeckoResult.fromValue(yeni);
                } catch (Throwable e) {
                    Cokme.kaydet(e);
                    // null → istek reddedilir; uygulama çalışmaya devam eder
                    return null;
                }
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
                    cekYenileGoster("", false);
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
            public void onExternalResponse(GeckoSession s, final WebResponse yanit) {
                // PDF, APK, zip, resim... tüm dosya indirmeleri buradan geçer
                try {
                    Indirme.baslat(getApplicationContext(), yanit);
                    toast("İndirme başladı — ilerleme sayfanın altında");
                } catch (Throwable ignored) {
                }
                indirmeCubugunuTazele();
                // GeckoView indirme bağlantısını sayfada açıp boş bırakabiliyor:
                // sayfa indirme adresine gittiyse önceki sayfaya geri dön.
                final Sekme sekme = t;
                final String indirmeAdresi = yanit == null ? null : yanit.uri;
                try {
                    new android.os.Handler(getMainLooper()).postDelayed(new Runnable() {
                        @Override
                        public void run() {
                            try {
                                if (sekme.oturum != s) return;
                                String simdi = sekme.adres == null ? "" : sekme.adres;
                                boolean indirmeSayfasi = simdi.isEmpty()
                                        || (indirmeAdresi != null && simdi.equals(indirmeAdresi));
                                if (!indirmeSayfasi) return;
                                if (sekme.geri) {
                                    s.goBack();
                                } else if (sekme.oncekiAdres != null && sekme.oncekiAdres.startsWith("http")) {
                                    s.loadUri(sekme.oncekiAdres);
                                }
                            } catch (Throwable ignored) {
                            }
                        }
                    }, 500);
                } catch (Throwable ignored) {
                }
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
                if (t == etkinSekme()) kalkanRozetiGuncelle(t);
            }
        });

        // Sayfa kaydırma konumu: "aşağı çekip yenile" yalnız sayfa en üstteyken çalışır
        oturum.setScrollDelegate(new GeckoSession.ScrollDelegate() {
            @Override
            public void onScrollChanged(GeckoSession s, int x, int y) {
                if (t.oturum != s) return;
                t.scrollY = y;
            }
        });

        oturum.setPermissionDelegate(new GeckoSession.PermissionDelegate() {
            @Override
            public void onAndroidPermissionsRequest(GeckoSession session, String[] permissions,
                                                    final Callback callback) {
                callback.reject();
            }

            @Override
            public GeckoResult<Integer> onContentPermissionRequest(final GeckoSession session,
                                                                   final ContentPermission perm) {
                if (perm.permission == PERMISSION_GEOLOCATION) {
                    return GeckoResult.fromValue(ContentPermission.VALUE_DENY);
                }
                // Yerel ağ / yakındaki cihaz erişimi: gizlilik için her zaman reddedilir
                if (perm.permission == PERMISSION_LOCAL_NETWORK_ACCESS
                        || perm.permission == PERMISSION_LOCAL_DEVICE_ACCESS) {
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
                uiYap(new Runnable() {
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
                uiYap(new Runnable() {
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
                uiYap(new Runnable() {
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
                uiYap(new Runnable() {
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
                uiYap(new Runnable() {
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
    // alt sayfalar (menü, motor seçimi, site bilgisi, geçmiş, yer imleri)
    // ================================================================

    private Runnable kapatKomutu() {
        return new Runnable() {
            @Override
            public void run() {
                AltSayfa.kapat(sayfaKatmani, null);
            }
        };
    }

    /** Arama motoru seçimi: başlangıç sayfasındaki simgeden ve menüden açılır. */
    private void motorSayfasiAc() {
        List<AltSayfa.Madde> m = new ArrayList<>();
        int seciliMotor = Ayarlar.aramaMotoru();
        for (int i = 0; i < Ayarlar.ARAMA_MOTORLARI.length; i++) {
            final int sira = i;
            String[] motor = Ayarlar.ARAMA_MOTORLARI[i];
            m.add(new AltSayfa.Madde(R.drawable.ic_arama, motor[0],
                    i == seciliMotor ? "Şu anki arama motoru" : null, i == seciliMotor,
                    new Runnable() {
                        @Override
                        public void run() {
                            Ayarlar.aramaMotoru(sira);
                            baslangic.motorTazele();
                            toast("Arama motoru: " + Ayarlar.aramaMotoruAdi());
                        }
                    }));
        }
        AltSayfa.ac(this, sayfaKatmani, "Arama motoru", AltSayfa.maddeler(this, m, kapatKomutu()), null);
    }

    private void menuSayfasiAc() {
        final Sekme t = etkinSekme();
        if (t == null) return;
        List<AltSayfa.Madde> m = new ArrayList<>();
        m.add(new AltSayfa.Madde(R.drawable.ic_arti, "Yeni sekme", null, false, new Runnable() {
            @Override
            public void run() {
                yeniSekme(null, false);
            }
        }));
        m.add(new AltSayfa.Madde(R.drawable.ic_gizli, "Yeni gizli sekme", null, false, new Runnable() {
            @Override
            public void run() {
                yeniSekme(null, true);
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
                startActivity(new Intent(AnaEkran.this, IndirmelerEkrani.class));
            }
        }));
        m.add(new AltSayfa.Madde(R.drawable.ic_eklenti, "Eklentiler", null, false, new Runnable() {
            @Override
            public void run() {
                startActivity(new Intent(AnaEkran.this, EklentiEkrani.class));
            }
        }));
        final boolean torAcik = Ayarlar.tor();
        m.add(new AltSayfa.Madde(R.drawable.ic_kilit, "Tor ağı",
                torAcik ? "Açık — Orbot üzerinden" : "Kapalı — dokunup aç", torAcik,
                new Runnable() {
                    @Override
                    public void run() {
                        startActivity(new Intent(AnaEkran.this, AyarlarEkrani.class));
                    }
                }));
        m.add(new AltSayfa.Madde(R.drawable.ic_dosya, "Eklenti ekle (Firefox sayfası)",
                "addons.mozilla.org", false, new Runnable() {
                    @Override
                    public void run() {
                        // Eklenti ekleme sayfası (Firefox / addons.mozilla.org) tarayıcıda açılır
                        gezin(EklentiEkrani.AMO_ADRES);
                    }
                }));
        m.add(new AltSayfa.Madde(R.drawable.ic_arama, "Arama motoru", Ayarlar.aramaMotoruAdi(), false,
                new Runnable() {
                    @Override
                    public void run() {
                        motorSayfasiAc();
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
        AltSayfa.ac(this, sayfaKatmani, "Menü", AltSayfa.maddeler(this, m, kapatKomutu()), null);
    }

    private void siteSayfasiAc() {
        final Sekme t = etkinSekme();
        if (t == null) return;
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
        m.add(new AltSayfa.Madde(R.drawable.ic_kilit, "Tor ağı",
                Ayarlar.tor() ? "Açık — trafik Tor üzerinden" : "Kapalı", Ayarlar.tor(),
                new Runnable() {
                    @Override
                    public void run() {
                        startActivity(new Intent(AnaEkran.this, AyarlarEkrani.class));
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
        AltSayfa.ac(this, sayfaKatmani, hostAdi(t.adres), AltSayfa.maddeler(this, m, kapatKomutu()), null);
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
                            uiYap(new Runnable() {
                                @Override
                                public void run() {
                                    AltSayfa.ac(AnaEkran.this, sayfaKatmani,
                                            "Kalkan — " + t.kalkan + " engellendi",
                                            AltSayfa.maddeler(AnaEkran.this, m, kapatKomutu()), null);
                                }
                            });
                        }
                    },
                    new GeckoResult.Consumer<Throwable>() {
                        @Override
                        public void accept(Throwable e) {
                            uiYap(new Runnable() {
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
        m.add(new AltSayfa.Madde(R.drawable.ic_sil, "Geçmişi temizle", null, false, new Runnable() {
            @Override
            public void run() {
                Depo.gecmisiTemizle(AnaEkran.this);
                toast("Geçmiş temizlendi");
            }
        }));
        AltSayfa.ac(this, sayfaKatmani, "Geçmiş", AltSayfa.maddeler(this, m, kapatKomutu()), null);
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
        AltSayfa.ac(this, sayfaKatmani, "Yer imleri", AltSayfa.maddeler(this, m, kapatKomutu()), null);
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
    // sekmeler ekranı (IronFox tarzı kart ızgarası)
    // ================================================================

    private void sekmePaneliAc() {
        if (SekmePaneli.acikMi(sekmeKatmani)) return;
        Sekme t = etkinSekme();
        sekmePaneliGizli = t != null && t.gizli;
        if (t == null || t.baslangic) {
            sekmePaneliGoster();
            return;
        }
        // etkin sekmenin küçük resmini yakalamayı dene (başarısız olursa yine de aç)
        final boolean[] bitti = {false};
        final Runnable bitir = new Runnable() {
            @Override
            public void run() {
                if (bitti[0]) return;
                bitti[0] = true;
                uiYap(new Runnable() {
                    @Override
                    public void run() {
                        if (!isFinishing() && !isDestroyed()) sekmePaneliGoster();
                    }
                });
            }
        };
        try {
            final Sekme hedef = t;
            gorunum.capturePixels().accept(
                    new GeckoResult.Consumer<Bitmap>() {
                        @Override
                        public void accept(Bitmap bm) {
                            try {
                                if (bm != null) hedef.kucukResim = kucult(bm);
                            } catch (Throwable ignored) {
                            }
                            bitir.run();
                        }
                    },
                    new GeckoResult.Consumer<Throwable>() {
                        @Override
                        public void accept(Throwable e) {
                            bitir.run();
                        }
                    });
            // güvenlik ağı: 350 ms içinde yanıt gelmezse yine aç
            new android.os.Handler(getMainLooper()).postDelayed(bitir, 350);
        } catch (Throwable e) {
            sekmePaneliGoster();
        }
    }

    private Bitmap kucult(Bitmap bm) {
        try {
            int hedefW = 360;
            int h = (int) (bm.getHeight() * (hedefW / (float) bm.getWidth()));
            if (h < 1) h = 1;
            return Bitmap.createScaledBitmap(bm, hedefW, h, true);
        } catch (Throwable e) {
            return bm;
        }
    }

    private void sekmePaneliGoster() {
        List<SekmePaneli.SekmeBilgi> liste = new ArrayList<>();
        for (int i = 0; i < sekmeler.size(); i++) {
            Sekme s = sekmeler.get(i);
            SekmePaneli.SekmeBilgi b = new SekmePaneli.SekmeBilgi();
            b.sira = i;
            b.baslik = s.baslik;
            b.adres = s.adres;
            b.gizli = s.gizli;
            b.etkin = (i == etkin);
            b.resim = s.kucukResim;
            liste.add(b);
        }
        SekmePaneli.ac(this, sekmeKatmani, liste, sekmePaneliGizli, new SekmePaneli.Dinleyici() {
            @Override
            public void sec(int sira) {
                sekmePaneliKapat();
                sekmeSec(sira);
            }

            @Override
            public void kapat(int sira) {
                boolean pencereGizli = (sira >= 0 && sira < sekmeler.size())
                        && sekmeler.get(sira).gizli;
                sekmeKapat(sira);
                if (sekmeler.isEmpty()) {
                    sekmePaneliKapat();
                    return;
                }
                sekmePaneliGizli = pencereGizli;
                SekmePaneli.kapat(sekmeKatmani, null);
                guvenlikGuncelle();
                sekmePaneliGoster();
            }

            @Override
            public void yeniSekme(boolean gizli) {
                sekmePaneliKapat();
                AnaEkran.this.yeniSekme(null, gizli);
            }

            @Override
            public void tumuKapat(final boolean gizli) {
                new AlertDialog.Builder(AnaEkran.this)
                        .setTitle(gizli ? "Gizli sekmeler kapatılsın mı?" : "Sekmeler kapatılsın mı?")
                        .setMessage(pencereSayisi(gizli) + (gizli ? " gizli sekme" : " sekme") + " kapatılacak.")
                        .setPositiveButton("Kapat", new DialogInterface.OnClickListener() {
                            @Override
                            public void onClick(DialogInterface d, int w) {
                                pencereKapat(gizli);
                            }
                        })
                        .setNegativeButton("İptal", null)
                        .show();
            }

            @Override
            public void arama() {
                sekmePaneliKapat();
                adresKutusu.requestFocus();
            }

            @Override
            public void pencere(boolean gizli) {
                sekmePaneliGizli = gizli;
            }
        }, null);
        guvenlikGuncelle();
    }

    private int pencereSayisi(boolean gizli) {
        int n = 0;
        for (Sekme s : sekmeler) {
            if (s.gizli == gizli) n++;
        }
        return n;
    }

    /** Yalnız bir pencerenin (normal ya da gizli) sekmelerini kapatır. */
    private void pencereKapat(boolean gizli) {
        for (int i = sekmeler.size() - 1; i >= 0; i--) {
            Sekme s = sekmeler.get(i);
            if (s.gizli != gizli) continue;
            sekmeler.remove(i);
            try {
                s.oturum.close();
            } catch (Throwable ignored) {
            }
            if (i == etkin) {
                etkin = -1;
            } else if (i < etkin) {
                etkin--;
            }
        }
        if (sekmeler.isEmpty()) {
            etkin = -1;
            sekmePaneliKapat();
            yeniSekme(null, false);
            return;
        }
        if (etkin < 0) {
            int secilecek = 0;
            for (int i = 0; i < sekmeler.size(); i++) {
                if (sekmeler.get(i).gizli == gizli) {
                    secilecek = i;
                    break;
                }
            }
            sekmeSec(secilecek);
        } else {
            sekmeSayaci.setText(String.valueOf(sekmeler.size()));
        }
        sekmePaneliGizli = gizli;
        SekmePaneli.kapat(sekmeKatmani, null);
        guvenlikGuncelle();
        sekmePaneliGoster();
    }

    private void sekmePaneliKapat() {
        SekmePaneli.kapat(sekmeKatmani, null);
        guvenlikGuncelle();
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
                uiYap(new Runnable() {
                    @Override
                    public void run() {
                        if (s.ok && !s.guncel) {
                            guncellemeCubugunuTazele();
                            new AlertDialog.Builder(AnaEkran.this)
                                    .setTitle("Yeni sürüm: " + s.surum)
                                    .setMessage(s.notlar == null || s.notlar.isEmpty()
                                            ? "Güncelleme hazır." : s.notlar)
                                    .setPositiveButton("İndir", new DialogInterface.OnClickListener() {
                                        @Override
                                        public void onClick(DialogInterface d, int w) {
                                            guncellemeIndir(s.url);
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
            if (im != null) im.hideSoftInputFromWindow(getCurrentFocus() == null
                    ? null : getCurrentFocus().getWindowToken(), 0);
        } catch (Throwable ignored) {
        }
    }

    private void toast(String s) {
        try {
            Toast.makeText(this, s, Toast.LENGTH_SHORT).show();
        } catch (Throwable ignored) {
        }
    }

    /**
     * Ana iş parçacığında güvenle çalıştırır: ekran kapandıysa hiçbir şey yapmaz,
     * istisna fırlarsa çökme yerine sessizce günlüğe yazılır (GeckoView geri çağrımları
     * ekran kapandıktan sonra da gelebilir).
     */
    private void uiYap(final Runnable r) {
        try {
            runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    if (isFinishing() || isDestroyed()) return;
                    try {
                        r.run();
                    } catch (Throwable e) {
                        Cokme.kaydet(e);
                    }
                }
            });
        } catch (Throwable e) {
            Cokme.kaydet(e);
        }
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
        if (izin == GeckoSession.PermissionDelegate.PERMISSION_LOCAL_NETWORK_ACCESS) return "Yerel ağdaki cihazlara erişmek";
        if (izin == GeckoSession.PermissionDelegate.PERMISSION_LOCAL_DEVICE_ACCESS) return "Yakındaki cihazlara erişmek";
        return "İzin isteniyor";
    }
}
