package dev.obrix.ox;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ListView;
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

/**
 * Eklenti yöneticisi (WebExtensions / .xpi).
 *
 * Eklentiler GeckoView içinde çalışır; kurulum dosyadan veya adresten yapılır.
 * Kurulu eklentiler cihazda kalır, hiçbir hesaba bağlı değildir.
 */
public class EklentiEkrani extends Activity {

    private static final int ISTEK_XPI = 7401;

    private ListView liste;
    private TextView durum;
    private final List<WebExtension> eklentiler = new ArrayList<>();
    private final List<String> satirlar = new ArrayList<>();
    private ArrayAdapter<String> adapter;

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    private int renk(int id) {
        return getResources().getColor(id, getTheme());
    }

    private WebExtensionController denetleyici() {
        return Uygulama.calismaZamani.getWebExtensionController();
    }

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        durumCubugu();
        LinearLayout kok = new LinearLayout(this);
        kok.setOrientation(LinearLayout.VERTICAL);
        kok.setBackgroundColor(renk(R.color.ox_zemin));
        kok.setFitsSystemWindows(true);
        kok.setPadding(dp(12), dp(12), dp(12), dp(12));

        durum = new TextView(this);
        durum.setTextColor(renk(R.color.ox_ikincil));
        durum.setTextSize(12.5f);
        durum.setText("Eklentiler GeckoView (Firefox) eklenti altyapısıyla çalışır.\n"
                + "Kurduğun eklentiler yalnız bu cihazda tutulur.");
        durum.setPadding(0, 0, 0, dp(8));
        kok.addView(durum);

        LinearLayout dugmeler = new LinearLayout(this);
        dugmeler.setOrientation(LinearLayout.HORIZONTAL);

