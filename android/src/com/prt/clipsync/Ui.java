package com.prt.clipsync;

import android.app.Activity;
import android.content.Context;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.graphics.drawable.StateListDrawable;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;

public class Ui {

    private Ui() {
    }

    public static boolean koyuMu(Context c) {
        return (c.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)
                == Configuration.UI_MODE_NIGHT_YES;
    }

    public static int dp(Context c, int v) {
        return (int) (v * c.getResources().getDisplayMetrics().density + 0.5f);
    }

    public static int zemin(Context c) {
        return koyuMu(c) ? Color.parseColor("#121212") : Color.parseColor("#FAFAFA");
    }

    public static int yuzey(Context c) {
        return koyuMu(c) ? Color.parseColor("#1F1F1F") : Color.WHITE;
    }

    public static int metin(Context c) {
        return koyuMu(c) ? Color.parseColor("#ECEFF1") : Color.parseColor("#212121");
    }

    public static int ikincilMetin(Context c) {
        return koyuMu(c) ? Color.parseColor("#B0BEC5") : Color.parseColor("#616161");
    }

    public static int birincil(Context c) {
        return koyuMu(c) ? Color.parseColor("#03DAC6") : Color.parseColor("#1565C0");
    }

    public static int birincilMetin(Context c) {
        return koyuMu(c) ? Color.parseColor("#003332") : Color.WHITE;
    }

    public static int tehlike(Context c) {
        return koyuMu(c) ? Color.parseColor("#EF9A9A") : Color.parseColor("#C62828");
    }

    private static GradientDrawable yuvarlak(Context c, int dolgu, int kontur, int kalinlikDp) {
        return yuvarlak(c, dolgu, kontur, kalinlikDp, 10);
    }

    private static GradientDrawable yuvarlak(Context c, int dolgu, int kontur, int kalinlikDp, int radiusDp) {
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.RECTANGLE);
        g.setCornerRadius(dp(c, radiusDp));
        g.setColor(dolgu);
        if (kalinlikDp > 0) g.setStroke(dp(c, kalinlikDp), kontur);
        return g;
    }

    public static GradientDrawable kartArkaPlan(Context c) {
        int kontur = koyuMu(c) ? Color.parseColor("#424242") : Color.parseColor("#E0E0E0");
        return yuvarlak(c, yuzey(c), kontur, 1, 16);
    }

    public static void dugmeStili(Button b, Context c, boolean birincilMi) {
        int fill = birincilMi ? birincil(c) : yuzey(c);
        int stroke = birincilMi ? fill : (koyuMu(c) ? Color.parseColor("#616161") : Color.parseColor("#BDBDBD"));
        GradientDrawable gd = yuvarlak(c, fill, stroke, birincilMi ? 0 : 1, 20);
        int ripple = koyuMu(c) ? Color.argb(70, 255, 255, 255) : Color.argb(45, 0, 0, 0);
        RippleDrawable rd = new RippleDrawable(ColorStateList.valueOf(ripple), gd, null);
        b.setBackground(rd);
        b.setElevation(dp(c, 2));
        b.setOutlineProvider(android.view.ViewOutlineProvider.BACKGROUND);
        b.setTextColor(birincilMi ? birincilMetin(c) : metin(c));
        b.setAllCaps(false);
        b.setTextSize(15);
        b.setPadding(dp(c, 16), dp(c, 12), dp(c, 16), dp(c, 12));
        b.setMinimumHeight(dp(c, 48));
    }

    public static void kucukDugmeStili(Button b, Context c, boolean birincilMi) {
        dugmeStili(b, c, birincilMi);
        b.setTextSize(13);
        b.setPadding(dp(c, 10), dp(c, 7), dp(c, 10), dp(c, 7));
        b.setMinimumHeight(dp(c, 38));
    }

    public static void alanStili(EditText e, Context c) {
        StateListDrawable sld = new StateListDrawable();
        sld.addState(new int[]{android.R.attr.state_focused}, yuvarlak(c, yuzey(c), birincil(c), 2));
        sld.addState(new int[]{}, yuvarlak(c, yuzey(c), koyuMu(c) ? Color.parseColor("#616161") : Color.parseColor("#BDBDBD"), 1));
        e.setBackground(sld);
        e.setTextColor(metin(c));
        e.setHintTextColor(ikincilMetin(c));
        e.setPadding(dp(c, 12), dp(c, 12), dp(c, 12), dp(c, 12));
        e.setTextSize(16);
    }

    public static void pencereyiBoy(Context c) {
        if (c instanceof Activity) {
            Activity a = (Activity) c;
            a.getWindow().setStatusBarColor(zemin(c));
            a.getWindow().setNavigationBarColor(zemin(c));
        }
    }

    public static void diyalogZemini(android.app.AlertDialog d, Context c) {
        try {
            if (d != null && d.getWindow() != null) {
                d.getWindow().setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(yuzey(c)));
            }
        } catch (Exception ignored) {
        }
    }

    public static void zeminVer(View v, Context c) {
        v.setBackgroundColor(zemin(c));
    }
}
