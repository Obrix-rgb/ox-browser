package dev.obrix.ox;

import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Küçük arayüz yardımcıları: dp, renk, yuvarlak zemin, ikon ve metin üretimi. */
final class Ui {

    private Ui() {
    }

    static int dp(Context c, float v) {
        return Math.round(v * c.getResources().getDisplayMetrics().density);
    }

    static int renk(Context c, int id) {
        return c.getResources().getColor(id, c.getTheme());
    }

    static int ekranGenisligi(Context c) {
        return c.getResources().getDisplayMetrics().widthPixels;
    }

    static int ekranYuksekligi(Context c) {
        return c.getResources().getDisplayMetrics().heightPixels;
    }

    /** Düz renkli yuvarlak kutu. */
    static GradientDrawable yuvarlak(Context c, int dolgu, float yaricapDp) {
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.RECTANGLE);
        g.setColor(dolgu);
        g.setCornerRadius(dp(c, yaricapDp));
        return g;
    }

    /** Çerçeveli yuvarlak kutu (ör. sekme sayacı). */
    static GradientDrawable cerceveli(Context c, int dolgu, int cizgi, float yaricapDp, float kalinlikDp) {
        GradientDrawable g = yuvarlak(c, dolgu, yaricapDp);
        g.setStroke(dp(c, kalinlikDp), cizgi);
        return g;
    }

    /** Yalnız üst köşeleri yuvarlak zemin (alt sayfalar için). */
    static GradientDrawable ustYuvarlak(Context c, int dolgu, float yaricapDp) {
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.RECTANGLE);
        g.setColor(dolgu);
        float r = dp(c, yaricapDp);
        g.setCornerRadii(new float[]{r, r, r, r, 0, 0, 0, 0});
        return g;
    }

    /** Renklendirilebilir ikon. */
    static ImageView ikon(Context c, int res, int boyutDp, int renk) {
        ImageView v = new ImageView(c);
        v.setImageResource(res);
        v.setColorFilter(renk);
        v.setScaleType(ImageView.ScaleType.FIT_CENTER);
        return v;
    }

    static TextView metin(Context c, String s, float boyutSp, int renk) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextSize(boyutSp);
        t.setTextColor(renk);
        t.setBackgroundColor(Color.TRANSPARENT);
        return t;
    }

    static TextView kalinMetin(Context c, String s, float boyutSp, int renk) {
        TextView t = metin(c, s, boyutSp, renk);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        return t;
    }

    /** Ağırlıklı, ortalanmış tıklanabilir ikon düğmesi (alt çubuk için). */
    static ImageView cubukDugmesi(Context c, int res, int renk) {
        ImageView v = ikon(c, res, 24, renk);
        v.setScaleType(ImageView.ScaleType.CENTER);
        v.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f));
        v.setBackgroundResource(android.R.drawable.list_selector_background);
        return v;
    }

    static View ayirici(Context c, int renk) {
        View v = new View(c);
        v.setBackgroundColor(renk);
        v.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, dp(c, 0.7f))));
        return v;
    }

    static void bosluk(View v, int dp) {
        v.setPadding(0, 0, 0, dp);
    }

    static int sp2px(Context c, float sp) {
        return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, sp,
                c.getResources().getDisplayMetrics()));
    }

    static LinearLayout satir(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.HORIZONTAL);
        l.setGravity(Gravity.CENTER_VERTICAL);
        return l;
    }
}
