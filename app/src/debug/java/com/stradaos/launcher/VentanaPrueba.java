package com.stradaos.launcher;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.pm.ResolveInfo;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.Rect;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.SystemClock;
import android.provider.Settings;
import android.util.DisplayMetrics;
import android.util.Log;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/**
 * Prueba rápida (solo StradaOS Prueba): mapa de StradaOS a pantalla completa, un panel que se mueve y se oculta, y Waze,
 * Google Maps u otra app en una ventana sobre el espacio libre. Anota qué hizo Android para enviarlo como informe.
 */
public class VentanaPrueba extends Activity {
    private final Handler h = new Handler();
    private final StringBuilder log = new StringBuilder();
    private FrameLayout root;
    private LinearLayout panel;
    private TextView status, tab, tapBtn, formBtn, guardBtn;
    private android.content.BroadcastReceiver remote;
    private View frame;
    private float d;
    private int side, form, taps, air = MapWin.AIR;          // side: 0 izquierda (o abajo), 1 derecha (o arriba)
    private boolean hidden, guard = true, stopped, open, focused;
    private String pkg, tip;
    private long t0, lastLaunch;
    private Rect hole = new Rect(), sent;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        t0 = SystemClock.elapsedRealtime();
        d = getResources().getDisplayMetrics().density;
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        if (!MapWin.feature(this) && (Build.MANUFACTURER + Build.BRAND).toLowerCase(Locale.US).matches(".*(huawei|honor).*")) form = MapWin.HUAWEI;
        root = new FrameLayout(this);
        root.setBackgroundColor(0xFF0B1320);
        try {
            LiveMapView m = new LiveMapView(this, d, 0);
            m.setPosition(10.4631, -73.2532, Float.NaN, 0);
            root.addView(m, new FrameLayout.LayoutParams(-1, -1));
        } catch (Throwable e) { note("mapa: " + e); }
        frame = new View(this);
        GradientDrawable fg = new GradientDrawable();
        fg.setStroke(Math.round(2 * d), 0x99FFFFFF, 8 * d, 6 * d);
        fg.setCornerRadius(18 * d);
        frame.setBackgroundDrawable(fg);
        root.addView(frame);

        panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable pg = new GradientDrawable();
        pg.setColor(0xE6141A28);
        pg.setCornerRadius(26 * d);
        pg.setStroke(Math.max(1, Math.round(d)), 0x55FFFFFF);
        panel.setBackgroundDrawable(pg);
        int p = dp(20);
        panel.setPadding(p, p, p, p);
        ScrollView sc = new ScrollView(this);
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        sc.addView(col);
        panel.addView(sc, new LinearLayout.LayoutParams(-1, -1));
        status = new TextView(this);
        status.setTextColor(Color.WHITE);
        status.setTextSize(13);
        status.setPadding(dp(4), 0, dp(4), dp(8));
        status.setLines(4);
        col.addView(status);
        btn(col, "waze", "Abrir Waze", 0xFF1C8FD8, new Runnable() { public void run() { openApp("com.waze"); } });
        btn(col, "maps", "Abrir Google Maps", 0xFF1AA25B, new Runnable() { public void run() { openApp("com.google.android.apps.maps"); } });
        btn(col, "otra", "Abrir otra app…", 0xFF3A4660, new Runnable() { public void run() { pick(); } });
        tapBtn = btn(col, "toque", "Botón de prueba: 0", 0xFFC0392B, new Runnable() { public void run() {
            taps++; tapBtn.setText("Botón de prueba: " + taps); note("toque " + taps); after();
        } });
        btn(col, "mover", "Mover el panel", 0xFF3A4660, new Runnable() { public void run() { side = 1 - side; note("mover → " + side); arrange(true); } });
        btn(col, "ocultar", "Ocultar el panel", 0xFF3A4660, new Runnable() { public void run() { hidden = true; note("ocultar"); arrange(true); } });
        formBtn = btn(col, "forma", "", 0xFF3A4660, new Runnable() { public void run() { form = (form + 1) % MapWin.FORMS; note("forma " + (form + 1)); texts(); } });
        guardBtn = btn(col, "proteger", "", 0xFF3A4660, new Runnable() { public void run() { guard = !guard; note("protección " + guard); flag(); texts(); after(); } });
        btn(col, "dev", "Opciones de desarrollador", 0xFF3A4660, new Runnable() { public void run() { dev(); } });
        btn(col, "informe", "Enviar informe", 0xFF7A4BD6, new Runnable() { public void run() { share(); } });
        root.addView(panel);

