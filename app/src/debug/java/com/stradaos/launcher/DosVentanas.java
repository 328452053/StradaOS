package com.stradaos.launcher;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.Point;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.SystemClock;
import android.provider.Settings;
import android.util.DisplayMetrics;
import android.util.Log;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.view.animation.DecelerateInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/**
 * Prueba técnica del tema Halo (solo StradaOS Prueba): dos apps a la vez, cada una en el marco de su tarjeta, con las medidas
 * del boceto aprobado (lienzo de 1024 x 600). No es el tema: el fondo y los botones son de mentira.
 *
 * Cómo se mueve todo: Android no deja animar la ventana de otra app ni esconder bien una sola. Por eso cada cambio es igual:
 * StradaOS se pone delante de las dos (hide), las tarjetas se mueven con su tapa (el ícono de la app) y se devuelven encima
 * solo las que deben verse (show). Si el usuario cierra una con su X, queda la tapa a la vista y al tocarla se abre otra vez.
 */
public class DosVentanas extends Activity {
    private static final String TAG = "DOSV";
    private static final int SDK = Build.VERSION.SDK_INT;
    private final Handler h = new Handler();
    private final StringBuilder log = new StringBuilder();
    private long t0;
    private FrameLayout root;
    private LinearLayout hud, bar, ask;
    private TextView msg, yes, no, tapBtn;
    private final FrameLayout[] card = new FrameLayout[2];
    private final ImageView[] icon = new ImageView[2];
    private final TextView[] name = new TextView[2], pull = new TextView[2];
    private float s = 1, W = 1024, H = 600, ox;   // lienzo → pantalla
    private boolean ver, low, flat;                   // low: pantalla de poca altura (un celular acostado); flat: no caben dos una sobre otra
    private boolean full;                             // la última vez se escondieron a pantalla completa

