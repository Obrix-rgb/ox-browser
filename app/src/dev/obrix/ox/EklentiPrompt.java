package dev.obrix.ox;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.widget.Toast;

import org.mozilla.geckoview.AllowOrDeny;
import org.mozilla.geckoview.GeckoResult;
import org.mozilla.geckoview.WebExtension;
import org.mozilla.geckoview.WebExtensionController;

/**
 * Eklenti izin pencereleri — uygulama düzeyinde tek sefer kurulur.
 *
 * WebExtensionController.PromptDelegate uygulama boyunca yaşar. Pencereyi herhangi bir
 * ekrana sabitlemek (ör. Eklentiler ekranı) o ekran kapanınca çökme nedeniydi:
 * kapanmış ekran üzerinde pencere açılamaz. Bu yüzden pencere her zaman o an
 * ön planda olan canlı ekrana (Ekran.etkin) bağlanır; canlı ekran yoksa istek
 * güvenle reddedilir, uygulama çalışmaya devam eder.
 */
final class EklentiPrompt {

    private static boolean kuruldu;

    private EklentiPrompt() {
    }

    /** Bir kez: çalışma zamanı hazır olduktan sonra çağrılır. */
    static void kur() {
        if (kuruldu) return;
        if (Uygulama.calismaZamani == null) return;
        try {
            Uygulama.calismaZamani.getWebExtensionController().setPromptDelegate(
                    new WebExtensionController.PromptDelegate() {

                        @Override
                        public GeckoResult<WebExtension.PermissionPromptResponse> onInstallPromptRequest(
                                final WebExtension ext, final String[] izinler,
                                final String[] kaynaklar, final String[] veriIzinleri) {
                            final GeckoResult<WebExtension.PermissionPromptResponse> r = new GeckoResult<>();
                            Ekran.sonra(new Runnable() {
                                @Override
                                public void run() {
                                    Activity a = Ekran.etkin();
                                    if (a == null) {
                                        // Pencere gösterecek canlı ekran yok → güvenle reddet
                                        r.complete(new WebExtension.PermissionPromptResponse(false, false, false));
                                        return;
                                    }
                                    String ad = eklentiAdi(ext);
                                    StringBuilder sb = new StringBuilder();
                                    sb.append(ad).append(" şu izinleri istiyor:\n\n");
                                    izinYaz(sb, "İzin", izinler);
                                    izinYaz(sb, "Site", kaynaklar);
                                    izinYaz(sb, "Veri", veriIzinleri);
                                    if (sb.toString().endsWith("\n\n")) {
                                        sb.append("Özel bir izin istemiyor.\n");
                                    }
                                    sb.append("\nEklenti cihazında kalır; hiçbir hesaba bağlanmaz.");
                                    new AlertDialog.Builder(a)
                                            .setTitle("Eklenti kurulsun mu?")
                                            .setMessage(sb.toString())
                                            .setPositiveButton("İzin ver ve kur", new DialogInterface.OnClickListener() {
                                                @Override
                                                public void onClick(DialogInterface d, int w) {
                                                    r.complete(new WebExtension.PermissionPromptResponse(
                                                            true, true, false));
                                                }
                                            })
                                            .setNegativeButton("Vazgeç", new DialogInterface.OnClickListener() {
                                                @Override
                                                public void onClick(DialogInterface d, int w) {
                                                    r.complete(new WebExtension.PermissionPromptResponse(
                                                            false, false, false));
                                                }
                                            })
                                            .setOnCancelListener(new DialogInterface.OnCancelListener() {
                                                @Override
                                                public void onCancel(DialogInterface d) {
                                                    r.complete(new WebExtension.PermissionPromptResponse(
                                                            false, false, false));
                                                }
                                            })
                                            .show();
                                }
                            });
                            return r;
                        }

                        @Override
                        public GeckoResult<AllowOrDeny> onUpdatePrompt(
                                final WebExtension ext, final String[] izinler,
                                final String[] kaynaklar, final String[] veriIzinleri) {
                            final GeckoResult<AllowOrDeny> r = new GeckoResult<>();
                            Ekran.sonra(new Runnable() {
                                @Override
                                public void run() {
                                    Activity a = Ekran.etkin();
                                    if (a == null) {
                                        r.complete(AllowOrDeny.DENY);
                                        return;
                                    }
                                    StringBuilder sb = new StringBuilder();
                                    sb.append(eklentiAdi(ext)).append(" güncellensin mi?\n\n");
                                    izinYaz(sb, "Yeni izin", izinler);
                                    izinYaz(sb, "Yeni site", kaynaklar);
                                    izinYaz(sb, "Yeni veri", veriIzinleri);
                                    if (sb.toString().endsWith("\n\n")) {
                                        sb.append("Yeni izin istemiyor.\n");
                                    }
                                    new AlertDialog.Builder(a)
                                            .setTitle("Eklenti güncellemesi")
                                            .setMessage(sb.toString())
                                            .setPositiveButton("Güncelle", new DialogInterface.OnClickListener() {
                                                @Override
                                                public void onClick(DialogInterface d, int w) {
                                                    r.complete(AllowOrDeny.ALLOW);
                                                }
                                            })
                                            .setNegativeButton("Vazgeç", new DialogInterface.OnClickListener() {
                                                @Override
                                                public void onClick(DialogInterface d, int w) {
                                                    r.complete(AllowOrDeny.DENY);
                                                }
                                            })
                                            .setOnCancelListener(new DialogInterface.OnCancelListener() {
                                                @Override
                                                public void onCancel(DialogInterface d) {
                                                    r.complete(AllowOrDeny.DENY);
                                                }
                                            })
                                            .show();
                                }
                            });
                            return r;
                        }

                        @Override
                        public GeckoResult<AllowOrDeny> onOptionalPrompt(
                                final WebExtension ext, final String[] izinler,
                                final String[] kaynaklar, final String[] veriIzinleri) {
                            final GeckoResult<AllowOrDeny> r = new GeckoResult<>();
                            Ekran.sonra(new Runnable() {
                                @Override
                                public void run() {
                                    Activity a = Ekran.etkin();
                                    if (a == null) {
                                        r.complete(AllowOrDeny.DENY);
                                        return;
                                    }
                                    StringBuilder sb = new StringBuilder();
                                    sb.append(eklentiAdi(ext)).append(" ek izin istiyor:\n\n");
                                    izinYaz(sb, "İzin", izinler);
                                    izinYaz(sb, "Site", kaynaklar);
                                    izinYaz(sb, "Veri", veriIzinleri);
                                    new AlertDialog.Builder(a)
                                            .setTitle("Ek izin isteği")
                                            .setMessage(sb.toString())
                                            .setPositiveButton("İzin ver", new DialogInterface.OnClickListener() {
                                                @Override
                                                public void onClick(DialogInterface d, int w) {
                                                    r.complete(AllowOrDeny.ALLOW);
                                                }
                                            })
                                            .setNegativeButton("Vazgeç", new DialogInterface.OnClickListener() {
                                                @Override
                                                public void onClick(DialogInterface d, int w) {
                                                    r.complete(AllowOrDeny.DENY);
                                                }
                                            })
                                            .setOnCancelListener(new DialogInterface.OnCancelListener() {
                                                @Override
                                                public void onCancel(DialogInterface d) {
                                                    r.complete(AllowOrDeny.DENY);
                                                }
                                            })
                                            .show();
                                }
                            });
                            return r;
                        }
                    });
            kuruldu = true;
        } catch (Throwable e) {
            Cokme.kaydet(e);
        }
    }

    /** Eklentinin okunabilir adı. */
    static String eklentiAdi(WebExtension ext) {
        if (ext == null) return "Eklenti";
        if (ext.metaData != null && ext.metaData.name != null && !ext.metaData.name.isEmpty()) {
            return ext.metaData.name;
        }
        return ext.id == null ? "Eklenti" : ext.id;
    }

    private static void izinYaz(StringBuilder sb, String baslik, String[] liste) {
        if (liste == null || liste.length == 0) return;
        sb.append(baslik).append(":\n");
        for (String s : liste) {
            if (s == null || s.isEmpty()) continue;
            sb.append("  • ").append(s).append("\n");
        }
        sb.append("\n");
    }

    /** Kısa bilgi mesajı (canlı ekran varsa). */
    static void bilgi(Activity a, String mesaj) {
        try {
            if (a != null && !a.isFinishing() && !a.isDestroyed()) {
                Toast.makeText(a, mesaj, Toast.LENGTH_SHORT).show();
            }
        } catch (Throwable ignored) {
        }
    }
}
