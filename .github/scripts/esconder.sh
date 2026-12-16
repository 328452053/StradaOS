#!/bin/bash
# TEMPORAL: qué forma de esconder la ventana de Maps funciona cuando flota siempre encima. $1 = API, $2 = salida
API=$1; OUT=$2; mkdir -p "$OUT"
P=com.stradaos.launcher.debug; A=$P/com.stradaos.launcher.Main; MAPS=com.google.android.apps.maps
espera() { adb wait-for-device; for i in $(seq 1 100); do [ "$(adb shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')" = "1" ] && break; sleep 3; done; sleep 12; }
go() { adb shell am start -n $A --es prueba "$1" >/dev/null; sleep "${2:-4}"; }
foto() { adb exec-out screencap -p > "$OUT/$1.png"; }
espera
adb shell settings put global enable_freeform_support 1; adb shell settings put global force_resizable_activities 1
adb shell settings put secure immersive_mode_confirmations confirmed
adb shell settings put system accelerometer_rotation 0; adb shell settings put system user_rotation 0
adb root; sleep 3; adb reboot; sleep 10; espera; adb root; sleep 4; adb wait-for-device
adb shell getprop ro.build.version.sdk > "$OUT/version.txt"; adb shell getprop ro.build.version.release >> "$OUT/version.txt"
adb shell wm size 1280x720; adb shell wm density 200; sleep 3
adb install -r -g app-prueba.apk | tail -1
for p in ACCESS_FINE_LOCATION POST_NOTIFICATIONS; do adb shell pm grant $MAPS android.permission.$p 2>/dev/null; done
adb shell input keyevent 82
tareas() { adb shell dumpsys activity activities | tr -d '\r' | grep -E "^ +\* Task\{|mLastNonFullscreenBounds" | grep -E "maps|stradaos" | grep -oE "#[0-9]+|A=[0-9a-zA-Z:.]+|visible=[a-z]+|mode=[a-z-]+" | tr '\n' ' ' | sed 's/#/\n   #/g'; }
marco() { adb shell dumpsys window windows | tr -d '\r' | grep -A40 "Window{.*$MAPS/" | grep -oE "(mFrame|frame)=(Rect\()?\[?[0-9-]+, ?[0-9-]+[^ ]*( - [0-9-]+, [0-9-]+)?" | head -1; }
di() { echo "$1 | $(marco) $(tareas)" | tee -a "$OUT/resumen.txt"; }
go saltar 15; go idioma:es 4; go tema:oscuro 4; go tema-premium:cristal 8; go inicio 6; go ventana:flota=0 2
adb push encima.jar /data/local/tmp/encima.jar >/dev/null
adb shell "CLASSPATH=/data/local/tmp/encima.jar nohup app_process / Encima $MAPS > /data/local/tmp/encima.txt 2>&1 &" &
go ventana:app=$MAPS 14; di "abierta"; foto 00-abierta
boton() { go ventana:info 3; B=$(adb logcat -d -s StradaVentana:I | tr -d '\r' | grep 'estado ' | tail -1 | grep -oE "boton=[0-9]+,[0-9]+" | cut -d= -f2); adb shell input tap ${B%,*} ${B#*,}; sleep "${1:-6}"; }
n=0
for m in mf0 mf150 mf400 mc400 sf0 sf150 sf400 sn400 mf0,400 mo0; do
  n=$((n+1))
  adb shell screenrecord --time-limit 8 /data/local/tmp/v.mp4 & V=$!
  sleep 1; adb shell am start -n $A --es prueba ventana:probar=$m >/dev/null; sleep 1; wait $V
  adb pull /data/local/tmp/v.mp4 "$OUT/$n-$m.mp4" >/dev/null 2>&1
  di "$m escondida"; foto $n-$m-1
  boton 6; di "$m, de vuelta"; foto $n-$m-2
  adb shell pidof $P >/dev/null || { echo CIERRE | tee -a "$OUT/resumen.txt"; go inicio 8; }
done
adb shell cat /data/local/tmp/encima.txt | tr -d '\r' > "$OUT/encima.txt"
adb logcat -d -s StradaVentana:I | tr -d '\r' > "$OUT/registro.txt"
exit 0
