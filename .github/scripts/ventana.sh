#!/bin/bash
# Prueba de la ventana de Maps sobre el mapa (VentanaPrueba) en un emulador con ventanas libres encendidas.
# $1 = API, $2 = carpeta de salida
API=$1; OUT=$2; mkdir -p "$OUT"
P=com.stradaos.launcher.debug; A=$P/com.stradaos.launcher.VentanaPrueba; MAPS=com.google.android.apps.maps
[ "$API" = 29 ] && MAPS=com.android.settings   # el Maps viejo de esa imagen se cierra por memoria
espera() { adb wait-for-device; for i in $(seq 1 100); do [ "$(adb shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')" = "1" ] && break; sleep 3; done; sleep 12; }
foto() { sleep "${2:-1}"; adb exec-out screencap -p > "$OUT/$1.png"; echo "== $1"; {
  echo "== $1"; adb shell dumpsys activity activities | tr -d '\r' | grep -E "^ *(\* )?(Task|TaskRecord|Hist|Stack|RootTask).*|mode=|mBounds|ResumedActivity" | grep -iE "maps|stradaos|mode=freeform|ResumedActivity|settings" | head -24; } >> "$OUT/estado.txt"; }
toca() { L=$(adb logcat -d -s VENT:I | tr -d '\r' | grep "btn $1 " | tail -1); set -- $(echo "$L" | sed 's/.*btn //'); echo "toca $1 en $2,$3"; adb shell input tap "$2" "$3"; }
espera
adb shell settings put global enable_freeform_support 1
adb shell settings put global force_resizable_activities 1
adb shell settings put secure immersive_mode_confirmations confirmed
adb shell settings put system accelerometer_rotation 0; adb shell settings put system user_rotation "${ROT:-0}"
adb root; sleep 3; adb reboot; sleep 10; espera
adb root; sleep 4; adb wait-for-device
adb shell wm size 1280x720; adb shell wm density 200; sleep 3
adb install -r -g app-prueba.apk | tail -1
adb shell pm grant $MAPS android.permission.ACCESS_FINE_LOCATION 2>/dev/null
adb shell pm grant $MAPS android.permission.POST_NOTIFICATIONS 2>/dev/null
adb shell input keyevent 82; adb logcat -c
orden() { adb shell am broadcast -a com.stradaos.VENT --es a "$1" --ei n "${2:-0}" >/dev/null; }
hueco() { # dónde quedó Maps y dónde debía quedar
  R=$(adb shell dumpsys window windows | tr -d '\r' | grep -A40 "Window{.*$MAPS/" | grep -oE "(mFrame|frame|mBounds)=(Rect\()?\[?[0-9-]+, ?[0-9-]+[^ ]*( - [0-9-]+, [0-9-]+)?" | head -2 | tr '\n' ' ')
  Q=$(adb logcat -d -s VENT:I | tr -d '\r' | grep -oE " en \[.*" | tail -1)
  echo "$1 | Maps: $R | pedido:$Q" | tee -a "$OUT/resumen.txt"; }
paso() { foto "$1" "$2"; hueco "$1"; }
recorre() { # $1 = prefijo, $2 = 1 si Maps ya estaba abierta a pantalla completa
  adb shell am broadcast -a android.intent.action.CLOSE_SYSTEM_DIALOGS >/dev/null 2>&1
  foto "$1-00-antes" 8
  adb shell am broadcast -a com.stradaos.VENT --es a abrir --es p $MAPS >/dev/null; paso "$1-01-abierta" 16
  toca toque; paso "$1-02-toque" 3
  orden mover; paso "$1-03-derecha" 6
  toca toque; paso "$1-04-toque" 3
  orden ocultar 1; paso "$1-05-oculto" 6
  pestana "$1"; paso "$1-06-mostrar" 6
  orden mover; paso "$1-07-izquierda" 6
}
# Toca la pestañita de verdad: con la ventana pegada (10 dp) y con la distancia buena
pestana() {
  N=$(adb logcat -d -s VENT:I | grep -c ' mostrar'); toca tab; sleep 3; M=$(adb logcat -d -s VENT:I | grep -c ' mostrar')
  echo "$1 | pestañita a la distancia actual: $([ "$M" -gt "$N" ] && echo RESPONDE || echo 'NO responde')" | tee -a "$OUT/resumen.txt"; }
