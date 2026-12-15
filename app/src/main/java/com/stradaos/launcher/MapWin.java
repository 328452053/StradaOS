package com.stradaos.launcher;

import android.app.ActivityOptions;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Rect;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;

/**
 * Tema «Cristal»: abre una app de mapa (Waze, Google Maps u otra) en una ventana libre sobre el hueco del mapa.
 * Android 7+ (API 24). No usa métodos ocultos: agrega el modo de ventana al Bundle de ActivityOptions, que Android lee
 * igual; si la pantalla no lo soporta, lo ignora y la app se abre a pantalla completa.
 */
final class MapWin {
    private MapWin() { }

    /** Formas de pedir la ventana: la de Android, la de Huawei/Honor, la de Oppo/Realme/OnePlus y solo con el tamaño. */
    static final int FREE = 0, HUAWEI = 1, ZOOM = 2, BOUNDS = 3, FORMS = 4;

    static boolean possible() { return Build.VERSION.SDK_INT >= 24; }

    /** El fabricante declara ventanas libres. */
    static boolean feature(Context c) {
        try { return c.getPackageManager().hasSystemFeature("android.software.freeform_window_management"); }
        catch (Throwable e) { return false; }
    }

    /** Opción de desarrollador (1 encendida, 0 apagada, -1 no se pudo leer o nunca se tocó). */
    static int global(Context c, String key) {
        try { return Settings.Global.getInt(c.getContentResolver(), key, -1); }
        catch (Throwable e) { return -1; }
    }

    static boolean supported(Context c) {
        return possible() && (feature(c) || global(c, "enable_freeform_support") == 1);
    }

    /**
     * Android 10+ no mueve una ventana ya abierta cuando se vuelve a abrir la app con otro tamaño. Dos salidas:
     * DOUBLE la pasa un instante a pantalla completa y enseguida al hueco nuevo (no reinicia la app);
     * RESTART la vuelve a abrir desde cero en el hueco nuevo. SAME solo la vuelve a pedir (Android 7 a 9).
     */
    static final int SAME = 0, DOUBLE = 1, RESTART = 2, MOVES = 3;

    static String move(Context c, String pkg, Rect r, int form, int how) {
        if (how == SAME) return open(c, pkg, r, form);
        try {
            Intent i = c.getPackageManager().getLaunchIntentForPackage(pkg);
            if (i == null) return "no instalada";
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_NO_ANIMATION);
            if (how == RESTART) i.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TASK);
            else {
                Bundle b = ActivityOptions.makeBasic().toBundle();
                if (b == null) b = new Bundle();
                b.putInt(Build.VERSION.SDK_INT >= 28 ? "android.activity.windowingMode" : "android.activity.launchStackId", 1);
                c.startActivity(new Intent(i), b);
            }
            c.startActivity(i, options(form, r));
            return null;
        } catch (Throwable e) { return String.valueOf(e); }
    }

    static Bundle options(int form, Rect r) {
        ActivityOptions o = ActivityOptions.makeBasic();
        o.setLaunchBounds(r);
        Bundle b = o.toBundle();
        if (b == null) b = new Bundle();
        if (form == BOUNDS) return b;
        if (Build.VERSION.SDK_INT >= 28) b.putInt("android.activity.windowingMode", form == HUAWEI ? 102 : form == ZOOM ? 100 : 5);
        else b.putInt("android.activity.launchStackId", 2);   // Android 7 y 8: la pila de ventanas libres
        return b;
    }

    /** Abre la app en ese hueco de la pantalla, o la acomoda ahí si ya estaba abierta. Devuelve null o el error. */
    static String open(Context c, String pkg, Rect r, int form) {
        try {
            PackageManager pm = c.getPackageManager();
            Intent i = pm.getLaunchIntentForPackage(pkg);
            if (i == null) return "no instalada";
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_NO_ANIMATION);
            c.startActivity(i, options(form, r));
            return null;
        } catch (Throwable e) { return String.valueOf(e); }
    }
}
