package dev.obrix.ox;

import android.content.Context;
import android.view.MotionEvent;

import org.mozilla.geckoview.GeckoView;

/**
 * GeckoView'ın OX sarmalayıcısı: sayfa en üstteyken aşağı doğru çekme hareketini
 * (Chrome'daki "pull to refresh") algılar.
 *
 * Dokunma olaylarını tüketmez; olaylar her zaman olduğu gibi GeckoView'a (super) iletilir.
 * Yalnızca parmağın dikey hareketini izler ve eşiği geçince dinleyiciye haber verir.
 */
class OxGorunum extends GeckoView {

    /** Çekme hareketi geri çağrıları (ana iş parçacığında çağrılır). */
    interface YenileDinleyici {
        /** Parmağı çektikçe: oran 0..1 (1 = eşik aşıldı). */
        void cekildi(float oran);

        /** Parmağı kaldırdı, eşik aşıldı → sayfayı yenile. */
        void birakildi();

        /** Hareket iptal oldu / eşik aşılmadı → göstergeyi gizle. */
        void vazgecildi();
    }

    /** Eşik: parmağın yenileme tetiklemesi için kaç dp aşağı çekilmesi gerekir. */
    private static final float ESIK_DP = 96f;

    private final float esikPx;
    private final float yatayToleransPx;

    private YenileDinleyici dinleyici;
    /** Sayfanın dikey kaydırma konumu (ScrollDelegate'den). */
    private int kaydirmaY = 0;

    private float baslangicY;
    private float baslangicX;
    private boolean izliyor;
    private boolean asildi;
    private boolean esikBildirildi;

    OxGorunum(Context c) {
        super(c);
        float d = c.getResources().getDisplayMetrics().density;
        esikPx = ESIK_DP * d;
        yatayToleransPx = 70f * d;
    }

    void setYenileDinleyici(YenileDinleyici d) {
        this.dinleyici = d;
    }

    /** Sayfanın güncel kaydırma konumu (GeckoSession.ScrollDelegate → onScrollChanged). */
    void setKaydirmaY(int y) {
        this.kaydirmaY = y;
    }

    int getKaydirmaY() {
        return kaydirmaY;
    }

    /** Yeni sayfa yüklenirken hareket durumunu sıfırlar. */
    void hareketiSifirla() {
        izliyor = false;
        asildi = false;
        esikBildirildi = false;
    }

    @Override
    public boolean dispatchTouchEvent(MotionEvent ev) {
        try {
            izle(ev);
        } catch (Throwable ignored) {
        }
        return super.dispatchTouchEvent(ev);
    }

    private void izle(MotionEvent ev) {
        if (dinleyici == null) return;
        int a = ev.getActionMasked();
        switch (a) {
            case MotionEvent.ACTION_DOWN:
                // Yalnız sayfa en üstteyken çekme hareketi başlar
                izliyor = kaydirmaY <= 1;
                asildi = false;
                esikBildirildi = false;
                baslangicY = ev.getY();
                baslangicX = ev.getX();
                break;

            case MotionEvent.ACTION_MOVE: {
                if (!izliyor) return;
                float dy = ev.getY() - baslangicY;
                float dx = Math.abs(ev.getX() - baslangicX);
                if (dy < 0) {
                    // Yukarı kaydırma → sayfa kendi işini yapıyor, çekmeyi bırak
                    if (dy < -0.12f * esikPx || dx > yatayToleransPx) {
                        izliyor = false;
                        asildi = false;
                        dinleyici.vazgecildi();
                    }
                    return;
                }
                if (dx > yatayToleransPx) {
                    // Yan hareket (yatay kaydırma/karusel) → vazgeç
                    izliyor = false;
                    asildi = false;
                    dinleyici.vazgecildi();
                    return;
                }
                float oran = Math.min(1f, dy / esikPx);
                asildi = oran >= 1f;
                if (oran > 0.02f) dinleyici.cekildi(oran);
                esikBildirildi = asildi;
                break;
            }

            case MotionEvent.ACTION_UP: {
                if (!izliyor) return;
                boolean tetikle = asildi || esikBildirildi;
                izliyor = false;
                asildi = false;
                esikBildirildi = false;
                if (tetikle) dinleyici.birakildi();
                else dinleyici.vazgecildi();
                break;
            }

            case MotionEvent.ACTION_CANCEL: {
                boolean vardi = izliyor;
                izliyor = false;
                asildi = false;
                esikBildirildi = false;
                if (vardi) dinleyici.vazgecildi();
                break;
            }
        }
    }
}
