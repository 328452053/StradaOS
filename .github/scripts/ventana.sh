#!/bin/bash
# Prueba de la ventana de Maps sobre el mapa (VentanaPrueba) en un emulador con ventanas libres encendidas.
# $1 = API, $2 = carpeta de salida
API=$1; OUT=$2; mkdir -p "$OUT"
P=com.stradaos.launcher.debug; A=$P/com.stradaos.launcher.VentanaPrueba; MAPS=com.google.android.apps.maps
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
recorre() { # $1 = prefijo
  foto "$1-0-antes" 4
  toca maps; foto "$1-1-abierta" 14
  toca toque; foto "$1-2-toque" 3
  toca mover; foto "$1-3-movida" 5
  toca toque; foto "$1-4-toque" 3
  toca ocultar; foto "$1-5-oculto" 5
  toca tab; foto "$1-6-mostrar" 5
  toca proteger; toca toque; foto "$1-7-sin-proteccion" 3
}
adb shell am start -n $A >/dev/null; recorre normal
adb logcat -d -s VENT:I | tr -d '\r' | grep -v ' btn ' > "$OUT/informe-normal.txt"
adb shell am force-stop $P; adb shell am force-stop $MAPS
# Igual, pero como pantalla de inicio (así está StradaOS en los radios)
adb shell pm enable $P/com.stradaos.launcher.VentanaInicio 2>&1 | tail -1
for pk in $(adb shell cmd package query-activities --brief -a android.intent.action.MAIN -c android.intent.category.HOME | tr -d '\r' | grep / | cut -d/ -f1 | sort -u); do
  case "$pk" in *$P*|*com.android.settings*) ;; *) adb shell pm disable-user --user 0 "$pk" >/dev/null 2>&1 ;; esac; done
adb shell cmd package set-home-activity $P/com.stradaos.launcher.VentanaInicio 2>&1 | tail -1
adb logcat -c; adb shell input keyevent 3; sleep 4; adb shell input keyevent 3; recorre inicio
adb logcat -d -s VENT:I | tr -d '\r' | grep -v ' btn ' > "$OUT/informe-inicio.txt"
adb logcat -d -b crash | tail -40 > "$OUT/cierres.txt"
exit 0
