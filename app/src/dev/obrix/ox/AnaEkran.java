package dev.obrix.ox;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.os.SystemClock;
import android.text.InputType;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ListView;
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
import org.mozilla.geckoview.WebRequestError;
import org.mozilla.geckoview.WebResponse;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * OX Browser ana ekranı: GeckoView + araç çubuğu + sekmeler + paneller.
 *
 * Hiçbir hesap/sunucu yoktur; geçmiş, yer imleri ve indirmeler cihazda kalır.
 */
public class AnaEkran extends Activity {

    private static final int ISTEK_DOSYA = 7301;
    private static final int ISTEK_IZIN = 7302;

    private GeckoRuntime rt;

    private LinearLayout kok;
    private TextView kalkanDugmesi;
    private EditText adresKutusu;
    private TextView yukleDugmesi;
    private TextView guncellemeCubugu;
    private ProgressBar ilerleme;
    private GeckoView gorunum;
    private TextView geriDugme, ileriDugme, yeniSekmeDugme, sekmeDugmesi, menuDugmesi;
    private FrameLayout panelKatmani;

    private final List<Sekme> sekmeler = new ArrayList<>();
    private int etkinSira = -1;

    /** Açık bir sekme. */
    static final class Sekme {
        GeckoSession oturum;
        boolean gizli;
        String baslik = "Yeni sekme";
        String adres = "";
        int kalkan = 0;
        boolean yukleniyor;
        boolean geri, ileri;
    }