        TextView dosyadan = dugme("Dosyadan kur (.xpi)");
        dosyadan.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                xpiSec();
            }
        });
        dugmeler.addView(dosyadan);

        TextView adresten = dugme("Adresten kur");
        adresten.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                adrestenKur();
            }
        });
        dugmeler.addView(adresten);

        TextView yenile = dugme("Yenile");
        yenile.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                listele();
            }
        });
        dugmeler.addView(yenile);
        kok.addView(dugmeler);

        liste = new ListView(this);
        liste.setDivider(null);
        liste.setBackgroundColor(renk(R.color.ox_zemin));
        adapter = new ArrayAdapter<String>(this, android.R.layout.simple_list_item_1, satirlar) {
            @Override
            public View getView(int pos, View donustur, ViewGroup ana) {
                View v = super.getView(pos, donustur, ana);
                if (v instanceof TextView) {
                    TextView tv = (TextView) v;
                    tv.setTextColor(renk(R.color.ox_metin));
                    tv.setTextSize(14);
                    tv.setPadding(dp(6), dp(16), dp(6), dp(16));
                }
                return v;
            }
        };
        liste.setAdapter(adapter);
        liste.setOnItemClickListener(new AdapterView.OnItemClickListener() {
            @Override
            public void onItemClick(AdapterView<?> p, View v, int w, long id) {
                eylemMenusu(w);
            }
        });
        kok.addView(liste, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        setContentView(kok);

        kullaniciSorsun();
        listele();
    }

    private TextView dugme(String ad) {
        TextView t = new TextView(this);
        t.setText(ad);
        t.setTextColor(renk(R.color.ox_turuncu));
        t.setTextSize(13);
        t.setPadding(dp(8), dp(10), dp(8), dp(10));
        t.setClickable(true);
        return t;
    }

    /** Eklenti izinleri için onay penceresi. */
    private void kullaniciSorsun() {
        try {
            denetleyici().setPromptDelegate(new WebExtensionController.PromptDelegate() {
                @Override
                public GeckoResult<WebExtension.PermissionPromptResponse> onInstallPromptRequest(
                        final WebExtension ext, final String[] permissions,
                        String[] origins, String[] dataPermissions) {
                    final GeckoResult<WebExtension.PermissionPromptResponse> r = new GeckoResult<>();
                    final StringBuilder sb = new StringBuilder();
                    if (permissions != null) {
                        for (String p : permissions) sb.append("• ").append(p).append("\n");
                    }
                    if (origins != null) {
                        for (String o : origins) sb.append("• site: ").append(o).append("\n");
                    }
                    runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            new AlertDialog.Builder(EklentiEkrani.this)
                                    .setTitle("Eklenti kurulsun mu?")
                                    .setMessage((ext.metaData != null ? ext.metaData.name : ext.id)
                                            + " şu izinleri istiyor:\n\n" + sb)
                                    .setPositiveButton("İzin ver ve kur", new android.content.DialogInterface.OnClickListener() {
                                        @Override
                                        public void onClick(android.content.DialogInterface d, int w) {
                                            r.complete(new WebExtension.PermissionPromptResponse(true, true, false));
                                        }
                                    })
                                    .setNegativeButton("Vazgeç", new android.content.DialogInterface.OnClickListener() {
                                        @Override
                                        public void onClick(android.content.DialogInterface d, int w) {
                                            r.complete(new WebExtension.PermissionPromptResponse(false, false, false));
                                        }
                                    })
                                    .setOnCancelListener(new android.content.DialogInterface.OnCancelListener() {
                                        @Override
                                        public void onCancel(android.content.DialogInterface d) {
                                            r.complete(new WebExtension.PermissionPromptResponse(false, false, false));
                                        }
                                    })
                                    .show();
                        }
                    });
                    return r;
                }
            });
        } catch (Throwable ignored) {
        }
    }

    private void listele() {
        try {
            denetleyici().list().accept(new GeckoResult.Consumer<List<WebExtension>>() {
                @Override
                public void accept(List<WebExtension> listeSonuc) {
                    eklentiler.clear();
                    satirlar.clear();
                    if (listeSonuc != null) eklentiler.addAll(listeSonuc);
                    for (WebExtension e : eklentiler) {
                        String ad = e.metaData != null && e.metaData.name != null ? e.metaData.name : e.id;
                        String surum = e.metaData != null && e.metaData.version != null ? " v" + e.metaData.version : "";
                        boolean acik = e.metaData == null || e.metaData.enabled;
                        satirlar.add((acik ? "✅ " : "⛔ ") + ad + surum
                                + (e.isBuiltIn ? "  (yerleşik)" : "")
                                + (e.metaData != null && e.metaData.temporary ? "  (geçici)" : ""));
                    }
                    if (satirlar.isEmpty()) satirlar.add("Kurulu eklenti yok. Dosyadan .xpi kur ya da adresten ekle.");
                    runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            adapter.notifyDataSetChanged();
                        }
                    });
                }
            }, new GeckoResult.Consumer<Throwable>() {
                @Override
                public void accept(Throwable e) {
                    Toast.makeText(EklentiEkrani.this, "Eklentiler okunamadı", Toast.LENGTH_SHORT).show();
                }
            });
        } catch (Throwable e) {
            Toast.makeText(this, "GeckoView eklenti altyapısı hazır değil", Toast.LENGTH_LONG).show();
        }
    }

    private void eylemMenusu(final int sira) {
        if (sira < 0 || sira >= eklentiler.size()) return;
        final WebExtension e = eklentiler.get(sira);
        final boolean acik = e.metaData == null || e.metaData.enabled;
        String[] secenekler = {acik ? "Devre dışı bırak" : "Etkinleştir", "Kaldır", "Ayrıntılar"};
        new AlertDialog.Builder(this)
                .setTitle(e.metaData != null && e.metaData.name != null ? e.metaData.name : e.id)
                .setItems(secenekler, new android.content.DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(android.content.DialogInterface d, int w) {
                        if (w == 0) {
                            if (acik) denetleyici().disable(e, WebExtension.DisabledFlags.USER);
                            else denetleyici().enable(e, WebExtensionController.EnableSource.USER);
                            listele();
                        } else if (w == 1) {
                            denetleyici().uninstall(e);
                            listele();
                        } else {
                            String bilgi = "Kimlik: " + e.id
                                    + "\nSürüm: " + (e.metaData != null ? e.metaData.version : "?")
                                    + "\nAçıklama: " + (e.metaData != null ? e.metaData.description : "")
                                    + "\nKaynak: " + e.location;
                            new AlertDialog.Builder(EklentiEkrani.this)
                                    .setTitle("Eklenti ayrıntıları")
                                    .setMessage(bilgi)
                                    .setPositiveButton("Tamam", null).show();
                        }
                    }
                }).show();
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
        giris.setHint("https://.../eklenti.xpi");
        giris.setTextColor(renk(R.color.ox_metin));
        giris.setHintTextColor(renk(R.color.ox_ikincil));
        new AlertDialog.Builder(this)
                .setTitle("Adresten eklenti kur")
                .setMessage("Eklenti dosyasının (.xpi) adresini yaz. İmzalı olmalıdır.")
                .setView(giris)
                .setPositiveButton("Kur", new android.content.DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(android.content.DialogInterface d, int w) {
                        kur(giris.getText().toString().trim());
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
            File hedef = new File(getFilesDir(), "eklenti-" + System.currentTimeMillis() + ".xpi");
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
            kur("file://" + hedef.getAbsolutePath());
        } catch (Exception e) {
            Toast.makeText(this, "Eklenti okunamadı: " + e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    private void kur(String adres) {
        if (adres.isEmpty()) return;
        try {
            durum.setText("Kuruluyor: " + adres);
            GeckoResult<WebExtension> sonuc = adres.startsWith("file://")
                    ? denetleyici().install(adres, WebExtensionController.INSTALLATION_METHOD_FROM_FILE)
                    : denetleyici().install(adres);
            sonuc.accept(new GeckoResult.Consumer<WebExtension>() {
                @Override
                public void accept(WebExtension e) {
                    runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            Toast.makeText(EklentiEkrani.this, "Eklenti kuruldu", Toast.LENGTH_SHORT).show();
                            durum.setText("Eklentiler GeckoView (Firefox) eklenti altyapısıyla çalışır.");
                            listele();
                        }
                    });
                }
            }, new GeckoResult.Consumer<Throwable>() {
                @Override
                public void accept(final Throwable e) {
                    runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            Toast.makeText(EklentiEkrani.this,
                                    "Kurulamadı: " + e.getClass().getSimpleName()
                                            + (e.getMessage() == null ? "" : " — " + e.getMessage()),
                                    Toast.LENGTH_LONG).show();
                            durum.setText("Kurulum başarısız. Eklenti imzalı (.xpi) olmalı ve izin isteyebilir.");
                        }
                    });
                }
            });
        } catch (Throwable e) {
            Toast.makeText(this, "Kurulamadı: " + e, Toast.LENGTH_LONG).show();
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