    private final String[] pkg = new String[2];
    private final boolean[] want = {false, false}, shown = {false, false};
    private final Rect[] hole = {new Rect(), new Rect()}, sent = {null, null};
    private boolean stack, swap, busy, again, started, top = true, listOpen;
    private int form, taps, hideTry;
    private int floats = -1;                          // -1 según la marca, 0 no, 1 sí, 2 por la esquina
    private MapSeen seen;
    private BroadcastReceiver remote;
    private Runnable afterSync;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        t0 = SystemClock.elapsedRealtime();
        // LAYOUT_IN_SCREEN: con una ventana abierta sale la barra de estado y, sin esto, Android 12+ encoge StradaOS 24 dp (y las
        // tarjetas se reacomodaban sin parar: la barra se va al esconder las ventanas y vuelve al mostrarlas)
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN);
        if (SDK >= 21) Entera.clara(getWindow());
        if (SDK >= 30) Entera.poner(getWindow());
        if (!MapWin.feature(this) && brand().matches(".*(huawei|honor).*")) form = MapWin.HUAWEI;
        root = new FrameLayout(this);
        root.setBackgroundDrawable(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[]{0xFF45658F, 0xFF142444, 0xFF050A17}));
        for (int i = 0; i < 2; i++) {
            final int k = i;
            card[k] = new FrameLayout(this);
            card[k].setBackgroundDrawable(glass(30, 0x33A0C0EA));
            LinearLayout c = new LinearLayout(this);
            c.setOrientation(LinearLayout.VERTICAL);
            c.setGravity(Gravity.CENTER);
            icon[k] = new ImageView(this);
            c.addView(icon[k]);
            name[k] = text("");
            c.addView(name[k]);
            card[k].addView(c, new FrameLayout.LayoutParams(-1, -1));
            card[k].setOnClickListener(new View.OnClickListener() { public void onClick(View v) {
                // se ve la tapa: la app no está encima (la cerraron con su X)
                if (busy) return;
                if (pkg[k] == null) { pick(k); return; }
                note("tocaron la tapa de " + ab(k) + ": se abre otra vez");
                shown[k] = false; sent[k] = null; want[k] = true; sync();
            } });
            root.addView(card[k]);
        }
        hud = new LinearLayout(this);
        msg = text("");
        hud.addView(msg);
        ask = new LinearLayout(this);
        yes = btn(ask, 0xFF1AA25B, new Runnable() { public void run() { answer(true); } });
        no = btn(ask, 0xFFC0392B, new Runnable() { public void run() { answer(false); } });
        hud.addView(ask);
        root.addView(hud);
        bar = new LinearLayout(this);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        pull[0] = btn(bar, 0x55A0C0EA, new Runnable() { public void run() { toggle(slot(0)); } });
        name(btn(bar, 0x55A0C0EA, new Runnable() { public void run() { pick(slot(0)); } }), "App 1", "elegir1");
        name(btn(bar, 0x55A0C0EA, new Runnable() { public void run() { both(); } }), "Las dos", "dos");
        name(btn(bar, 0x55A0C0EA, new Runnable() { public void run() { swap = !swap; note("cambiar de lado"); sync(); } }), "Lado", "lado");
        name(btn(bar, 0x55A0C0EA, new Runnable() { public void run() { stack = !stack; note("orden: " + (stack ? "una sobre otra" : "lado a lado")); sync(); } }), "Orden", "orden");
        tapBtn = btn(bar, 0xFFFF9A1F, new Runnable() { public void run() {
            taps++; tapBtn.setText("Toque " + taps); note("toque " + taps + estado()); again9();
        } });
        name(tapBtn, "Toque 0", "toque");
        name(btn(bar, 0x55A0C0EA, new Runnable() { public void run() { more(); } }), "Más", "mas");
        name(btn(bar, 0x55A0C0EA, new Runnable() { public void run() { pick(slot(1)); } }), "App 2", "elegir2");
        pull[1] = btn(bar, 0x55A0C0EA, new Runnable() { public void run() { toggle(slot(1)); } });
        pull[0].setTag("ver1"); pull[1].setTag("ver2");
        root.addView(bar);
        setContentView(root);
        root.addOnLayoutChangeListener(new View.OnLayoutChangeListener() {
            public void onLayoutChange(View v, int l, int t, int r, int bo, int ol, int ot, int or, int ob) {
                if (r - l != or - ol || bo - t != ob - ot) h.post(new Runnable() { public void run() { resized(); } });
            }
        });
        remote = new BroadcastReceiver() { public void onReceive(Context c, Intent i) { order(i); } };
        registerReceiver(remote, new IntentFilter("com.stradaos.DOS"));
        note(device());
        guide(0);
    }

    private final Point real = new Point();
    /** Solo se reacomoda si cambió la pantalla de verdad (se giró), no porque saliera una barra del sistema. */
    private void resized() {
        Point z = new Point();
        getWindowManager().getDefaultDisplay().getRealSize(z);
        if (z.equals(real) && W > 0 && laid) return;
        real.set(z.x, z.y);
        note("pantalla " + z.x + "×" + z.y + ", StradaOS " + root.getWidth() + "×" + root.getHeight());
        place(false);
        if (shown[0] || shown[1]) sync();
    }
    private boolean laid;

    // ── dónde va cada cosa: las zonas del boceto (Tandem.dc.html, zonas()) ──

    private int slot(int side) { return swap ? 1 - side : side; }
    private String ab(int k) { return k == 0 ? "app 1" : "app 2"; }

    /** Las dos tarjetas (0 y 1) y la zona de StradaOS (2), en unidades del lienzo. */
    private RectF[] zones() {
        RectF[] z = new RectF[3];
        int n = (want[0] ? 1 : 0) + (want[1] ? 1 : 0), l = slot(0), r = slot(1);
        float T = 12, B = H - 78, w = W - 24;
        if (ver) {
            float hh = (B - T) * (n == 2 ? 338f / 934 : 424f / 934);
            z[2] = box(12, T, w, n == 2 ? 232f / 934 * (B - T) : n == 1 ? 500f / 934 * (B - T) : B - T);
            z[l] = box(12, B - hh * (n == 2 ? 2 : 1) - (n == 2 ? 10 : 0), w, hh);
            z[r] = box(12, B - hh, w, hh);
        } else if (n == 2 && !stack) {
            float cw = (w - 12) / 2;
            float top = low ? 92 : 146;
            z[2] = box(12, T, w, low ? 72 : 126);
            z[l] = box(12, top, cw, B - top);
            z[r] = box(24 + cw, top, cw, B - top);
        } else if (n == 2) {
            float ch = (B - 22) / 2, cw = w - 380;
            z[2] = box(24 + cw, T, 368, B - T);
            z[l] = box(12, 12, cw, ch);
            z[r] = box(12, 22 + ch, cw, ch);
        } else if (n == 1) {
            boolean right = want[r];
            float cw = w - 380;
            z[2] = box(right ? 12 : 24 + cw, T, 368, B - T);
            z[0] = box(right ? 392 : 12, T, cw, B - T);
            z[1] = new RectF(z[0]);
        } else {
            float cw = (w - 12) / 2;
            z[2] = box(12, T, w, B - T);
            z[l] = box(12, 146, cw, B - 146);
            z[r] = box(24 + cw, 146, cw, B - 146);
        }
        return z;
    }
    private static RectF box(float x, float y, float w, float h) { return new RectF(x, y, x + w, y + h); }

    /** Acomoda las vistas y calcula el hueco de cada ventana. */
    private void place(boolean animate) {
        if (root.getWidth() <= 0 || real.x <= 0) return;
        laid = true;
        Rect sys = MapWin.bars(root);
        // la pantalla entera, sin la barra de navegación: no cambia cuando sale o se va la de estado
        int rw = real.x - sys.left - sys.right, rh = real.y - sys.bottom;
        ox = sys.left;
        float dens = getResources().getDisplayMetrics().density;
        ver = rh > rw;
        // como StradaOS: el lado corto manda y el otro se estira
        if (ver) { s = Math.min(rw / 600f, rh / 900f); } else { s = Math.min(rh / 600f, rw / 900f); }
        W = rw / s; H = rh / s;
        low = !ver && rh / dens < 440;
        flat = !ver && rh / dens < 560;
        if (flat && stack) { stack = false; note("una sobre otra no cabe: Android no deja ventanas de menos de 220 dp de alto"); }
        RectF[] z = zones();
        float barT = H - 66;
        put(bar, box(12, barT, W - 24, 56), false);
        boolean band = !ver && want[0] && want[1] && !stack;
        hud.setOrientation(band ? LinearLayout.HORIZONTAL : LinearLayout.VERTICAL);
        hud.setGravity(band ? Gravity.CENTER_VERTICAL : Gravity.TOP);
        put(hud, z[2], animate);
        LinearLayout.LayoutParams a = new LinearLayout.LayoutParams(band ? 0 : -1, band ? -1 : -2, band ? 1 : 0);
        msg.setLayoutParams(a);
        msg.setGravity(band ? Gravity.CENTER_VERTICAL : Gravity.TOP);
        size(msg, 21); int p = px(12); msg.setPadding(p, band ? 0 : p, p, band ? 0 : p);
        int bh = low && band ? 60 : 84;
        ask.setLayoutParams(new LinearLayout.LayoutParams(-2, px(bh)));
        for (int i = 0; i < 2; i++) {
            View v = ask.getChildAt(i);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(px(120), px(bh));
            lp.leftMargin = p; v.setLayoutParams(lp); size((TextView) v, 24);
        }
        for (int i = 0; i < bar.getChildCount(); i++) {
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -1, 1);
            lp.leftMargin = i == 0 ? 0 : px(6); bar.getChildAt(i).setLayoutParams(lp); size((TextView) bar.getChildAt(i), ver ? 13 : 17);
        }
        pull[0].setText(want[slot(0)] ? "Ocultar 1" : "Ver 1");
        pull[1].setText(want[slot(1)] ? "Ocultar 2" : "Ver 2");
        int[] o = new int[2];
        root.getLocationOnScreen(o);
        Point zs = new Point();
        getWindowManager().getDefaultDisplay().getRealSize(zs);
        float air = MapWin.AIR * dens / s;
        // lo que se toca cerca de las ventanas: la barra y los botones de la zona de StradaOS
        RectF touch = new RectF(z[2]);
        if (band) touch.bottom = z[2].centerY() + bh / 2f;
        for (int k = 0; k < 2; k++) {
            boolean v = want[k];
            RectF c = new RectF(z[k]);
            if (!v) c.offset(0, H - c.top + 60);
            put(card[k], c, animate);
            LinearLayout.LayoutParams il = new LinearLayout.LayoutParams(px(96), px(96));
            icon[k].setLayoutParams(il); size(name[k], 22);
            RectF w = new RectF(z[k].left + 6, z[k].top + 6, z[k].right - 6, z[k].bottom - 30);
            w.bottom = Math.min(w.bottom, barT - air);
            if (touch.right <= z[k].left + 1) w.left = Math.max(w.left, touch.right + air);
            else if (touch.left >= z[k].right - 1) w.right = Math.min(w.right, touch.left - air);
            else w.top = Math.max(w.top, touch.bottom + air);
            Rect r = new Rect(Math.round(o[0] + ox + w.left * s), Math.round(o[1] + w.top * s), Math.round(o[0] + ox + w.right * s), Math.round(o[1] + w.bottom * s));
            r.top = Math.max(r.top, sys.top);
            r.bottom = Math.min(r.bottom, zs.y - sys.bottom);
            if (zs.x >= zs.y) { r.left = Math.max(r.left, sys.left); r.right = Math.min(r.right, zs.x - sys.right); }
            hole[k] = r;
        }
        h.postDelayed(new Runnable() { public void run() { centers(); } }, 700);
    }

    private int px(float u) { return Math.round(u * s); }
    private void size(TextView v, float u) { v.setTextSize(TypedValue.COMPLEX_UNIT_PX, u * s); }

    private void put(View v, RectF r, boolean animate) {
        FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) v.getLayoutParams();
        int l = Math.round(r.left * s + ox), t = px(r.top), w = px(r.width()), hh = px(r.height());
        float dx = lp.leftMargin + v.getTranslationX() - l, dy = lp.topMargin + v.getTranslationY() - t;
        FrameLayout.LayoutParams n = new FrameLayout.LayoutParams(w, hh);
        n.leftMargin = l; n.topMargin = t; n.gravity = Gravity.LEFT | Gravity.TOP;
        v.setLayoutParams(n);
        v.animate().cancel();
        if (!animate) { v.setTranslationX(0); v.setTranslationY(0); return; }
        v.setTranslationX(dx); v.setTranslationY(dy);
        v.animate().translationX(0).translationY(0).setDuration(MOVE).setInterpolator(new DecelerateInterpolator(2)).start();
    }

    // ── las ventanas ──

    private static final int MOVE = 450;
    private long tSync;

    /** Lleva todo a como lo quiere el usuario: esconder, mover las tarjetas, devolver las que se ven. */
    private void sync() {
        if (busy) { again = true; return; }
        busy = true;
        tSync = SystemClock.elapsedRealtime();
        if (shown[0] || shown[1]) { hideTry = 0; hide(0); } else move();
    }

    private void done() {
        busy = false;
        note("listo en " + (SystemClock.elapsedRealtime() - tSync) + " ms" + estado());
        if (again) { again = false; sync(); return; }
        Runnable r = afterSync; afterSync = null;
        if (r != null) r.run();
    }

    private boolean floating() { return floats >= 0 ? floats > 0 : brand().matches(".*(samsung|xiaomi|redmi|poco|oppo|realme|oneplus|vivo|iqoo|huawei|honor|tecno|infinix|nubia|meizu).*"); }

    /** StradaOS delante de las dos. how: 0 a pantalla completa por su número, 1 pidiéndola otra vez, 2 por la esquina. */
    private void hide(final int how) {
        focus(true);
        MapWin.cover(this);
        String e = null;
        // Mismas reglas que Cristal: donde flotan siempre encima, pantalla completa detrás; Android 10 a 14 sin esa marca, la esquina
        int m = floats == 2 || (!floating() && SDK >= 29 && SDK < 35) ? 2 : floating() ? how : -1;
        full = m == 0 || m == 1;
        if (m >= 0) {
            for (int k = 0; k < 2; k++) if (pkg[k] != null && sent[k] != null) {
                String x = m == 2 ? MapWin.corner(this, pkg[k], form) : MapWin.full(this, pkg[k], m == 1);
                if (x != null) e = x;
            }
            MapWin.cover(this);
        }
        note("esconder (" + (m < 0 ? "StradaOS al frente" : m == 2 ? "esquina" : m == 1 ? "completa, otra forma" : "completa detrás") + ")" + (e == null ? "" : " ERROR " + e));
        h.postDelayed(new Runnable() { public void run() {
            boolean still = SDK >= 35 && seen != null && seen.seen >= 0 ? seen.seen == 0 : SDK >= 29 && !top;
            if (still && hideTry < 4) {
                hideTry++;
                note("siguen a la vista, intento " + (hideTry + 1));
                hide(hideTry == 3 ? 2 : hideTry % 2);
                return;
            }
            note((still ? "NO SE ESCONDIERON" : "escondidas") + " a los " + (SystemClock.elapsedRealtime() - tSync) + " ms");
            shown[0] = shown[1] = false;
            move();
        } }, hideTry == 0 ? 350 : 600);
    }

    private void move() {
        place(true);
        h.postDelayed(new Runnable() { public void run() { if (listOpen) done(); else show(0); } }, MOVE + 40);
    }

    /** De a una: si se abrieran a la vez no se sabría cuál número de ventana es de cuál app (MapWin.mark/learn). */
    private void show(final int side) {
        if (side > 1) { done(); return; }
        final int k = slot(side);
        if (!want[k] || pkg[k] == null || hole[k].width() <= 0) { show(side + 1); return; }
        if (!MapWin.possible()) { note("Android " + Build.VERSION.RELEASE + ": sin ventanas libres"); done(); return; }
        focus(false);
        final Rect r = new Rect(hole[k]);
        final String p = pkg[k];
        final boolean first = sent[k] == null;
        final int before = first ? MapWin.mark(this) : 0;
        String e = first ? MapWin.open(this, p, r, form) : MapWin.move(this, p, r, form);
        sent[k] = r;
        shown[k] = e == null;
        note((first ? "abrir " : "devolver ") + ab(k) + " " + p + " en " + r.toShortString() + (e == null ? "" : " ERROR " + e));
        // Android 12: el primer pedido la saca de pantalla completa y conserva el tamaño viejo; el segundo la pone en su hueco
        final boolean twice = !first && full && SDK < 34;
        if (twice) h.postDelayed(new Runnable() { public void run() { if (shown[k] && r.equals(sent[k])) MapWin.move(DosVentanas.this, p, r, form); } }, 120);
        h.postDelayed(new Runnable() { public void run() {
            if (first) {
                int l = MapWin.learn(DosVentanas.this, p, before);
                note(ab(k) + ": " + (l == 1 ? "ventana nueva " : l == 0 ? "ya estaba abierta " : "sin número ") + MapWin.tasks(DosVentanas.this, p) + (started ? "" : " · TAPÓ TODA LA PANTALLA"));
                if (l < 1 && !MapWin.known(DosVentanas.this, p)) toast("Cierra " + name[k].getText() + " en Recientes y ábrela otra vez desde aquí");
                if (MapWin.known(DosVentanas.this, p) && (SDK < 31 || !started)) MapWin.move(DosVentanas.this, p, r, form);
            }
            show(side + 1);
        } }, first ? 1500 : twice ? 260 : 160);
    }

    private void focus(boolean ours) {
        open = !ours;
        bars();
        if (ours) getWindow().clearFlags(WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE);
        else getWindow().addFlags(WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE);
    }

    /** Android 9: cada toque en StradaOS manda las ventanas detrás; se vuelven a traer. */
    private void again9() {
        if (SDK >= 29 || busy) return;
        h.postDelayed(new Runnable() { public void run() {
            for (int k = 0; k < 2; k++) if (shown[k]) MapWin.move(DosVentanas.this, pkg[k], sent[k], form);
        } }, 80);
    }

    private void toggle(int k) {
        if (!want[k] && pkg[k] == null) { pick(k); return; }
        want[k] = !want[k];
        note((want[k] ? "mostrar " : "ocultar ") + ab(k));
        sync();
    }

    private void both() {
        boolean v = !(want[0] || want[1]);
        want[0] = v && pkg[0] != null; want[1] = v && pkg[1] != null;
        note(v ? "mostrar las dos" : "ocultar las dos");
        sync();
    }

    private void set(int k, String p) {
        if (p == null) return;
        int o = 1 - k;
        if (p.equals(pkg[o])) { pkg[o] = pkg[k]; sent[o] = sent[k]; look(o); if (pkg[o] == null) want[o] = false; }   // se intercambian
        pkg[k] = p;
        sent[k] = null;
        want[k] = true;
        look(k);
    }

    private void look(int k) {
        PackageManager pm = getPackageManager();
        try {
            icon[k].setImageDrawable(pkg[k] == null ? null : pm.getApplicationIcon(pkg[k]));
            name[k].setText(pkg[k] == null ? "" : pm.getApplicationLabel(pm.getApplicationInfo(pkg[k], 0)));
        } catch (Throwable e) { note("ícono: " + e); }
    }

    // ── lista de apps, menú ──

    private Runnable picked;

    private void pick(final int k) {
        if (busy) return;
        listOpen = true;
        afterSync = new Runnable() { public void run() { list(k); } };
        note("elegir " + ab(k));
        if (shown[0] || shown[1]) sync(); else { afterSync = null; list(k); }
    }

    private void list(final int k) {
        Intent q = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        final PackageManager pm = getPackageManager();
        final List<ResolveInfo> l = new ArrayList<ResolveInfo>();
        for (ResolveInfo r : pm.queryIntentActivities(q, 0)) if (!r.activityInfo.packageName.equals(getPackageName())) l.add(r);
        Collections.sort(l, new Comparator<ResolveInfo>() { public int compare(ResolveInfo a, ResolveInfo b) {
            return String.valueOf(a.loadLabel(pm)).compareToIgnoreCase(String.valueOf(b.loadLabel(pm)));
        } });
        CharSequence[] n = new CharSequence[l.size()];
        for (int i = 0; i < n.length; i++) n[i] = l.get(i).loadLabel(pm);
        new AlertDialog.Builder(this).setTitle("¿Qué abrimos en la " + ab(k) + "?").setItems(n, new DialogInterface.OnClickListener() {
            public void onClick(DialogInterface d, int i) { listOpen = false; set(k, l.get(i).activityInfo.packageName); sync(); if (picked != null) picked.run(); }
        }).setOnCancelListener(new DialogInterface.OnCancelListener() {
            public void onCancel(DialogInterface d) { listOpen = false; note("lista cerrada sin elegir"); sync(); }
        }).show();
    }

    private static final String[] HF = {"automática", "StradaOS al frente", "completa detrás", "por la esquina"};

    private void more() {
        if (busy) return;
        listOpen = true;
        afterSync = new Runnable() { public void run() {
            final String[] f = {"Android", "Huawei", "Oppo/OnePlus", "solo tamaño"};
            new AlertDialog.Builder(DosVentanas.this).setTitle("Prueba dos apps").setItems(new CharSequence[]{"Enviar informe", "Empezar la guía otra vez",
                "Opciones de desarrollador", "Forma de abrir: " + f[form], "Forma de esconder: " + HF[floats + 1]}, new DialogInterface.OnClickListener() {
                public void onClick(DialogInterface d, int i) {
                    listOpen = false;
                    if (i == 0) share();
                    else if (i == 1) { guide(0); sync(); }
                    else if (i == 2) dev();
                    else if (i == 4) { floats = floats == 2 ? -1 : floats + 1; note("esconder: " + HF[floats + 1]); toast("Forma de esconder: " + HF[floats + 1]); sync(); }
                    else { form = (form + 1) % MapWin.FORMS; sent[0] = sent[1] = null; note("forma " + f[form]); toast("Forma de abrir: " + f[form]); sync(); }
                }
            }).setOnCancelListener(new DialogInterface.OnCancelListener() { public void onCancel(DialogInterface d) { listOpen = false; sync(); } }).show();
        } };
        if (shown[0] || shown[1]) sync(); else { Runnable r = afterSync; afterSync = null; r.run(); }
    }

    private void dev() {
        try { startActivity(new Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); }
        catch (Throwable e) { note("desarrollador: " + e); toast("Actívalas primero: Ajustes → Acerca de → toca 7 veces «Número de compilación»"); }
    }

    private void share() {
        Intent i = new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_SUBJECT, "Prueba de dos apps StradaOS").putExtra(Intent.EXTRA_TEXT, log.toString());
        try { startActivity(Intent.createChooser(i, "Enviar informe")); } catch (Throwable e) { note("enviar: " + e); }
    }

    // ── la guía: una acción, una pregunta de Sí o No ──

    private int step;
    private static final String[] Q = {
        "",   // 0: elegir
        "1 de 8 · ¿Se ven las dos apps, cada una dentro de su marco?",
        "2 de 8 · Toca algo dentro de cada app y luego 3 veces el botón naranja. ¿Todo respondió y las dos apps siguen ahí?",
        "3 de 8 · Una sobre otra. ¿Quedaron bien?",
        "4 de 8 · Se ocultó la app 1. ¿Quedó solo la app 2, más grande?",
        "5 de 8 · Volvió la app 1. ¿Están las dos en su marco?",
        "6 de 8 · Se ocultaron las dos. ¿No quedó ninguna app a la vista?",
        "7 de 8 · Volvieron, cambiadas de lado. ¿Están bien?",
        "8 de 8 · ¿El movimiento te gustó, sin parpadeos feos?",
        "" };

    private void guide(int n) {
        step = n;
        note("— guía, paso " + n);
        boolean end = n == Q.length - 1;
        yes.setText(n == 0 ? "Empezar" : end ? "Enviar" : "Sí");
        no.setText("No");
        no.setVisibility(n == 0 || end ? View.GONE : View.VISIBLE);
        msg.setText(n == 0 ? (MapWin.supported(this) ? "Dos apps a la vez. Cierra todas las apps en Recientes, elige con «App 1» y «App 2», y toca Empezar."
            : MapWin.possible() ? "Esta pantalla tiene apagadas las ventanas libres. Más → Opciones de desarrollador → «Habilitar ventanas de forma libre», reinicia y vuelve."
            : "Este Android (" + Build.VERSION.RELEASE + ") no puede abrir dos apps a la vez.") : end ? "Listo, gracias. Toca «Enviar» para mandar el informe." : Q[n]);
        if (n == 1) { stack = swap = false; want[0] = want[1] = true; }
        else if (n == 3) {
            if (flat) { note("RESPUESTA 3: no aplica, pantalla de poca altura"); guide(4); return; }
            stack = true;
        }
        else if (n == 4) { stack = false; want[slot(0)] = false; }
        else if (n == 5) want[slot(0)] = true;
        else if (n == 6) want[0] = want[1] = false;
        else if (n == 7) { want[0] = want[1] = true; swap = true; }
        else return;
        sync();
    }

    private void answer(boolean ok) {
        if (busy) return;
        if (step == 0) {
            if (pkg[0] == null) { pick(0); return; }
            if (pkg[1] == null) { pick(1); return; }
            guide(1);
        } else if (step == Q.length - 1) { listOpen = true; afterSync = new Runnable() { public void run() { listOpen = false; share(); } }; if (shown[0] || shown[1]) sync(); else { Runnable r = afterSync; afterSync = null; r.run(); } }
        else { note("RESPUESTA " + step + ": " + (ok ? "SÍ" : "NO") + estado() + "  «" + Q[step] + "»"); guide(step + 1); }
        again9();
    }

    /** Android 11+: que la barra de estado, al salir, se pinte encima y no empuje StradaOS hacia abajo (visto en Android 17). */
    @android.annotation.TargetApi(30)
    private static final class Entera {
        static void clara(android.view.Window w) {
            w.addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS);
            w.setStatusBarColor(0);
        }
        static void poner(android.view.Window w) {
            w.setDecorFitsSystemWindows(false);
            WindowManager.LayoutParams a = w.getAttributes();
            a.setFitInsetsTypes(0);
            a.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS;
            w.setAttributes(a);
        }
    }

    // ── informe y emulador ──

    private void order(Intent i) {
        String a = i.getStringExtra("a"), p = i.getStringExtra("p");
        int n = i.getIntExtra("n", 0);
        if ("app1".equals(a)) { set(0, p); look(0); }
        else if ("app2".equals(a)) { set(1, p); look(1); }
        else if ("sync".equals(a)) sync();
        else if ("guia".equals(a)) guide(n);
        else if ("ver".equals(a)) toggle(slot(n));
        else if ("dos".equals(a)) both();
        else if ("lado".equals(a)) { swap = !swap; sync(); }
        else if ("orden".equals(a)) { stack = !stack; sync(); }
        else if ("elegir".equals(a)) pick(n);
        else if ("flota".equals(a)) floats = n;
        else if ("forma".equals(a)) form = n;
        Log.i(TAG, "estado" + estado());
    }

    private String estado() {
        StringBuilder b = new StringBuilder(" |");
        for (int k = 0; k < 2; k++) b.append(' ').append(k + 1).append(shown[k] ? "=a la vista " : "=no ").append(shown[k] && sent[k] != null ? sent[k].toShortString() : "");
        return b.append(" ocupado=").append(busy).append(" arriba=").append(top).append(seen == null ? "" : " despejado=" + seen.seen).toString();
    }

    private void centers() {
        int[] a = new int[2];
        for (int i = 0; i < bar.getChildCount(); i++) {
            View v = bar.getChildAt(i);
            v.getLocationOnScreen(a);
            Log.i(TAG, "btn " + v.getTag() + " " + (a[0] + v.getWidth() / 2) + " " + (a[1] + v.getHeight() / 2));
        }
        yes.getLocationOnScreen(a);
        Log.i(TAG, "btn si " + (a[0] + yes.getWidth() / 2) + " " + (a[1] + yes.getHeight() / 2));
    }

    private static String brand() { return (Build.MANUFACTURER + " " + Build.BRAND).toLowerCase(Locale.US); }

    private String device() {
        DisplayMetrics m = getResources().getDisplayMetrics();
        return Build.MANUFACTURER + " " + Build.MODEL + " · Android " + Build.VERSION.RELEASE + " (API " + SDK + ") · " + m.widthPixels + "×" + m.heightPixels + " a " + m.densityDpi + " dpi"
            + "\nventanas libres del fabricante: " + MapWin.feature(this) + " · enable_freeform_support: " + MapWin.global(this, "enable_freeform_support")
            + " · force_resizable_activities: " + MapWin.global(this, "force_resizable_activities") + " · flotan: " + floating() + "\n" + Build.DISPLAY + "\nHalo, prueba técnica r4";
    }

    private void note(String t) {
        log.append(String.format(Locale.US, "%.1fs ", (SystemClock.elapsedRealtime() - t0) / 1000f)).append(t).append('\n');
        Log.i(TAG, t);
    }
    private void toast(String t) { Toast.makeText(this, t, Toast.LENGTH_LONG).show(); }

    private TextView text(String t) { TextView v = new TextView(this); v.setText(t); v.setTextColor(Color.WHITE); v.setGravity(Gravity.CENTER); return v; }
    private static void name(TextView v, String t, String tag) { v.setText(t); v.setTag(tag); }
    private GradientDrawable glass(float r, int c) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(c); g.setCornerRadius(r * getResources().getDisplayMetrics().density * 0.7f); g.setStroke(2, 0x88FFFFFF);
        return g;
    }
    private TextView btn(LinearLayout l, int color, final Runnable r) {
        TextView v = text("");
        v.setBackgroundDrawable(glass(22, color));
        v.setMaxLines(2);
        v.setOnClickListener(new View.OnClickListener() { public void onClick(View x) { r.run(); } });
        l.addView(v);
        return v;
    }

    /**
     * Con ventanas a la vista Android obliga a mostrar la barra de estado, y si StradaOS sigue pidiendo esconderla le quita esos
     * 24 dp (DecorView, «consume system bars»): mientras haya ventanas no se pide, y la barra se pinta encima sin mover nada.
     */
    private boolean open;
    private void bars() {
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LAYOUT_STABLE | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
            | (open ? 0 : View.SYSTEM_UI_FLAG_FULLSCREEN) | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
    }

    @Override protected void onStart() { super.onStart(); started = true; note("onStart"); }
    @Override protected void onStop() {
        super.onStop(); started = false; note("onStop" + estado());
        if (!busy) { shown[0] = shown[1] = false; focus(true); }   // se abrió otra cosa: al volver se devuelven
    }
    @Override protected void onResume() {
        super.onResume(); bars();
        if (!busy && !shown[0] && !shown[1] && (want[0] || want[1]) && !listOpen) h.postDelayed(new Runnable() { public void run() { if (!busy && started) sync(); } }, 400);
    }
    @Override public void onWindowFocusChanged(boolean f) {
        super.onWindowFocusChanged(f);
        if (f) bars();
        if (SDK >= 35 && seen == null) { seen = new MapSeen(this, new Runnable() { public void run() { Log.i(TAG, "despejado=" + seen.seen); } }); seen.start(root.getWindowToken(), h); }
    }
    @Override public void onTopResumedActivityChanged(boolean t) { top = t; note("al frente " + t); }
    @Override public void onConfigurationChanged(Configuration c) { super.onConfigurationChanged(c); }
    @Override protected void onDestroy() {
        super.onDestroy();
        if (seen != null) seen.stop();
        try { unregisterReceiver(remote); } catch (Throwable ignored) { }
    }
}
