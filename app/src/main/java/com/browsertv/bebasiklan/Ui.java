package com.browsertv.bebasiklan;

import android.app.UiModeManager;
import android.content.Context;
import android.content.res.Configuration;
import android.content.pm.PackageManager;

/** Bantuan tampilan: membedakan TV dan HP supaya ukuran tombol pas di keduanya. */
public class Ui {

    public static boolean isTv(Context c) {
        try {
            UiModeManager m = (UiModeManager) c.getSystemService(Context.UI_MODE_SERVICE);
            if (m != null && m.getCurrentModeType() == Configuration.UI_MODE_TYPE_TELEVISION) return true;
        } catch (Exception ignored) {
        }
        PackageManager pm = c.getPackageManager();
        return pm.hasSystemFeature("android.software.leanback")
                && !pm.hasSystemFeature("android.hardware.touchscreen");
    }

    public static int dp(Context c, float v) {
        return Math.round(v * c.getResources().getDisplayMetrics().density);
    }

    /** Lebar layar dalam dp. */
    public static int widthDp(Context c) {
        android.util.DisplayMetrics m = c.getResources().getDisplayMetrics();
        return Math.round(m.widthPixels / m.density);
    }

    /** Jumlah kolom kotak sesuai lebar layar (HP tegak: 2, tablet: 3–4, TV: 4–5). */
    public static int columns(Context c, int minTileDp) {
        int n = widthDp(c) / minTileDp;
        return Math.max(2, Math.min(6, n));
    }
}