        tab = new TextView(this);
        tab.setText("›");
        tab.setTextColor(Color.WHITE);
        tab.setTextSize(26);
        tab.setGravity(Gravity.CENTER);
        GradientDrawable tg = new GradientDrawable();
        tg.setColor(0xE6141A28);
        tg.setCornerRadius(16 * d);
        tab.setBackgroundDrawable(tg);
        tab.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { hidden = false; note("mostrar"); arrange(true); } });
        root.addView(tab);
        setContentView(root);
        root.addOnLayoutChangeListener(new View.OnLayoutChangeListener() {
            public void onLayoutChange(View v, int l, int t, int r, int bo, int ol, int ot, int or, int ob) {
                if (r - l != or - ol || bo - t != ob - ot) h.post(new Runnable() { public void run() { arrange(open); } });
            }
        });
        // El emulador maneja la prueba con avisos: así puede mover el panel aunque la ventana lo tape
        remote = new android.content.BroadcastReceiver() { public void onReceive(android.content.Context c, Intent i) { order(i); } };
        registerReceiver(remote, new android.content.IntentFilter("com.stradaos.VENT"));
        note(device());
        texts();
    }

    private void order(Intent i) {
        String a = i.getStringExtra("a");
        int n = i.getIntExtra("n", 0);
        note("orden " + a + " " + n);
        if ("abrir".equals(a)) openApp(i.getStringExtra("p"));
        else if ("mover".equals(a)) { side = 1 - side; arrange(true); }
        else if ("ocultar".equals(a)) { hidden = n == 1; arrange(true); }
        else if ("elegir".equals(a)) pick();
        else if ("medida".equals(a)) {   // hueco del tamaño del mapa de otro tema («x,y,ancho,alto» en píxeles)
            String[] m = i.getStringExtra("m").split(",");
            int x = Integer.parseInt(m[0]), y = Integer.parseInt(m[1]);
            hole = new Rect(x, y, x + Integer.parseInt(m[2]), y + Integer.parseInt(m[3]));
            openApp(i.getStringExtra("p"));
        }
        else if ("aire".equals(a)) { air = n; arrange(true); }
        else if ("forma".equals(a)) { form = n; texts(); }
    }

    @Override protected void onDestroy() {
        super.onDestroy();
        try { unregisterReceiver(remote); } catch (Throwable ignored) { }
    }

    private int dp(float v) { return Math.round(v * d); }

    private TextView btn(LinearLayout col, final String id, String t, int color, final Runnable r) {
        final TextView v = new TextView(this);
        v.setText(t);
        v.setTextColor(Color.WHITE);
        v.setTextSize(15);
        v.setGravity(Gravity.CENTER);
        v.setMinHeight(dp(44));
        v.setPadding(dp(8), dp(4), dp(8), dp(4));
        v.setTag(id);
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(14 * d);
        v.setBackgroundDrawable(g);
        v.setOnClickListener(new View.OnClickListener() { public void onClick(View x) { r.run(); } });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.bottomMargin = dp(6);
        col.addView(v, lp);
        return v;
    }

    /**
     * Acomoda el panel y el hueco; con la ventana abierta, la manda al hueco nuevo. Se calcula sobre la pantalla entera y
     * descontando siempre las barras del sistema: así no cambia cuando la barra de estado sale o se va.
     */
    private void arrange(boolean move) {
        if (root.getWidth() <= 0 || root.getHeight() <= 0) return;
        int[] o = new int[2];
        root.getLocationOnScreen(o);
        android.graphics.Point z = new android.graphics.Point();
        getWindowManager().getDefaultDisplay().getRealSize(z);
        Rect b = MapWin.bars(root);
        int g = dp(10), A = dp(air), L = o[0], R = o[0] + root.getWidth(), T = Math.max(b.top, g), B = z.y - Math.max(b.bottom, g);
        if (z.x >= z.y) { L = Math.max(L, b.left); R = Math.min(R, z.x - b.right); }
        Rect pr, fr, tr;
        if (R - L >= B - T) {
            int pw = Math.max(dp(230), Math.round((R - L) * 0.32f)), tw = dp(30), m = (T + B) / 2, in = Math.max(g, A - dp(20));
            pr = side == 0 ? new Rect(L + g, T, L + g + pw, B) : new Rect(R - g - pw, T, R - g, B);
            tr = side == 0 ? new Rect(L, m - dp(44), L + tw, m + dp(44)) : new Rect(R - tw, m - dp(44), R, m + dp(44));
            fr = hidden ? new Rect(side == 0 ? tr.right + A : L + g, T, side == 0 ? R - g : tr.left - A, B)
                    : side == 0 ? new Rect(pr.right + in, T, R - g, B) : new Rect(L + g, T, pr.left - in, B);
        } else {
            int ph = Math.round((B - T) * 0.42f), th = dp(36), c = (L + R) / 2, in = Math.max(g, A - dp(20));
            pr = side == 0 ? new Rect(L + g, B - ph, R - g, B) : new Rect(L + g, T, R - g, T + ph);
            tr = side == 0 ? new Rect(c - dp(50), B - th, c + dp(50), B) : new Rect(c - dp(50), T, c + dp(50), T + th);
            fr = hidden ? new Rect(L + g, side == 0 ? T : tr.bottom + A, R - g, side == 0 ? tr.top - A : B)
                    : side == 0 ? new Rect(L + g, T, R - g, pr.top - in) : new Rect(L + g, pr.bottom + in, R - g, B);
        }
        hole = new Rect(fr);
        for (Rect x : new Rect[]{pr, fr, tr}) x.offset(-o[0], -o[1]);
        put(panel, pr); put(frame, fr); put(tab, tr);
        panel.setVisibility(hidden ? View.GONE : View.VISIBLE);
        tab.setVisibility(hidden ? View.VISIBLE : View.GONE);
        texts();
        if (move && open && pkg != null && !hole.equals(sent)) h.postDelayed(new Runnable() { public void run() { launch("acomodar"); } }, 60);
        h.postDelayed(new Runnable() { public void run() { centers(); } }, 300);
    }

    private void put(View v, Rect r) {
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(r.width(), r.height());
        lp.leftMargin = r.left; lp.topMargin = r.top; lp.gravity = Gravity.LEFT | Gravity.TOP;
        v.setLayoutParams(lp);
    }

    /** Para el emulador: dónde quedó cada botón. */
    private void centers() {
        int[] a = new int[2];
        LinearLayout col = (LinearLayout) ((ScrollView) panel.getChildAt(0)).getChildAt(0);
        for (int i = 0; i < col.getChildCount(); i++) {
            View v = col.getChildAt(i);
            if (v.getTag() == null) continue;
            v.getLocationOnScreen(a);
            Log.i("VENT", "btn " + v.getTag() + " " + (a[0] + v.getWidth() / 2) + " " + (a[1] + v.getHeight() / 2));
        }
        tab.getLocationOnScreen(a);
        Log.i("VENT", "btn tab " + (a[0] + tab.getWidth() / 2) + " " + (a[1] + tab.getHeight() / 2));
    }

    private void openApp(String p) {
        if (getPackageManager().getLaunchIntentForPackage(p) == null) {
            note(p + " no instalada");
            Toast.makeText(this, "Esa app no está instalada. Usa «Abrir otra app…»", Toast.LENGTH_LONG).show();
            return;
        }
        if (open && !p.equals(pkg)) MapWin.cover(this);
        pkg = p; tip = null;
        try {
            android.content.ComponentName cn = getPackageManager().getLaunchIntentForPackage(p).getComponent();
            android.content.pm.ActivityInfo ai = getPackageManager().getActivityInfo(cn, 0);
            note(cn.flattenToShortString() + " launchMode " + ai.launchMode + " v" + getPackageManager().getPackageInfo(p, 0).versionName);
        } catch (Throwable ignored) { }
        launch("abrir");
    }

    private void launch(String why) {
        if (!MapWin.possible()) { note("Android " + Build.VERSION.RELEASE + ": sin ventanas libres"); texts(); return; }
        final Rect r = new Rect(hole);
        boolean first = "abrir".equals(why);
        open = true; sent = r; lastLaunch = SystemClock.elapsedRealtime();
        flag();
        final int before = first ? MapWin.mark(this) : 0;
        final boolean had = MapWin.known(this, pkg);
        String e = first ? MapWin.open(this, pkg, r, form) : MapWin.move(this, pkg, r, form);
        note(why + " " + pkg + " forma " + (form + 1) + (had ? " tarea " + MapWin.from(this, pkg) : " sin número") + " en " + r.toShortString() + (e == null ? "" : " ERROR " + e));
        if (e != null) { open = false; flag(); }
        if (!first && !had) tip = "Esa app ya estaba abierta y Android no deja moverla. Ciérrala en Recientes y ábrela otra vez aquí.";
        if (first) {
            final String p = pkg;
            h.postDelayed(new Runnable() { public void run() {
                boolean fresh = MapWin.learn(VentanaPrueba.this, p, before);
                note("tarea: marca " + before + (fresh ? " → nueva " + MapWin.from(VentanaPrueba.this, p) : had ? " → la misma " + MapWin.from(VentanaPrueba.this, p) : " → no se supo")
                        + (MapWin.lastError == null ? "" : " " + MapWin.lastError));
                // El panel se movió mientras abría, o Android 9 a 11 la puso corrida
                if (p.equals(pkg) && open && MapWin.known(VentanaPrueba.this, p) && (!hole.equals(r) || Build.VERSION.SDK_INT < 31)) launch("acomodar");
            } }, 1500);
            h.postDelayed(new Runnable() { public void run() { check(2); } }, 2000);
            h.postDelayed(new Runnable() { public void run() { check(5); } }, 5000);
        }
        texts();
    }

    /** Si Android detuvo esta pantalla, la app la tapó entera: no hubo ventana. Con su número se intenta pasarla a la ventana. */
    private void check(int s) {
        note("a los " + s + " s: " + (stopped ? "PANTALLA COMPLETA (no hubo ventana)" : "StradaOS sigue visible debajo"));
        boolean k = MapWin.known(this, pkg);
        tip = !stopped ? null : k ? "Se abrió a pantalla completa. Prueba otra «Forma» o mira «Opciones de desarrollador»."
                : "Esa app ya estaba abierta. Ciérrala en Recientes y vuelve a tocar el botón.";
        if (stopped && k && s == 2) launch("rescatar");
        if (stopped && !k && s == 2) Toast.makeText(this, tip, Toast.LENGTH_LONG).show();   // se ve encima de la app
        texts();
    }

    /** StradaOS volvió al frente: el usuario cerró o minimizó la ventana. Se deja de moverla (antes se volvía a abrir sola). */
    private final Runnable closed = new Runnable() { public void run() {
        if (!open) return;
        long t = SystemClock.elapsedRealtime() - lastLaunch;
        if (t < 2500) { h.postDelayed(this, 2600 - t); return; }
        open = false; sent = null; tip = null; flag(); note("la ventana se cerró"); texts(); bars();
    } };

    /** Android 7 a 9: al tocar StradaOS, la ventana se va detrás; se vuelve a traer. En 10+ basta con no pedir el foco. */
    private void after() {
        if (open && guard && Build.VERSION.SDK_INT < 29) h.postDelayed(new Runnable() { public void run() { launch("traer al frente"); } }, 80);
    }

    /** Con la ventana abierta, StradaOS no pide el foco: tocar sus botones no manda la ventana detrás (Android 10+). */
    private void flag() {
        if (open && guard) getWindow().addFlags(WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE);
        else getWindow().clearFlags(WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE);
    }

    private void texts() {
        boolean ok = MapWin.supported(this);
        status.setText("Ventanas libres: " + (ok ? "sí" : MapWin.possible() ? "no declaradas (prueba igual)" : "este Android no puede")
                + (tip != null ? "\n" + tip : pkg == null ? "" : "\n" + last()));
        String[] f = {"Android", "Huawei", "Oppo/OnePlus", "solo tamaño"};
        formBtn.setText("Forma " + (form + 1) + ": " + f[form]);
        guardBtn.setText("Mantener al frente: " + (guard ? "sí" : "no"));
        tab.setText(side == 0 ? "›" : "‹");
    }

    private String last() {
        String s = log.toString().trim();
        return s.substring(s.lastIndexOf('\n') + 1);
    }

    private void pick() {
        Intent q = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        final List<ResolveInfo> l = new ArrayList<ResolveInfo>(getPackageManager().queryIntentActivities(q, 0));
        Collections.sort(l, new Comparator<ResolveInfo>() { public int compare(ResolveInfo a, ResolveInfo b) {
            return String.valueOf(a.loadLabel(getPackageManager())).compareToIgnoreCase(String.valueOf(b.loadLabel(getPackageManager())));
        } });
        CharSequence[] n = new CharSequence[l.size()];
        for (int i = 0; i < n.length; i++) n[i] = l.get(i).loadLabel(getPackageManager());
        // La ventana de Maps taparía la lista: se esconde mientras se elige y vuelve si no se elige nada
        final boolean back = open && pkg != null;
        if (back) { open = false; h.removeCallbacks(closed); flag(); MapWin.cover(this); note("lista: ventana escondida"); }
        new AlertDialog.Builder(this).setTitle("App para la ventana").setItems(n, new DialogInterface.OnClickListener() {
            public void onClick(DialogInterface x, int i) { openApp(l.get(i).activityInfo.packageName); }
        }).setOnCancelListener(new DialogInterface.OnCancelListener() {
            public void onCancel(DialogInterface x) { if (back) launch("volver"); }
        }).show();
    }

    private void dev() {
        open = false; flag();
        try { startActivity(new Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); }
        catch (Throwable e) { note("desarrollador: " + e); Toast.makeText(this, "Actívalas primero: Ajustes → Acerca de → toca 7 veces «Número de compilación»", Toast.LENGTH_LONG).show(); }
    }

    private void share() {
        open = false; flag();
        Intent i = new Intent(Intent.ACTION_SEND).setType("text/plain")
                .putExtra(Intent.EXTRA_SUBJECT, "Prueba de ventana StradaOS")
                .putExtra(Intent.EXTRA_TEXT, log.toString());
        try { startActivity(Intent.createChooser(i, "Enviar informe")); } catch (Throwable e) { note("enviar: " + e); }
    }

    private String device() {
        DisplayMetrics m = getResources().getDisplayMetrics();
        return Build.MANUFACTURER + " " + Build.MODEL + " · Android " + Build.VERSION.RELEASE + " (API " + Build.VERSION.SDK_INT + ") · "
                + m.widthPixels + "×" + m.heightPixels + " a " + m.densityDpi + " dpi"
                + "\nfreeform del fabricante: " + MapWin.feature(this)
                + " · enable_freeform_support: " + MapWin.global(this, "enable_freeform_support")
                + " · force_resizable_activities: " + MapWin.global(this, "force_resizable_activities")
                + "\n" + Build.DISPLAY;
    }

    private void note(String s) {
        log.append(String.format(Locale.US, "%.1fs ", (SystemClock.elapsedRealtime() - t0) / 1000f)).append(s).append('\n');
        Log.i("VENT", s);
    }

    private void bars() {
        root.setSystemUiVisibility(View.SYSTEM_UI_FLAG_LAYOUT_STABLE | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                | View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
    }

    @Override protected void onStart() { super.onStart(); stopped = false; note("onStart"); }
    @Override protected void onResume() { super.onResume(); note("onResume"); bars(); texts(); }
    @Override protected void onPause() { super.onPause(); note("onPause"); }
    @Override protected void onStop() { super.onStop(); stopped = true; note("onStop"); }
    @Override public void onWindowFocusChanged(boolean f) {
        super.onWindowFocusChanged(f);
        if (f != focused) { focused = f; note("foco " + f); }
        if (f) bars();
    }
    @Override public void onTopResumedActivityChanged(boolean top) {
        note("al frente " + top);
        h.removeCallbacks(closed);
        if (top && open) h.postDelayed(closed, 900);
    }
    @Override public void onConfigurationChanged(Configuration c) { super.onConfigurationChanged(c); d = getResources().getDisplayMetrics().density; }
}