# Como en la Huawei: Maps, luego otra app, y otra vez Maps; al final Maps se pasa a pantalla completa y se vuelve a pedir
OTRA=com.android.settings; [ "$API" = 29 ] && OTRA=com.android.contacts
vuelve() {
  foto "vuelve-00-antes" 8
  adb shell am broadcast -a com.stradaos.VENT --es a abrir --es p $MAPS >/dev/null; paso "vuelve-01-maps" 12
  adb shell am broadcast -a com.stradaos.VENT --es a abrir --es p $OTRA >/dev/null; paso "vuelve-02-otra" 8
  adb shell am broadcast -a com.stradaos.VENT --es a abrir --es p $MAPS >/dev/null; paso "vuelve-03-maps" 8
  orden mover; paso "vuelve-04-mover" 6
  orden aire 10; orden ocultar 1; sleep 5; pestana "vuelve-pegada"; orden aire 34; orden ocultar 1; sleep 5; pestana "vuelve-buena"
  paso "vuelve-05-mostrar" 5
  adb shell am start --windowingMode 1 -n $(adb shell cmd package resolve-activity --brief -c android.intent.category.LAUNCHER $MAPS | tr -d '\r' | tail -1) >/dev/null 2>&1; foto "vuelve-06-completa" 5
  adb shell am start -n $A >/dev/null; sleep 4
  adb shell am broadcast -a com.stradaos.VENT --es a abrir --es p $MAPS >/dev/null; paso "vuelve-07-otra-vez" 8
  orden elegir; foto "vuelve-08-lista" 4
  adb shell input keyevent 4; paso "vuelve-09-atras" 5
}
adb shell am start -n $A >/dev/null; recorre normal
adb shell am force-stop $P; adb shell am force-stop $MAPS
adb shell am start -n $A >/dev/null; vuelve
adb shell am force-stop $P; adb shell am force-stop $MAPS
# Maps ya abierta a pantalla completa antes de pedir la ventana
adb shell monkey -p $MAPS -c android.intent.category.LAUNCHER 1 >/dev/null 2>&1; sleep 8
adb shell am start -n $A >/dev/null; recorre previa
adb logcat -d -s VENT:I | tr -d '\r' | grep -v ' btn ' > "$OUT/informe-normal.txt"
adb shell am force-stop $P; adb shell am force-stop $MAPS
# Igual, pero como pantalla de inicio (así está StradaOS en los radios)
adb shell pm enable $P/com.stradaos.launcher.VentanaInicio 2>&1 | tail -1
for pk in $(adb shell cmd package query-activities --brief -a android.intent.action.MAIN -c android.intent.category.HOME | tr -d '\r' | grep / | cut -d/ -f1 | sort -u); do
  case "$pk" in *$P*|*com.android.settings*) ;; *) adb shell pm disable-user --user 0 "$pk" >/dev/null 2>&1 ;; esac; done
adb shell cmd package set-home-activity --user 0 $P/com.stradaos.launcher.VentanaInicio 2>&1 | tail -1
[ "$API" -ge 29 ] && adb shell cmd role add-role-holder android.app.role.HOME $P 2>&1 | tail -1
adb shell pm disable $P/com.stradaos.launcher.Main 2>&1 | tail -1
adb logcat -c; adb shell input keyevent 3; sleep 4; adb shell input keyevent 3; recorre inicio
adb logcat -d -s VENT:I | tr -d '\r' | grep -v ' btn ' > "$OUT/informe-inicio.txt"
# El mapa del tema clásico (420×380 en el lienzo de 1024×600), dejando 22 libres por lado, en tres pantallas de radio
chica() { # nombre ancho alto dpi x,y,w,h
  adb shell am force-stop $MAPS; adb shell wm size $2x$3; adb shell wm density $4; sleep 6; adb shell input keyevent 3; sleep 5; adb logcat -c
  adb shell am broadcast -a com.stradaos.VENT --es a medida --es m "$5" --es p $MAPS >/dev/null; paso "chica-$1" 16; }
chica 1024x600 1024 600 160 350,86,376,336
chica 1280x720 1280 720 240 438,103,470,403
chica 800x480 800 480 160 273,69,294,265
adb logcat -d -b crash | tail -40 > "$OUT/cierres.txt"
exit 0