    // ---- yaşam döngüsü ----

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        rt = Uygulama.calismaZamani;
        if (rt == null) {
            Toast.makeText(this, "Tarayıcı motoru başlatılamadı", Toast.LENGTH_LONG).show();
            finish();
            return;
        }
        arayuzKur();
        if (android.os.Build.VERSION.SDK_INT >= 33
                && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, ISTEK_IZIN);
        }
        String ilk = null;
        Intent i = getIntent();
        if (i != null && Intent.ACTION_VIEW.equals(i.getAction()) && i.getData() != null) {
            ilk = i.getData().toString();
        }
        yeniSekme(ilk, false);
        guncellemeCubuguGuncelle();
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        if (intent != null && Intent.ACTION_VIEW.equals(intent.getAction()) && intent.getData() != null) {
            String u = intent.getData().toString();
            Sekme t = etkin();
            if (t != null && t.adres.isEmpty() && !t.gizli) {
                t.oturum.loadUri(u);
            } else {
                yeniSekme(u, false);
            }
        }
        guncellemeCubuguGuncelle();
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
        if (panelKatmani != null && panelKatmani.getVisibility() == View.VISIBLE) {
            panelKapat();
            return;
        }
        Sekme t = etkin();
        if (t != null && t.geri) {
            t.oturum.goBack();
            return;
        }
        super.onBackPressed();
    }

    // ---- arayüz ----

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    private int renk(int id) {
        return getResources().getColor(id, getTheme());
    }

    private TextView dugme(String simge, float boyut, int renkId) {
        TextView t = new TextView(this);
        t.setText(simge);
        t.setTextSize(boyut);
        t.setTextColor(renk(renkId));
        t.setGravity(Gravity.CENTER);
        t.setPadding(dp(11), dp(9), dp(11), dp(9));
        t.setClickable(true);
        t.setFocusable(true);
        t.setBackgroundResource(android.R.drawable.list_selector_background);
        return t;
    }

    private void arayuzKur() {
        kok = new LinearLayout(this);
        kok.setOrientation(LinearLayout.VERTICAL);
        kok.setBackgroundColor(renk(R.color.ox_zemin));
        kok.setFitsSystemWindows(true);
        // açılışta adres kutusu odak alıp klavyeyi açmasın
        kok.setFocusableInTouchMode(true);
        getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_HIDDEN
                | WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);

        // Güncelleme çubuğu (gizli başlar)
        guncellemeCubugu = new TextView(this);
        guncellemeCubugu.setTextColor(Color.BLACK);
        guncellemeCubugu.setTextSize(13);
        guncellemeCubugu.setPadding(dp(14), dp(8), dp(14), dp(8));
        guncellemeCubugu.setBackgroundColor(renk(R.color.ox_turuncu));
        guncellemeCubugu.setVisibility(View.GONE);
        guncellemeCubugu.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Guncelleme.indir(AnaEkran.this, Guncelleme.bekleyenUrl(AnaEkran.this));
            }
        });
        kok.addView(guncellemeCubugu);

        // Adres satırı
        LinearLayout ara = new LinearLayout(this);
        ara.setOrientation(LinearLayout.HORIZONTAL);
        ara.setGravity(Gravity.CENTER_VERTICAL);
        ara.setBackgroundColor(renk(R.color.ox_yuzey));
        ara.setPadding(dp(4), dp(4), dp(4), dp(4));

        kalkanDugmesi = dugme("🛡 0", 13, R.color.ox_turuncu);
        kalkanDugmesi.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                kalkanPaneliAc();
            }
        });
        ara.addView(kalkanDugmesi, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        adresKutusu = new EditText(this);
        adresKutusu.setHint("Ara ya da adres yaz");
        adresKutusu.setHintTextColor(renk(R.color.ox_ikincil));
        adresKutusu.setTextColor(renk(R.color.ox_metin));
        adresKutusu.setTextSize(15);
        adresKutusu.setSingleLine(true);
        adresKutusu.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        adresKutusu.setImeOptions(EditorInfo.IME_ACTION_GO | EditorInfo.IME_FLAG_NO_EXTRACT_UI);
        adresKutusu.setBackgroundColor(Color.TRANSPARENT);
        adresKutusu.setPadding(dp(10), dp(8), dp(10), dp(8));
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
        LinearLayout.LayoutParams ak = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        ara.addView(adresKutusu, ak);

        yukleDugmesi = dugme("⟳", 19, R.color.ox_metin);
        yukleDugmesi.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Sekme t = etkin();
                if (t == null) return;
                if (t.yukleniyor) t.oturum.stop();
                else t.oturum.reload();
            }
        });
        ara.addView(yukleDugmesi);
        kok.addView(ara);

        // İlerleme çizgisi
        ilerleme = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        ilerleme.setMax(100);
        ilerleme.setProgress(0);
        ilerleme.setIndeterminate(false);
        ilerleme.setProgressDrawable(null);
        ilerleme.setVisibility(View.GONE);
        kok.addView(ilerleme, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(3)));

        // Tarayıcı yüzeyi
        gorunum = new GeckoView(this);
        kok.addView(gorunum, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        // Alt çubuk
        LinearLayout alt = new LinearLayout(this);
        alt.setOrientation(LinearLayout.HORIZONTAL);
        alt.setGravity(Gravity.CENTER_VERTICAL);
        alt.setBackgroundColor(renk(R.color.ox_yuzey));
        alt.setPadding(dp(2), dp(2), dp(2), dp(2));

        geriDugme = dugme("◀", 19, R.color.ox_metin);
        geriDugme.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Sekme t = etkin();
                if (t != null && t.geri) t.oturum.goBack();
            }
        });
        ileriDugme = dugme("▶", 19, R.color.ox_metin);
        ileriDugme.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Sekme t = etkin();
                if (t != null && t.ileri) t.oturum.goForward();
            }
        });
        yeniSekmeDugme = dugme("＋", 22, R.color.ox_metin);
        yeniSekmeDugme.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                yeniSekme(null, false);
            }
        });
        sekmeDugmesi = dugme("▣ 1", 16, R.color.ox_metin);
        sekmeDugmesi.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                sekmePaneliAc();
            }
        });
        menuDugmesi = dugme("☰", 20, R.color.ox_metin);
        menuDugmesi.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                menuAc();
            }
        });

        alt.addView(geriDugme);
        alt.addView(ileriDugme);
        alt.addView(yeniSekmeDugme);
        alt.addView(sekmeDugmesi);
        LinearLayout.LayoutParams bos = new LinearLayout.LayoutParams(0, dp(1), 1f);
        alt.addView(new View(this), bos);
        alt.addView(menuDugmesi);
        kok.addView(alt);

        // Panel katmanı (en üstte)
        FrameLayout dis = new FrameLayout(this);
        dis.addView(kok, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        panelKatmani = new FrameLayout(this);
        panelKatmani.setVisibility(View.GONE);
        panelKatmani.setBackgroundColor(0xCC000000);
        panelKatmani.setClickable(true);
        panelKatmani.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                panelKapat();
            }
        });
        dis.addView(panelKatmani, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        setContentView(dis);
    }

    // ---- sekmeler ----

    private Sekme etkin() {
        if (etkinSira < 0 || etkinSira >= sekmeler.size()) return null;
        return sekmeler.get(etkinSira);
    }

    private Sekme sekmeBul(GeckoSession s) {
        for (Sekme t : sekmeler) if (t.oturum == s) return t;
        return null;
    }

    private Sekme yeniSekme(String url, boolean gizli) {
        GeckoSessionSettings ayar = new GeckoSessionSettings.Builder()
                .usePrivateMode(gizli)
                .useTrackingProtection(true)
                .viewportMode(GeckoSessionSettings.VIEWPORT_MODE_MOBILE)
                .userAgentMode(GeckoSessionSettings.USER_AGENT_MODE_MOBILE)
                .displayMode(GeckoSessionSettings.DISPLAY_MODE_BROWSER)
                .suspendMediaWhenInactive(true)
                .build();
        final Sekme t = new Sekme();
        t.gizli = gizli;
        t.oturum = new GeckoSession(ayar);
        baglantilariKur(t);
        t.oturum.open(rt);
        sekmeler.add(t);
        sekmeSec(sekmeler.size() - 1);
        if (url != null) {
            t.oturum.loadUri(url);
        } else {
            baslangicSayfasi(t);
        }
        return t;
    }

    private void sekmeSec(int sira) {
        if (sira < 0 || sira >= sekmeler.size()) return;
        etkinSira = sira;
        Sekme t = sekmeler.get(sira);
        gorunum.setSession(t.oturum);
        t.oturum.setActive(true);
        arayuzYenile(t);
    }

    private void sekmeKapat(int sira) {
        if (sira < 0 || sira >= sekmeler.size()) return;
        Sekme t = sekmeler.remove(sira);
        try {
            t.oturum.close();
        } catch (Throwable ignored) {
        }
        if (sekmeler.isEmpty()) {
            etkinSira = -1;
            yeniSekme(null, false);
            return;
        }
        int yeni = Math.min(sira, sekmeler.size() - 1);
        etkinSira = -1;
        sekmeSec(yeni);
        guncelleSekmeDugmesi();
    }

    private void guncelleSekmeDugmesi() {
        sekmeDugmesi.setText("▣ " + sekmeler.size());
    }

    /** Adres çubuğu, düğmeler ve kalkan sayacı. */
    private void arayuzYenile(Sekme t) {
        if (t == null) return;
        if (!adresKutusu.hasFocus()) {
            adresKutusu.setText(t.adres == null ? "" : t.adres);
        }
        geriDugme.setAlpha(t.geri ? 1f : 0.35f);
        ileriDugme.setAlpha(t.ileri ? 1f : 0.35f);
        kalkanDugmesi.setText("🛡 " + t.kalkan);
        guncelleSekmeDugmesi();
    }

    private void adresGuncelle(Sekme t, String uri) {
        if (t == null) return;
        t.adres = uri == null ? "" : uri;
        if (t == etkin() && !adresKutusu.hasFocus()) {
            adresKutusu.setText(t.adres);
        }
    }

    /** GeckoView oturum geri çağrıları. */
    private void baglantilariKur(final Sekme t) {
        final GeckoSession oturum = t.oturum;

        oturum.setNavigationDelegate(new GeckoSession.NavigationDelegate() {
            @Override
            public void onLocationChange(GeckoSession session, String url,
                                         List<GeckoSession.PermissionDelegate.ContentPermission> perms,
                                         Boolean sameDocument) {
                adresGuncelle(t, url);
                if (Boolean.TRUE.equals(sameDocument)) return;
                if (!t.gizli) Depo.gecmiseEkle(AnaEkran.this, url, t.baslik);
            }

            @Override
            public void onCanGoBack(GeckoSession session, boolean can) {
                t.geri = can;
                if (t == etkin()) arayuzYenile(t);
            }

            @Override
            public void onCanGoForward(GeckoSession session, boolean can) {
                t.ileri = can;
                if (t == etkin()) arayuzYenile(t);
            }

            @Override
            public GeckoResult<AllowOrDeny> onLoadRequest(GeckoSession session,
                                                          GeckoSession.NavigationDelegate.LoadRequest req) {
                String uri = req.uri == null ? "" : req.uri;
                String kucuk = uri.toLowerCase(Locale.ROOT);
                if (kucuk.startsWith("http://") || kucuk.startsWith("https://")
                        || kucuk.startsWith("about:") || kucuk.startsWith("data:")
                        || kucuk.startsWith("blob:") || kucuk.startsWith("file:") || kucuk.startsWith("javascript:")) {
                    return GeckoResult.allow();
                }
                // Dış uygulama şemaları: intent, mailto, tel, market ...
                try {
                    Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse(uri));
                    i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                    startActivity(i);
                } catch (Exception ignored) {
                    Toast.makeText(AnaEkran.this, "Açılamadı: " + uri, Toast.LENGTH_SHORT).show();
                }
                return GeckoResult.deny();
            }

            @Override
            public GeckoResult<GeckoSession> onNewSession(GeckoSession session, String uri) {
                // target="_blank" / window.open → yeni sekme
                Sekme yeni = yeniSekme(null, t.gizli);
                yeni.oturum.loadUri(uri);
                return GeckoResult.fromValue(yeni.oturum);
            }

            @Override
            public GeckoResult<String> onLoadError(GeckoSession session, String uri, WebRequestError error) {
                return null;
            }
        });

        oturum.setProgressDelegate(new GeckoSession.ProgressDelegate() {
            @Override
            public void onPageStart(GeckoSession session, String url) {
                t.yukleniyor = true;
                if (t == etkin()) {
                    ilerleme.setVisibility(View.VISIBLE);
                    ilerleme.setProgress(5);
                }
            }

            @Override
            public void onPageStop(GeckoSession session, boolean success) {
                t.yukleniyor = false;
                if (t == etkin()) {
                    ilerleme.setVisibility(View.GONE);
                    ilerleme.setProgress(0);
                    arayuzYenile(t);
                }
            }

            @Override
            public void onProgressChange(GeckoSession session, int percent) {
                if (t == etkin()) {
                    ilerleme.setVisibility(View.VISIBLE);
                    ilerleme.setProgress(percent);
                }
            }

            @Override
            public void onSecurityChange(GeckoSession session, SecurityInformation info) {
                // HTTPS ise kalkan düğmesi yeşil, değilse kırmızımsı
                if (t == etkin()) {
                    kalkanDugmesi.setTextColor(info.isSecure ? renk(R.color.ox_turuncu) : Color.parseColor("#E5484D"));
                }
            }
        });

        oturum.setContentDelegate(new GeckoSession.ContentDelegate() {
            @Override
            public void onTitleChange(GeckoSession session, String title) {
                t.baslik = title == null ? "" : title;
                if (t == etkin()) {
                    arayuzYenile(t);
                }
                if (!t.gizli && t.adres.startsWith("http")) {
                    Depo.gecmiseEkle(AnaEkran.this, t.adres, t.baslik);
                }
            }

            @Override
            public void onCloseRequest(GeckoSession session) {
                int sira = sekmeler.indexOf(t);
                if (sira >= 0) sekmeKapat(sira);
            }

            @Override
            public void onExternalResponse(GeckoSession session, WebResponse response) {
                // Dosya indirmesi (APK, zip, pdf ...)
                Indirme.baslat(AnaEkran.this, response);
                Toast.makeText(AnaEkran.this, "İndirme başladı", Toast.LENGTH_SHORT).show();
            }

            @Override
            public void onCrash(GeckoSession session) {
                Toast.makeText(AnaEkran.this, "Sayfa çöktü — yeniden yükleniyor", Toast.LENGTH_SHORT).show();
                t.oturum.reload();
            }

            @Override
            public void onKill(GeckoSession session) {
                t.oturum.reload();
            }

            @Override
            public void onFirstContentfulPaint(GeckoSession session) {
                // ilk boyama — ilerleme çubuğunu bulunduğu yerde bırak
            }
        });

        oturum.setContentBlockingDelegate(new ContentBlocking.Delegate() {
            @Override
            public void onContentBlocked(GeckoSession session, ContentBlocking.BlockEvent event) {
                t.kalkan++;
                if (t == etkin()) kalkanDugmesi.setText("🛡 " + t.kalkan);
            }
        });

        oturum.setPermissionDelegate(new GeckoSession.PermissionDelegate() {
            @Override
            public void onAndroidPermissionsRequest(GeckoSession session, String[] permissions,
                                                    final Callback callback) {
                // Kamera/mikrofon gibi Android izinleri: şimdilik reddedilir.
                callback.reject();
            }

            @Override
            public GeckoResult<Integer> onContentPermissionRequest(final GeckoSession session,
                                                                   final ContentPermission perm) {
                // Konum: Android iznimiz yok → reddet. Bildirim/otomatik oynatma: sor.
                if (perm.permission == PERMISSION_GEOLOCATION) {
                    return GeckoResult.fromValue(ContentPermission.VALUE_DENY);
                }
                if (perm.permission == PERMISSION_AUTOPLAY_INAUDIBLE
                        || perm.permission == PERMISSION_AUTOPLAY_AUDIBLE) {
                    return GeckoResult.fromValue(ContentPermission.VALUE_ALLOW);
                }
                final GeckoResult<Integer> sonuc = new GeckoResult<>();
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        new AlertDialog.Builder(AnaEkran.this)
                                .setTitle("Site izin istiyor")
                                .setMessage(kisaAdres(perm.uri) + "\n\n" + izinAdi(perm.permission))
                                .setPositiveButton("İzin ver", new android.content.DialogInterface.OnClickListener() {
                                    @Override
                                    public void onClick(android.content.DialogInterface d, int w) {
                                        rt.getStorageController().setPermission(perm, ContentPermission.VALUE_ALLOW);
                                        sonuc.complete(ContentPermission.VALUE_ALLOW);
                                    }
                                })
                                .setNegativeButton("Engelle", new android.content.DialogInterface.OnClickListener() {
                                    @Override
                                    public void onClick(android.content.DialogInterface d, int w) {
                                        sonuc.complete(ContentPermission.VALUE_DENY);
                                    }
                                })
                                .setOnCancelListener(new android.content.DialogInterface.OnCancelListener() {
                                    @Override
                                    public void onCancel(android.content.DialogInterface d) {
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
                                .setPositiveButton("Tamam", new android.content.DialogInterface.OnClickListener() {
                                    @Override
                                    public void onClick(android.content.DialogInterface d, int w) {
                                        r.complete(p.dismiss());
                                    }
                                })
                                .setOnCancelListener(new android.content.DialogInterface.OnCancelListener() {
                                    @Override
                                    public void onCancel(android.content.DialogInterface d) {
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
                                .setPositiveButton("Tamam", new android.content.DialogInterface.OnClickListener() {
                                    @Override
                                    public void onClick(android.content.DialogInterface d, int w) {
                                        r.complete(p.confirm(ButtonPrompt.Type.POSITIVE));
                                    }
                                })
                                .setNegativeButton("İptal", new android.content.DialogInterface.OnClickListener() {
                                    @Override
                                    public void onClick(android.content.DialogInterface d, int w) {
                                        r.complete(p.confirm(ButtonPrompt.Type.NEGATIVE));
                                    }
                                })
                                .setOnCancelListener(new android.content.DialogInterface.OnCancelListener() {
                                    @Override
                                    public void onCancel(android.content.DialogInterface d) {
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
                        giris.setTextColor(renk(R.color.ox_metin));
                        new AlertDialog.Builder(AnaEkran.this)
                                .setTitle(p.title == null ? kisaAdres(t.adres) : p.title)
                                .setMessage(p.message)
                                .setView(giris)
                                .setPositiveButton("Tamam", new android.content.DialogInterface.OnClickListener() {
                                    @Override
                                    public void onClick(android.content.DialogInterface d, int w) {
                                        r.complete(p.confirm(giris.getText().toString()));
                                    }
                                })
                                .setNegativeButton("İptal", new android.content.DialogInterface.OnClickListener() {
                                    @Override
                                    public void onClick(android.content.DialogInterface d, int w) {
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
                                        new android.content.DialogInterface.OnClickListener() {
                                            @Override
                                            public void onClick(android.content.DialogInterface d, int w) {
                                                r.complete(p.confirm(secenekler.get(w)));
                                            }
                                        })
                                .setNegativeButton("İptal", new android.content.DialogInterface.OnClickListener() {
                                    @Override
                                    public void onClick(android.content.DialogInterface d, int w) {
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

    private GeckoSession.PromptDelegate.FilePrompt bekleyenDosya;
    private GeckoResult<GeckoSession.PromptDelegate.PromptResponse> bekleyenDosyaSonucu;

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

    private String kisaAdres(String uri) {
        if (uri == null) return "";
        String u = uri.replace("https://", "").replace("http://", "");
        return u.length() > 60 ? u.substring(0, 60) + "…" : u;
    }

    private String izinAdi(int izin) {
        if (izin == GeckoSession.PermissionDelegate.PERMISSION_DESKTOP_NOTIFICATION) return "Bildirim göndermek";
        if (izin == GeckoSession.PermissionDelegate.PERMISSION_PERSISTENT_STORAGE) return "Kalıcı depolama";
        if (izin == GeckoSession.PermissionDelegate.PERMISSION_TRACKING) return "İzleme koruması istisnası";
        if (izin == GeckoSession.PermissionDelegate.PERMISSION_MEDIA_KEY_SYSTEM_ACCESS) return "DRM (medya)";
        if (izin == GeckoSession.PermissionDelegate.PERMISSION_STORAGE_ACCESS) return "Depolama erişimi";
        return "İzin isteniyor";
    }

    // ---- gezinme ----

    private void gezin(String girdi) {
        Sekme t = etkin();
        if (t == null) return;
        String s = girdi == null ? "" : girdi.trim();
        if (s.isEmpty()) return;
        String uri;
        String kucuk = s.toLowerCase(Locale.ROOT);
        if (kucuk.startsWith("http://") || kucuk.startsWith("https://") || kucuk.startsWith("about:")
                || kucuk.startsWith("file:") || kucuk.startsWith("data:") || kucuk.startsWith("view-source:")) {
            uri = s;
        } else if (!s.contains(" ") && s.contains(".") && !s.startsWith(".") && !s.endsWith(".")) {
            uri = "https://" + s;
        } else {
            uri = Ayarlar.aramaAdresi(s);
        }
        adresKutusu.clearFocus();
        klavyeyiKapat();
        t.oturum.loadUri(uri);
    }

    private void klavyeyiKapat() {
        try {
            InputMethodManager im = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
            if (im != null) im.hideSoftInputFromWindow(adresKutusu.getWindowToken(), 0);
        } catch (Throwable ignored) {
        }
    }

    private void baslangicSayfasi(final Sekme t) {
        String html = "<!doctype html><html><head><meta charset='utf-8'>"
                + "<meta name='viewport' content='width=device-width,initial-scale=1'>"
                + "<style>body{margin:0;background:#0E0F12;color:#F2F3F5;font-family:sans-serif;display:flex;"
                + "flex-direction:column;align-items:center;justify-content:center;height:100vh;text-align:center}"
                + "h1{font-size:34px;letter-spacing:2px;margin:0}span{color:#FF6A00}"
                + "p{color:#9AA0AB;font-size:13px;line-height:1.6;padding:0 28px;max-width:420px}</style></head>"
                + "<body><h1>O<span>X</span></h1><p>Gizlilik odaklı tarayıcı.<br>"
                + "Hesap yok, sunucu yok, telemetri yok.<br>Verilerin bu cihazda kalır.</p>"
                + "<p>Adres çubuğuna yaz ya da ara. İzleyiciler kalkanla engellenir.</p></body></html>";
        try {
            t.oturum.load(new GeckoSession.Loader()
                    .data(html, "text/html")
                    .flags(GeckoSession.LOAD_FLAGS_FORCE_ALLOW_DATA_URI));
        } catch (Throwable ignored) {
        }
    }

    // ---- paneller ----

    private void panelKapat() {
        if (panelKatmani == null) return;
        panelKatmani.removeAllViews();
        panelKatmani.setVisibility(View.GONE);
    }

    private void panelAc(String baslik, String eylemAdi, final Runnable eylem,
                         List<String> satirlar, AdapterView.OnItemClickListener dinleyici,
                         AdapterView.OnItemLongClickListener uzunDinleyici, boolean ustAlta) {
        panelKatmani.removeAllViews();
        panelKatmani.setVisibility(View.VISIBLE);

        LinearLayout kutu = new LinearLayout(this);
        kutu.setOrientation(LinearLayout.VERTICAL);
        kutu.setBackgroundColor(renk(R.color.ox_yuzey));
        kutu.setPadding(dp(4), dp(4), dp(4), dp(4));

        LinearLayout bas = new LinearLayout(this);
        bas.setOrientation(LinearLayout.HORIZONTAL);
        bas.setGravity(Gravity.CENTER_VERTICAL);
        bas.setPadding(dp(12), dp(8), dp(4), dp(8));

        TextView b = new TextView(this);
        b.setText(baslik);
        b.setTextColor(renk(R.color.ox_metin));
        b.setTextSize(17);
        bas.addView(b, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        if (eylemAdi != null && eylem != null) {
            TextView e = dugme(eylemAdi, 13, R.color.ox_turuncu);
            e.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    eylem.run();
                    panelKapat();
                }
            });
            bas.addView(e);
        }
        TextView kapat = dugme("Kapat", 13, R.color.ox_ikincil);
        kapat.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                panelKapat();
            }
        });
        bas.addView(kapat);
        kutu.addView(bas);

        ListView liste = new ListView(this);
        liste.setDivider(null);
        liste.setBackgroundColor(renk(R.color.ox_yuzey));
        ArrayAdapter<String> ad = new ArrayAdapter<String>(this, android.R.layout.simple_list_item_1, satirlar) {
            @Override
            public View getView(int pos, View donustur, ViewGroup ana) {
                View v = super.getView(pos, donustur, ana);
                if (v instanceof TextView) {
                    TextView tv = (TextView) v;
                    tv.setTextColor(renk(R.color.ox_metin));
                    tv.setTextSize(14);
                    tv.setPadding(dp(14), dp(14), dp(14), dp(14));
                    tv.setSingleLine(true);
                }
                return v;
            }
        };
        liste.setAdapter(ad);
        liste.setOnItemClickListener(dinleyici);
        if (uzunDinleyici != null) liste.setOnItemLongClickListener(uzunDinleyici);
        kutu.addView(liste, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
        if (!ustAlta) lp.topMargin = dp(56);
        panelKatmani.addView(kutu, lp);
    }

    private void menuAc() {
        final String[] maddeler = {
                "Yeni sekme", "Gizli sekme", "Yer imleri", "Geçmiş", "İndirilenler",
                "Eklentiler", "Sayfada bul", "Bu sayfayı yer imine ekle",
                "Kitaplığı paylaş / kopyala", "Ayarlar", "Güncellemeyi denetle"
        };
        new AlertDialog.Builder(this)
                .setItems(maddeler, new android.content.DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(android.content.DialogInterface d, int w) {
                        menuSec(w);
                    }
                })
                .show();
    }

    private void menuSec(int w) {
        switch (w) {
            case 0:
                yeniSekme(null, false);
                break;
            case 1:
                yeniSekme(null, true);
                Toast.makeText(this, "Gizli sekme açıldı", Toast.LENGTH_SHORT).show();
                break;
            case 2:
                yerImiPaneliAc();
                break;
            case 3:
                gecmisPaneliAc();
                break;
            case 4:
                indirmePaneliAc();
                break;
            case 5:
                startActivity(new Intent(this, EklentiEkrani.class));
                break;
            case 6:
                sayfadaBul();
                break;
            case 7:
                Sekme t = etkin();
                if (t != null && t.adres.startsWith("http")) {
                    if (Depo.yerImiVarMi(this, t.adres)) {
                        Depo.yerImiSil(this, t.adres);
                        Toast.makeText(this, "Yer iminden çıkarıldı", Toast.LENGTH_SHORT).show();
                    } else {
                        Depo.yerImiEkle(this, t.adres, t.baslik);
                        Toast.makeText(this, "Yer imlerine eklendi", Toast.LENGTH_SHORT).show();
                    }
                }
                break;
            case 8:
                Sekme u = etkin();
                if (u != null && !u.adres.isEmpty()) {
                    try {
                        ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
                        if (cm != null) cm.setPrimaryClip(ClipData.newPlainText("OX", u.adres));
                        Toast.makeText(this, "Adres kopyalandı", Toast.LENGTH_SHORT).show();
                    } catch (Exception ignored) {
                    }
                }
                break;
            case 9:
                startActivity(new Intent(this, AyarlarEkrani.class));
                break;
            case 10:
                guncellemeDenetle();
                break;
            default:
                break;
        }
    }

    private void guncellemeDenetle() {
        Toast.makeText(this, "Güncelleme denetleniyor…", Toast.LENGTH_SHORT).show();
        new Thread(new Runnable() {
            @Override
            public void run() {
                final Guncelleme.Sonuc s = Guncelleme.denetleVeIsaretle(AnaEkran.this, true);
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        guncellemeCubuguGuncelle();
                        if (s.ok && !s.guncel) {
                            guncellemeCubuguGuncelle();
                            Toast.makeText(AnaEkran.this, "Yeni sürüm: " + s.surum, Toast.LENGTH_SHORT).show();
                        } else if (s.ok) {
                            Toast.makeText(AnaEkran.this, "En güncel sürümdesin (" + s.mevcut + ")", Toast.LENGTH_SHORT).show();
                        } else {
                            Toast.makeText(AnaEkran.this, "Denetlenemedi: " + s.hata, Toast.LENGTH_LONG).show();
                        }
                    }
                });
            }
        }, "ox-guncelleme").start();
    }

    private void guncellemeCubuguGuncelle() {
        if (guncellemeCubugu == null) return;
        if (Guncelleme.bekleyenVar(this)) {
            guncellemeCubugu.setText("⬆ OX Browser " + Guncelleme.bekleyenSurum(this)
                    + " hazır — dokunup indir");
            guncellemeCubugu.setVisibility(View.VISIBLE);
        } else {
            guncellemeCubugu.setVisibility(View.GONE);
        }
    }

    private void kalkanPaneliAc() {
        final Sekme t = etkin();
        if (t == null) return;
        panelAc("Kalkan — " + t.kalkan + " öğe engellendi", null, null,
                new ArrayList<String>() {{
                    add("Hesaplanıyor…");
                }}, null, null, false);
        try {
            rt.getContentBlockingController().getLog(t.oturum).accept(new GeckoResult.Consumer<List<ContentBlockingController.LogEntry>>() {
                @Override
                public void accept(List<ContentBlockingController.LogEntry> entries) {
                    final List<String> satirlar = new ArrayList<>();
                    if (entries == null || entries.isEmpty()) {
                        satirlar.add("Bu sayfada engellenen izleyici yok.");
                    } else {
                        for (ContentBlockingController.LogEntry e : entries) {
                            String o = e.origin;
                            if (o == null) continue;
                            satirlar.add("⛔ " + o);
                        }
                    }
                    runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            if (panelKatmani.getVisibility() == View.VISIBLE) {
                                panelAc("Kalkan — " + t.kalkan + " öğe engellendi", null, null,
                                        satirlar, null, null, false);
                            }
                        }
                    });
                }
            }, new GeckoResult.Consumer<Throwable>() {
                @Override
                public void accept(Throwable e) {
                }
            });
        } catch (Throwable ignored) {
        }
    }

    private void sekmePaneliAc() {
        final List<String> satirlar = new ArrayList<>();
        for (int i = 0; i < sekmeler.size(); i++) {
            Sekme t = sekmeler.get(i);
            String isaret = t.gizli ? "🕶 " : (i == etkinSira ? "▸ " : "  ");
            String b = t.baslik == null || t.baslik.isEmpty() ? "Yeni sekme" : t.baslik;
            String a = kisaAdres(t.adres);
            satirlar.add(isaret + b + (a.isEmpty() ? "" : " — " + a));
        }
        panelAc("Sekmeler", "Yeni sekme", new Runnable() {
                    @Override
                    public void run() {
                        yeniSekme(null, false);
                    }
                }, satirlar,
                new AdapterView.OnItemClickListener() {
                    @Override
                    public void onItemClick(AdapterView<?> p, View v, int w, long id) {
                        sekmeSec(w);
                        panelKapat();
                    }
                },
                new AdapterView.OnItemLongClickListener() {
                    @Override
                    public boolean onItemLongClick(AdapterView<?> p, View v, final int w, long id) {
                        new AlertDialog.Builder(AnaEkran.this)
                                .setTitle("Sekmeyi kapat?")
                                .setMessage(satirlar.get(w).trim())
                                .setPositiveButton("Kapat", new android.content.DialogInterface.OnClickListener() {
                                    @Override
                                    public void onClick(android.content.DialogInterface d, int x) {
                                        panelKapat();
                                        sekmeKapat(w);
                                    }
                                })
                                .setNegativeButton("İptal", null)
                                .show();
                        return true;
                    }
                }, false);
    }

    private void yerImiPaneliAc() {
        final List<Depo.Kayit> kayitlar = Depo.yerImleri(this);
        List<String> satirlar = new ArrayList<>();
        if (kayitlar.isEmpty()) satirlar.add("Henüz yer imi yok. Menüden ekleyebilirsin.");
        for (Depo.Kayit k : kayitlar) {
            satirlar.add("★ " + (k.baslik == null || k.baslik.isEmpty() ? kisaAdres(k.url) : k.baslik));
        }
        panelAc("Yer imleri", null, null, satirlar,
                new AdapterView.OnItemClickListener() {
                    @Override
                    public void onItemClick(AdapterView<?> p, View v, int w, long id) {
                        if (w >= kayitlar.size()) return;
                        panelKapat();
                        Sekme t = etkin();
                        if (t != null) t.oturum.loadUri(kayitlar.get(w).url);
                    }
                },
                new AdapterView.OnItemLongClickListener() {
                    @Override
                    public boolean onItemLongClick(AdapterView<?> p, View v, final int w, long id) {
                        if (w >= kayitlar.size()) return true;
                        final Depo.Kayit k = kayitlar.get(w);
                        new AlertDialog.Builder(AnaEkran.this)
                                .setTitle("Yer imini sil?")
                                .setMessage(k.baslik + "\n" + k.url)
                                .setPositiveButton("Sil", new android.content.DialogInterface.OnClickListener() {
                                    @Override
                                    public void onClick(android.content.DialogInterface d, int x) {
                                        Depo.yerImiSil(AnaEkran.this, k.url);
                                        panelKapat();
                                        yerImiPaneliAc();
                                    }
                                })
                                .setNegativeButton("İptal", null)
                                .show();
                        return true;
                    }
                }, false);
    }

    private void gecmisPaneliAc() {
        final List<Depo.Kayit> kayitlar = Depo.gecmis(this);
        List<String> satirlar = new ArrayList<>();
        if (kayitlar.isEmpty()) satirlar.add("Geçmiş boş.");
        for (Depo.Kayit k : kayitlar) {
            String b = k.baslik == null || k.baslik.isEmpty() ? kisaAdres(k.url) : k.baslik;
            satirlar.add("🕘 " + b);
        }
        panelAc("Geçmiş", "Temizle", new Runnable() {
                    @Override
                    public void run() {
                        Depo.gecmisiTemizle(AnaEkran.this);
                        Toast.makeText(AnaEkran.this, "Geçmiş temizlendi", Toast.LENGTH_SHORT).show();
                    }
                }, satirlar,
                new AdapterView.OnItemClickListener() {
                    @Override
                    public void onItemClick(AdapterView<?> p, View v, int w, long id) {
                        if (w >= kayitlar.size()) return;
                        panelKapat();
                        Sekme t = etkin();
                        if (t != null) t.oturum.loadUri(kayitlar.get(w).url);
                    }
                }, null, false);
    }

    private void indirmePaneliAc() {
        final List<File> dosyalar = Indirme.dosyalar(this);
        List<String> satirlar = new ArrayList<>();
        if (dosyalar.isEmpty()) satirlar.add("İndirilen dosya yok.");
        for (File f : dosyalar) {
            satirlar.add("⬇ " + f.getName() + "  (" + (f.length() / 1024) + " KB)");
        }
        panelAc("İndirilenler", null, null, satirlar,
                new AdapterView.OnItemClickListener() {
                    @Override
                    public void onItemClick(AdapterView<?> p, View v, int w, long id) {
                        if (w >= dosyalar.size()) return;
                        File f = dosyalar.get(w);
                        try {
                            if (f.getName().toLowerCase(Locale.ROOT).endsWith(".apk")) {
                                startActivity(Indirme.kurulumNiyeti(AnaEkran.this, f));
                            } else {
                                Intent i = new Intent(Intent.ACTION_VIEW);
                                i.setDataAndType(DosyaSaglayici.uri(f), "application/octet-stream");
                                i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK);
                                startActivity(Intent.createChooser(i, "Aç"));
                            }
                        } catch (Exception e) {
                            Toast.makeText(AnaEkran.this, "Açılamadı", Toast.LENGTH_SHORT).show();
                        }
                    }
                }, null, false);
    }

    private void sayfadaBul() {
        final Sekme t = etkin();
        if (t == null) return;
        final EditText giris = new EditText(this);
        giris.setHint("Sayfada ara");
        giris.setHintTextColor(renk(R.color.ox_ikincil));
        giris.setTextColor(renk(R.color.ox_metin));
        final TextView durum = new TextView(this);
        durum.setTextColor(renk(R.color.ox_ikincil));
        durum.setPadding(dp(20), dp(4), dp(20), 0);
        LinearLayout kutu = new LinearLayout(this);
        kutu.setOrientation(LinearLayout.VERTICAL);
        kutu.addView(giris);
        kutu.addView(durum);
        new AlertDialog.Builder(this)
                .setTitle("Sayfada bul")
                .setView(kutu)
                .setPositiveButton("Bul", new android.content.DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(android.content.DialogInterface d, int w) {
                        String s = giris.getText().toString();
                        if (s.isEmpty()) return;
                        try {
                            t.oturum.getFinder().find(s, 0);
                        } catch (Throwable ignored) {
                        }
                        durum.setText("Aranıyor: " + s);
                    }
                })
                .setNegativeButton("Kapat", null)
                .show();
    }
}
