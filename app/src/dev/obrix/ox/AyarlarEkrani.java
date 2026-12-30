package dev.obrix.ox;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.CompoundButton;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import org.mozilla.geckoview.StorageController;

/** Ayarlar — tümü cihazda saklanır, hiçbir şey sunucuya gitmez. */
public class AyarlarEkrani extends Activity {

    private LinearLayout icerik;

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    private int renk(int id) {
        return getResources().getColor(id, getTheme());
    }

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        durumCubugu();
        ScrollView sc = new ScrollView(this);
        sc.setBackgroundColor(renk(R.color.ox_zemin));
        sc.setFitsSystemWindows(true);
        icerik = new LinearLayout(this);
        icerik.setOrientation(LinearLayout.VERTICAL);
        icerik.setPadding(dp(18), dp(18), dp(18), dp(36));
        sc.addView(icerik);
        setContentView(sc);
    }

    @Override
    protected void onResume() {
        super.onResume();
        Ekran.gorundu(this);
        icerik.removeAllViews();
        arayuzKur();
    }

    @Override
    protected void onPause() {
        Ekran.gizlendi(this);
        super.onPause();
    }

    private void arayuzKur() {
        // ---- üst çubuk: geri + başlık ----
        LinearLayout ust = new LinearLayout(this);
        ust.setOrientation(LinearLayout.HORIZONTAL);
        ust.setGravity(Gravity.CENTER_VERTICAL);
        ust.setPadding(0, dp(2), 0, dp(6));
        android.widget.ImageView geri = Ui.ikon(this, R.drawable.ic_geri, 24, renk(R.color.ox_metin));
        geri.setLayoutParams(new LinearLayout.LayoutParams(dp(40), dp(40)));
        geri.setScaleType(android.widget.ImageView.ScaleType.CENTER);
        geri.setContentDescription("Geri");
        geri.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                finish();
            }
        });
        ust.addView(geri);
        LinearLayout baslikKutu = new LinearLayout(this);
        baslikKutu.setOrientation(LinearLayout.VERTICAL);
        TextView baslikT = Ui.kalinMetin(this, "Ayarlar", 20, renk(R.color.ox_metin));
        baslikKutu.addView(baslikT);
        TextView altT = Ui.metin(this, "OX Browser " + Guncelleme.mevcutAd(this), 12, renk(R.color.ox_ikincil));
        baslikKutu.addView(altT);
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        blp.leftMargin = dp(4);
        ust.addView(baslikKutu, blp);
        icerik.addView(ust);

        // ---- Görünüm ----
        bolum("GÖRÜNÜM");
        final String[] temaAdlari = {"Sistem (otomatik)", "Açık tema", "Koyu tema"};
        secim("Tema", temaAdlari[Math.min(Ayarlar.tema(), 2)], new Runnable() {
            @Override
            public void run() {
                new AlertDialog.Builder(AyarlarEkrani.this)
                        .setTitle("Tema")
                        .setItems(temaAdlari, new android.content.DialogInterface.OnClickListener() {
                            @Override
                            public void onClick(android.content.DialogInterface d, int w) {
                                Ayarlar.tema(w);
                                Uygulama.temaUygula(AyarlarEkrani.this);
                                recreate();
                            }
                        }).show();
            }
        });

        // ---- Gizlilik ----
        bolum("GİZLİLİK KALKANI");
        final String[] gizlilikAdlari = {"Standart", "Katı (önerilen)", "En katı"};
        secim("Koruma düzeyi", gizlilikAdlari[Ayarlar.gizlilik()], new Runnable() {
            @Override
            public void run() {
                new AlertDialog.Builder(AyarlarEkrani.this)
                        .setTitle("Koruma düzeyi")
                        .setItems(gizlilikAdlari, new android.content.DialogInterface.OnClickListener() {
                            @Override
                            public void onClick(android.content.DialogInterface d, int w) {
                                Ayarlar.gizlilik(w);
                                Uygulama.ayarlariUygula();
                                tekrarCiz();
                            }
                        }).show();
            }
        });

        final String[] cerezAdlari = {
                "Tümüne izin ver", "Yalnız bu sitenin çerezleri", "Tüm çerezleri engelle",
                "Ziyaret ettiğim sitelere izin ver", "Takipçi olmayan sitelere izin ver",
                "Bu site + diğer siteleri izole et (önerilen)"
        };
        secim("Çerezler", cerezAdlari[Math.min(Ayarlar.cerez(), 5)], new Runnable() {
            @Override
            public void run() {
                new AlertDialog.Builder(AyarlarEkrani.this)
                        .setTitle("Çerezler")
                        .setItems(cerezAdlari, new android.content.DialogInterface.OnClickListener() {
                            @Override
                            public void onClick(android.content.DialogInterface d, int w) {
                                Ayarlar.cerez(w);
                                Uygulama.ayarlariUygula();
                                tekrarCiz();
                            }
                        }).show();
            }
        });

        anahtar("Parmak izi koruması", "Canvas, WebGL ve yazı tipi gibi izleme yüzeylerini sınırlar",
                Ayarlar.parmakIzi(), new CompoundButton.OnCheckedChangeListener() {
                    @Override
                    public void onCheckedChanged(CompoundButton v, boolean secili) {
                        Ayarlar.parmakIzi(secili);
                        Uygulama.ayarlariUygula();
                    }
                });

        anahtar("Global Privacy Control", "\"Verilerimi satma\" isteğini sitelere iletir",
                Ayarlar.gpc(), new CompoundButton.OnCheckedChangeListener() {
                    @Override
                    public void onCheckedChanged(CompoundButton v, boolean secili) {
                        Ayarlar.gpc(secili);
                        Uygulama.ayarlariUygula();
                    }
                });

        anahtar("Çerezleri oturum sonunda temizle", "Sekmeler kapanınca çerezler silinir",
                Ayarlar.cerezTemizle(), new CompoundButton.OnCheckedChangeListener() {
                    @Override
                    public void onCheckedChanged(CompoundButton v, boolean secili) {
                        Ayarlar.cerezTemizle(secili);
                        Uygulama.ayarlariUygula();
                    }
                });

        anahtar("Yerel ağ erişimini engelle",
                "Sitelerin modem, yazıcı, akıllı ev cihazları gibi yerel ağdaki adreslere istek atmasını önler",
                Ayarlar.lnaEngelle(), new CompoundButton.OnCheckedChangeListener() {
                    @Override
                    public void onCheckedChanged(CompoundButton v, boolean secili) {
                        Ayarlar.lnaEngelle(secili);
                        Uygulama.ayarlariUygula();
                    }
                });

        anahtar("Güvenli gezinme (Google)",
                "Ziyaret edilen adres Google Safe Browsing'e sorgulanır — gizlilik için kapalı tut",
                Ayarlar.safeBrowsing(), new CompoundButton.OnCheckedChangeListener() {
                    @Override
                    public void onCheckedChanged(CompoundButton v, boolean secili) {
                        Ayarlar.safeBrowsing(secili);
                        Uygulama.ayarlariUygula();
                    }
                });

        // ---- Bağlantı ----
        bolum("BAĞLANTI");
        anahtar("Yalnız HTTPS", "Şifresiz (http) bağlantıları engeller (özel sekmelerde her zaman açık)",
                Ayarlar.httpsOnly(), new CompoundButton.OnCheckedChangeListener() {
                    @Override
                    public void onCheckedChanged(CompoundButton v, boolean secili) {
                        Ayarlar.httpsOnly(secili);
                        Uygulama.ayarlariUygula();
                    }
                });

        anahtar("DNS over HTTPS (" + Ayarlar.dohSaglayiciAdi() + ")",
                "DNS sorguları şifreli gider; sağlayıcı kayıt tutmaz",
                Ayarlar.doh(), new CompoundButton.OnCheckedChangeListener() {
                    @Override
                    public void onCheckedChanged(CompoundButton v, boolean secili) {
                        Ayarlar.doh(secili);
                        Uygulama.ayarlariUygula();
                    }
                });

        final String[] dohAdlari = new String[Ayarlar.DOH_SAGLAYICILARI.length];
        for (int i = 0; i < dohAdlari.length; i++) dohAdlari[i] = Ayarlar.DOH_SAGLAYICILARI[i][0];
        secim("DoH sağlayıcısı", Ayarlar.dohSaglayiciAdi(), new Runnable() {
            @Override
            public void run() {
                new AlertDialog.Builder(AyarlarEkrani.this)
                        .setTitle("DoH sağlayıcısı")
                        .setItems(dohAdlari, new android.content.DialogInterface.OnClickListener() {
                            @Override
                            public void onClick(android.content.DialogInterface d, int w) {
                                Ayarlar.dohSaglayici(w);
                                Uygulama.ayarlariUygula();
                                tekrarCiz();
                            }
                        }).show();
            }
        });

        String[] motorAdlari = new String[Ayarlar.ARAMA_MOTORLARI.length];
        for (int i = 0; i < motorAdlari.length; i++) motorAdlari[i] = Ayarlar.ARAMA_MOTORLARI[i][0];
        secim("Arama motoru", motorAdlari[Math.min(Ayarlar.aramaMotoru(), motorAdlari.length - 1)],
                new Runnable() {
                    @Override
                    public void run() {
                        new AlertDialog.Builder(AyarlarEkrani.this)
                                .setTitle("Arama motoru")
                                .setItems(motorAdlari, new android.content.DialogInterface.OnClickListener() {
                                    @Override
                                    public void onClick(android.content.DialogInterface d, int w) {
                                        Ayarlar.aramaMotoru(w);
                                        tekrarCiz();
                                    }
                                }).show();
                    }
                });

        // ---- Tor ağı ----
        bolum("TOR AĞI");
        anahtar("Tor üzerinden bağlan (Orbot)",
                "Tüm trafik Tor ağından geçer ve .onion siteler açılır. Orbot uygulaması gerekir. "
                        + "Açıp kapatmak uygulamayı yeniden başlatır.",
                Ayarlar.tor(), new CompoundButton.OnCheckedChangeListener() {
                    @Override
                    public void onCheckedChanged(CompoundButton v, boolean secili) {
                        torDegistir(secili);
                    }
                });

        TextView torDurum = Ui.metin(this, "Tor durumu: " + (Ayarlar.tor()
                        ? "açık (trafik Orbot SOCKS 127.0.0.1:9050 üzerinden)" : "kapalı"),
                12.5f, renk(R.color.ox_ikincil));
        torDurum.setPadding(0, dp(2), 0, dp(2));
        icerik.addView(torDurum);
        TextView torNot = Ui.metin(this,
                "Tor açıkken: tüm bağlantılar ve aramalar Orbot SOCKS (127.0.0.1:9050) üzerinden gider, "
                        + "DNS Tor'da çözülür, DoH kapatılır, WebRTC engellenir (IP sızıntısı olmaz). "
                        + "Arama motorları listesinde \"DuckDuckGo (Tor)\" .onion adresiyle çalışır.",
                11.5f, renk(R.color.ox_ikincil));
        torNot.setLineSpacing(dp(2), 1f);
        torNot.setPadding(0, dp(2), 0, dp(6));
        icerik.addView(torNot);

        eylem("Tor bağlantısını kontrol et", new Runnable() {
            @Override
            public void run() {
                Toast.makeText(AyarlarEkrani.this, "Kontrol ediliyor…", Toast.LENGTH_SHORT).show();
                new Thread(new Runnable() {
                    @Override
                    public void run() {
                        final boolean acik = Tor.socksAcik();
                        final boolean orbot = Tor.orbotKurulu(AyarlarEkrani.this);
                        runOnUiThread(new Runnable() {
                            @Override
                            public void run() {
                                String m;
                                if (!orbot) {
                                    m = "Orbot kurulu değil. Tor için Orbot'u kurmalısın.";
                                } else if (acik) {
                                    m = "Orbot SOCKS portu açık (127.0.0.1:9050) — Tor bağlantısı hazır"
                                            + (Ayarlar.tor() ? "." : ". Ama Tor modu kapalı: Ayarlar'dan aç.");
                                } else {
                                    m = "SOCKS 127.0.0.1:9050 kapalı — Orbot çalışmıyor. "
                                            + "Aşağıdaki \"Orbot'u aç / başlat\" düğmesini kullan.";
                                }
                                new AlertDialog.Builder(AyarlarEkrani.this)
                                        .setTitle("Tor durumu")
                                        .setMessage(m)
                                        .setPositiveButton("Tamam", null)
                                        .show();
                            }
                        });
                    }
                }, "ox-tor-kontrol").start();
            }
        });

        eylem("Orbot'u aç / başlat", new Runnable() {
            @Override
            public void run() {
                Tor.orbotBaslat(AyarlarEkrani.this);
            }
        });

        if (!Tor.orbotKurulu(this)) {
            eylem("Orbot'u kur (F-Droid)", new Runnable() {
                @Override
                public void run() {
                    Tor.kurulumuAc(AyarlarEkrani.this);
                }
            });
        }

        // ---- Veriler ----
        bolum("VERİLER (YALNIZ CİHAZDA)");
        eylem("Çerezleri ve site verilerini temizle", new Runnable() {
            @Override
            public void run() {
                try {
                    Uygulama.calismaZamani.getStorageController()
                            .clearData(StorageController.ClearFlags.SITE_DATA);
                    Toast.makeText(AyarlarEkrani.this, "Site verileri temizlendi", Toast.LENGTH_SHORT).show();
                } catch (Throwable e) {
                    Toast.makeText(AyarlarEkrani.this, "Temizlenemedi", Toast.LENGTH_SHORT).show();
                }
            }
        });
        eylem("Tüm tarayıcı verilerini temizle", new Runnable() {
            @Override
            public void run() {
                new AlertDialog.Builder(AyarlarEkrani.this)
                        .setTitle("Emin misin?")
                        .setMessage("Önbellek, çerezler, izinler ve site verileri silinir.")
                        .setPositiveButton("Sil", new android.content.DialogInterface.OnClickListener() {
                            @Override
                            public void onClick(android.content.DialogInterface d, int w) {
                                try {
                                    Uygulama.calismaZamani.getStorageController()
                                            .clearData(StorageController.ClearFlags.ALL);
                                    Toast.makeText(AyarlarEkrani.this, "Tarayıcı verileri silindi", Toast.LENGTH_SHORT).show();
                                } catch (Throwable e) {
                                    Toast.makeText(AyarlarEkrani.this, "Silinemedi", Toast.LENGTH_SHORT).show();
                                }
                            }
                        })
                        .setNegativeButton("İptal", null).show();
            }
        });
        eylem("Geçmişi temizle", new Runnable() {
            @Override
            public void run() {
                Depo.gecmisiTemizle(AyarlarEkrani.this);
                Toast.makeText(AyarlarEkrani.this, "Geçmiş temizlendi", Toast.LENGTH_SHORT).show();
            }
        });
        anahtar("Uygulama kapanınca geçmişi sil", "Tarayıcı kapatılınca geçmiş kayıtları silinir",
                Ayarlar.cikistaGecmisSil(), new CompoundButton.OnCheckedChangeListener() {
                    @Override
                    public void onCheckedChanged(CompoundButton v, boolean secili) {
                        Ayarlar.cikistaGecmisSil(secili);
                    }
                });

        // ---- İndirilenler ----
        bolum("İNDİRİLENLER");
        eylem("İndirilen dosyaları yönet", new Runnable() {
            @Override
            public void run() {
                startActivity(new Intent(AyarlarEkrani.this, IndirmelerEkrani.class));
            }
        });

        // ---- Eklentiler ----
        bolum("EKLENTİLER");
        eylem("Eklentileri yönet", new Runnable() {
            @Override
            public void run() {
                startActivity(new Intent(AyarlarEkrani.this, EklentiEkrani.class));
            }
        });
        anahtar("Eklentiler gizli sekmede de çalışsın",
                "Kapalıyken eklentiler özel pencerelerde devre dışı kalır (önerilir)",
                Ayarlar.eklentiGizli(), new CompoundButton.OnCheckedChangeListener() {
                    @Override
                    public void onCheckedChanged(CompoundButton v, boolean secili) {
                        Ayarlar.eklentiGizli(secili);
                        EklentiEkrani.gizliTerkibiUygula(AyarlarEkrani.this, secili);
                    }
                });

        // ---- Güncelleme / Hakkında ----
        bolum("GÜNCELLEME");
        eylem("Güncellemeyi denetle", new Runnable() {
            @Override
            public void run() {
                Toast.makeText(AyarlarEkrani.this, "Denetleniyor…", Toast.LENGTH_SHORT).show();
                new Thread(new Runnable() {
                    @Override
                    public void run() {
                        final Guncelleme.Sonuc s = Guncelleme.denetleVeIsaretle(AyarlarEkrani.this, true);
                        runOnUiThread(new Runnable() {
                            @Override
                            public void run() {
                                if (s.ok && !s.guncel) {
                                    new AlertDialog.Builder(AyarlarEkrani.this)
                                            .setTitle("Yeni sürüm: " + s.surum)
                                            .setMessage(s.notlar == null || s.notlar.isEmpty()
                                                    ? "Güncelleme hazır." : s.notlar)
                                            .setPositiveButton("İndir (tarayıcı)", new android.content.DialogInterface.OnClickListener() {
                                                @Override
                                                public void onClick(android.content.DialogInterface d, int w) {
                                                    Guncelleme.indir(AyarlarEkrani.this, s.url);
                                                    finish();
                                                }
                                            })
                                            .setNegativeButton("Sonra", null)
                                            .show();
                                } else if (s.ok) {
                                    Toast.makeText(AyarlarEkrani.this, "En güncel sürümdesin (" + s.mevcut + ")",
                                            Toast.LENGTH_SHORT).show();
                                } else {
                                    Toast.makeText(AyarlarEkrani.this, "Denetlenemedi: " + s.hata, Toast.LENGTH_LONG).show();
                                }
                            }
                        });
                    }
                }, "ox-guncelleme").start();
            }
        });
        eylem("Kaynak kodu ve sürümler (GitHub)", new Runnable() {
            @Override
            public void run() {
                try {
                    Intent i = new Intent(AyarlarEkrani.this, AnaEkran.class);
                    i.setAction(Intent.ACTION_VIEW);
                    i.setData(Uri.parse("https://github.com/" + Guncelleme.DEPO));
                    startActivity(i);
                } catch (Exception ignored) {
                }
            }
        });

        final String cokme = Cokme.oku(this);
        if (cokme != null && !cokme.isEmpty()) {
            eylem("Son çökme kaydını göster", new Runnable() {
                @Override
                public void run() {
                    new AlertDialog.Builder(AyarlarEkrani.this)
                            .setTitle("Son çökme")
                            .setMessage(cokme)
                            .setPositiveButton("Kopyala", new android.content.DialogInterface.OnClickListener() {
                                @Override
                                public void onClick(android.content.DialogInterface d, int w) {
                                    try {
                                        android.content.ClipboardManager cm = (android.content.ClipboardManager)
                                                getSystemService(CLIPBOARD_SERVICE);
                                        if (cm != null) {
                                            cm.setPrimaryClip(android.content.ClipData.newPlainText("OX çökme", cokme));
                                            Toast.makeText(AyarlarEkrani.this, "Kopyalandı", Toast.LENGTH_SHORT).show();
                                        }
                                    } catch (Exception ignored) {
                                    }
                                }
                            })
                            .setNeutralButton("Sil", new android.content.DialogInterface.OnClickListener() {
                                @Override
                                public void onClick(android.content.DialogInterface d, int w) {
                                    Cokme.sil(AyarlarEkrani.this);
                                    tekrarCiz();
                                }
                            })
                            .setNegativeButton("Kapat", null)
                            .show();
                }
            });
        }

        TextView aciklama = new TextView(this);
        aciklama.setText("OX Browser " + Guncelleme.mevcutAd(this) + "\n"
                + "GeckoView (Mozilla, MPL-2.0) tabanlı açık kaynak tarayıcı.\n"
                + "Hesap yok · sunucu yok · telemetri yok · reklam yok\n"
                + "Geçmiş, yer imleri ve ayarlar yalnız bu cihazda tutulur.");
        aciklama.setTextColor(renk(R.color.ox_ikincil));
        aciklama.setTextSize(12.5f);
        aciklama.setPadding(0, dp(22), 0, 0);
        icerik.addView(aciklama);
    }

    private void tekrarCiz() {
        icerik.removeAllViews();
        arayuzKur();
    }

    /**
     * Tor modu anahtarını değiştirir. Tor açılıp kapatılırken:
     *  - Orbot yoksa kurulum sayfası önerilir (ayar değişmez)
     *  - değişiklik kaydedilir, Orbot başlatılır (açarken) ve uygulama yeniden başlatılır
     */
    private void torDegistir(final boolean acik) {
        if (acik && !Tor.orbotKurulu(this)) {
            new AlertDialog.Builder(this)
                    .setTitle("Orbot gerekli")
                    .setMessage("Tor ağına bağlanmak için Guardian Project'in Orbot uygulaması kurulu olmalı.\n\n"
                            + "Orbot, cihazdaki Tor sürecini çalıştırır ve 127.0.0.1:9050'te bir SOCKS portu açar.")
                    .setPositiveButton("F-Droid sayfasını aç", new android.content.DialogInterface.OnClickListener() {
                        @Override
                        public void onClick(android.content.DialogInterface d, int w) {
                            Tor.kurulumuAc(AyarlarEkrani.this);
                        }
                    })
                    .setNegativeButton("İptal", null)
                    .show();
            tekrarCiz();
            return;
        }
        Ayarlar.tor(acik);
        if (acik) {
            try {
                android.content.Intent i = new android.content.Intent(Tor.BASLA_ACTION);
                i.setPackage(Tor.ORBOT_PAKET);
                i.putExtra(Tor.EK_PAKET, getPackageName());
                sendBroadcast(i);
            } catch (Throwable ignored) {
            }
        }
        new AlertDialog.Builder(this)
                .setTitle(acik ? "Tor modu açıldı" : "Tor modu kapatıldı")
                .setMessage(acik
                        ? "Uygulama yeniden başlatılacak ve trafik Orbot SOCKS proxy'si üzerinden Tor'a gidecek.\n\n"
                        + "Orbot'u da başlatmayı unutma (Ayarlar → Tor ağı → Orbot'u aç / başlat)."
                        : "Uygulama yeniden başlatılacak; trafik yeniden normal bağlantıya dönecek.")
                .setPositiveButton("Yeniden başlat", new android.content.DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(android.content.DialogInterface d, int w) {
                        Uygulama.yenidenBaslat(AyarlarEkrani.this);
                    }
                })
                .setNegativeButton("Sonra", new android.content.DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(android.content.DialogInterface d, int w) {
                        tekrarCiz();
                    }
                })
                .show();
    }

    private void baslik(String s, float boyut) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextColor(renk(R.color.ox_metin));
        t.setTextSize(boyut);
        t.setPadding(0, dp(4), 0, dp(10));
        icerik.addView(t);
    }

    private void bolum(String s) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextColor(renk(R.color.ox_mavi));
        t.setTextSize(12);
        t.setLetterSpacing(0.08f);
        t.setPadding(0, dp(20), 0, dp(6));
        icerik.addView(t);
    }

    private TextView satirBaslik(String ad, String aciklama) {
        LinearLayout k = new LinearLayout(this);
        k.setOrientation(LinearLayout.VERTICAL);
        k.setPadding(0, dp(8), 0, dp(8));
        TextView t = new TextView(this);
        t.setText(ad);
        t.setTextColor(renk(R.color.ox_metin));
        t.setTextSize(15);
        k.addView(t);
        if (aciklama != null && !aciklama.isEmpty()) {
            TextView a = new TextView(this);
            a.setText(aciklama);
            a.setTextColor(renk(R.color.ox_ikincil));
            a.setTextSize(12);
            k.addView(a);
        }
        LinearLayout sarmal = new LinearLayout(this);
        sarmal.setOrientation(LinearLayout.HORIZONTAL);
        sarmal.setGravity(Gravity.CENTER_VERTICAL);
        sarmal.addView(k, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        icerik.addView(sarmal);
        return t;
    }

    private void anahtar(String ad, String aciklama, boolean secili, CompoundButton.OnCheckedChangeListener l) {
        LinearLayout k = new LinearLayout(this);
        k.setOrientation(LinearLayout.VERTICAL);
        k.setPadding(0, dp(8), 0, dp(8));
        TextView t = new TextView(this);
        t.setText(ad);
        t.setTextColor(renk(R.color.ox_metin));
        t.setTextSize(15);
        k.addView(t);
        if (aciklama != null) {
            TextView a = new TextView(this);
            a.setText(aciklama);
            a.setTextColor(renk(R.color.ox_ikincil));
            a.setTextSize(12);
            k.addView(a);
        }
        LinearLayout sarmal = new LinearLayout(this);
        sarmal.setOrientation(LinearLayout.HORIZONTAL);
        sarmal.setGravity(Gravity.CENTER_VERTICAL);
        sarmal.addView(k, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        Switch s = new Switch(this);
        s.setChecked(secili);
        s.setOnCheckedChangeListener(l);
        sarmal.addView(s);
        icerik.addView(sarmal);
    }

    private void secim(String ad, String deger, final Runnable tikla) {
        LinearLayout k = new LinearLayout(this);
        k.setOrientation(LinearLayout.VERTICAL);
        k.setPadding(0, dp(10), 0, dp(10));
        TextView t = new TextView(this);
        t.setText(ad);
        t.setTextColor(renk(R.color.ox_metin));
        t.setTextSize(15);
        k.addView(t);
        TextView d = new TextView(this);
        d.setText(deger + "  ›");
        d.setTextColor(renk(R.color.ox_mavi));
        d.setTextSize(13);
        k.addView(d);
        k.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                tikla.run();
            }
        });
        icerik.addView(k);
    }

    private void eylem(String ad, final Runnable tikla) {
        TextView t = new TextView(this);
        t.setText(ad);
        t.setTextColor(renk(R.color.ox_metin));
        t.setTextSize(15);
        t.setPadding(0, dp(14), 0, dp(14));
        t.setBackgroundColor(Color.TRANSPARENT);
        t.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                tikla.run();
            }
        });
        icerik.addView(t);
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
