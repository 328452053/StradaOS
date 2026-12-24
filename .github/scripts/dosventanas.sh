#!/bin/bash
# 2.57 (Halo): prueba técnica de dos apps a la vez (app/src/debug, DosVentanas) en un emulador con ventanas libres encendidas.
# Comprueba con dumpsys que cada ventana quede donde se pidió y que al esconderlas no quede ninguna a la vista; en Android 12+
# lo repite con las dos SIEMPRE encima, como en Samsung (encima/Encima.java). $1 = API, $2 = carpeta de salida
API=${1%%.*}; OUT=$2; mkdir -p "$OUT"
P=com.stradaos.launcher.debug; A=$P/com.stradaos.launcher.DosVentanas
espera() { adb wait-for-device; for i in $(seq 1 100); do [ "$(adb shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')" = "1" ] && break; sleep 3; done; sleep 12; }
foto() { adb exec-out screencap -p > "$OUT/$1.png"; }
espera
adb shell settings put global enable_freeform_support 1
adb shell settings put global force_resizable_activities 1
adb shell settings put global hide_error_dialogs 1   # «Pixel Launcher no responde» del emulador tapaba la prueba
adb shell settings put secure immersive_mode_confirmations confirmed
adb shell settings put system accelerometer_rotation 0; adb shell settings put system user_rotation 0
adb root; sleep 3; adb reboot; sleep 10; espera
adb root; sleep 4; adb wait-for-device
adb shell wm size ${TAM:-1280x720}; adb shell wm density ${DPI:-200}; sleep 3
adb install -r -g app-prueba.apk | tail -1
APPS=()
for a in com.google.android.apps.maps com.google.android.deskclock com.android.deskclock com.google.android.calendar com.android.calendar com.google.android.contacts com.android.contacts com.android.settings; do
  [ "$API" = 29 ] && [ $a = com.google.android.apps.maps ] && continue   # el Maps viejo de esa imagen se cierra por memoria
  adb shell cmd package resolve-activity --brief -c android.intent.category.LAUNCHER $a 2>/dev/null | grep -q "$a/" && APPS+=($a)
done
P1=${APPS[0]}; P2=${APPS[1]}; echo "apps: $P1 y $P2 (de ${APPS[*]})" | tee "$OUT/resumen.txt"
for a in $P1 $P2; do for q in ACCESS_FINE_LOCATION POST_NOTIFICATIONS READ_CALENDAR READ_CONTACTS; do adb shell pm grant $a android.permission.$q 2>/dev/null; done; done
adb shell input keyevent 82; adb logcat -c
adb logcat -v time -s DOSV:I StradaVentana:I ActivityManager:E AndroidRuntime:E > "$OUT/registro-completo.txt" &
RC=$!
o() { local a=$1; shift; adb shell am broadcast -a com.stradaos.DOS --es a $a "$@" >/dev/null; }
estado() { adb logcat -d -s DOSV:I | tr -d '\r' | grep "listo en" | tail -1 | sed 's/.*DOSV *([ 0-9]*): //'; }
TAMX() { adb shell wm size | tr -d '\r' | tail -1 | grep -oE '[0-9]+x' | tr -d x; }
marco() { adb shell dumpsys window windows | tr -d '\r' | grep -A60 "Window #.*$1/" | awk '/Window #/ && n++ {exit} {print}' > /tmp/w; local f=$(grep -oE "(mFrame|[^a-zA-Z]frame)=(Rect\()?\[?[0-9-]+, ?[0-9-]+[^ ]*( - [0-9-]+, [0-9-]+)?" /tmp/w | head -1 | sed 's/Rect(//; s/ - /,/' | grep -oE "[0-9-]+" | head -4 | tr '\n' ' '); local v=$(grep -oE "(isVisible|isOnScreen)=(true|false)" /tmp/w | tr '\n' ' '); echo "$f| $v"; }
listo() { for i in $(seq 1 25); do sleep 1; adb logcat -d -s DOSV:I | tr -d '\r' | sed -n "/$1/,\$p" | grep -q "listo en" && break; done; sleep 2; }
# $1 = nombre, $2 = cuáles deben verse (12, 1, 2, 0)
mira() {
  local e=$(estado) v=BIEN d=""
  for k in 1 2; do
    local a=$P1; [ $k = 2 ] && a=$P2
    local m=$(marco $a) q=$(echo "$e" | grep -oE "$k=a la vista \[[0-9-]+,[0-9-]+\]\[[0-9-]+,[0-9-]+\]" | sed 's/.*vista//' | grep -oE "[0-9-]+" | tr '\n' ' ')
    local r=$(python3 -c "
import sys
m,vis='$m'.split('|'); m=m.split(); q='$q'.split(); quiere='$k' in '$2'
if quiere:
    ok=len(q)==4 and len(m)==4 and all(abs(int(q[i])-int(m[i]))<=20 for i in range(3)) and (abs(int(q[3])-int(m[3]))<=20 or abs(int(m[3])-int(m[1])-220*${DPI:-200}/160)<=8) and 'isVisible=false' not in vis
else:
    ok='isVisible=true' not in vis or (len(m)==4 and int(m[0])>=600 and int(m[1])>=600 and int(m[2])>int('$(TAMX)')) or (len(m)==4 and int(m[0])<=0 and int(m[2])>=1200)   # sacada por la esquina o completa detrás
print('bien' if ok else 'mal')")
    [ $r = mal ] && v=FALLA; d="$d · app$k $r pedido[$q] está[$m]"
  done
  echo "$v | $1 (deben verse: $2)$d | $(echo "$e" | grep -oE 'listo en [0-9]+ ms|despejado=[0-9-]+' | tr '\n' ' ')" | tee -a "$OUT/resumen.txt"; foto "$1"
}
hace() { local n=$1 v=$2; shift 2; adb logcat -c; o "$@"; listo .; mira "$n" $v; }
tocar() { B=$(grep -oE "btn $1 [0-9]+ [0-9]+" "$OUT/registro-completo.txt" | tail -1); set -- $B; adb shell input tap $3 $4; }
vuelta() {   # $1 = prefijo
  hace $1-1-dos 12 sync
  # tocar StradaOS no debe esconder las ventanas; tocar dentro de cada app tampoco
  for i in 1 2 3; do tocar toque; sleep 1; done; sleep 2; mira $1-2-toques 12; echo "toques recibidos en $1: $(adb logcat -d -s DOSV:I | grep -c ": toque ") de 3" | tee -a "$OUT/resumen.txt"
  M=($(marco $P1)); adb shell input tap $(((M[0]+M[2])/2)) $(((M[1]+M[3])/2)); sleep 2; M=($(marco $P2)); adb shell input tap $(((M[0]+M[2])/2)) $(((M[1]+M[3])/2)); sleep 3; mira $1-3-toques-dentro 12
  hace $1-4-una-sobre-otra 12 orden
  hace $1-5-lado 12 orden
  hace $1-6-sin-1 2 ver --ei n 0
  hace $1-7-con-1 12 ver --ei n 0
  hace $1-8-sin-2 1 ver --ei n 1
  hace $1-9-con-2 12 ver --ei n 1
  hace $1-10-limpio 0 dos
  hace $1-11-las-dos 12 dos
  hace $1-12-cambio 12 lado
  adb logcat -c; o elegir --ei n 0; listo .; sleep 2; mira $1-13-lista 0; adb logcat -c; adb shell input keyevent 4; listo .; mira $1-14-cierra-lista 12
  hace $1-15-cambio 12 lado
  # otra app encima y volver
  adb shell am start -a android.settings.SOUND_SETTINGS >/dev/null; sleep 6; foto $1-16-otra-app; adb logcat -c; adb shell am start -n $A >/dev/null; listo .; mira $1-17-vuelve 12
}
adb shell am start -n $A >/dev/null; sleep 25; foto a0-inicio   # Android 14 vuelve a crear la pantalla mientras termina de arrancar
o app1 --es p $P1; o app2 --es p $P2; sleep 1
vuelta a
# cierran la 1 con su X: debe quedar la tapa y abrirse al tocarla
n=$(adb shell am stack list 2>/dev/null | tr -d '\r' | grep -B8 "$P1/" | grep -oE "(RootTask|Stack) id=[0-9]+" | tail -1 | grep -oE "[0-9]+")
M=($(marco $P1)); adb shell am stack remove ${n:-0} >/dev/null 2>&1; sleep 3; foto b1-cerrada
adb logcat -c; adb shell input tap $(((M[0]+M[2])/2)) $(((M[1]+M[3])/2)); listo .; mira b2-reabierta-con-la-tapa 12
hace b3-orden 12 orden; hace b4-orden 12 orden
# vertical
adb shell wm size ${TAMV:-720x1280}; sleep 12; adb logcat -c; o sync; listo .; mira v1-vertical 12; hace v2-vertical-sin-1 2 ver --ei n 0; hace v3-vertical-dos 12 ver --ei n 0
adb shell wm size ${TAM:-1280x720}; sleep 12; adb logcat -c; o sync; listo .; mira v4-horizontal 12
# como en Samsung
if [ "$API" -ge 31 ] && [ -f encima.jar ]; then
  adb push encima.jar /data/local/tmp/encima.jar >/dev/null
  for a in $P1 $P2; do adb shell "CLASSPATH=/data/local/tmp/encima.jar nohup app_process / Encima $a > /data/local/tmp/encima-$a.txt 2>&1 &" & done
  sleep 6; o flota --ei n 1; sleep 1
  echo "— las dos siempre encima (pantalla completa detrás)" | tee -a "$OUT/resumen.txt"; vuelta f
  o flota --ei n 2; sleep 1
  echo "— las dos siempre encima (por la esquina)" | tee -a "$OUT/resumen.txt"; vuelta g
  adb shell pkill -f Encima
fi
adb shell pidof $P >/dev/null || echo "CIERRE de StradaOS" | tee -a "$OUT/resumen.txt"
echo "BIEN: $(grep -c ^BIEN "$OUT/resumen.txt") · FALLA: $(grep -c ^FALLA "$OUT/resumen.txt")" | tee -a "$OUT/resumen.txt"
kill $RC
adb logcat -d -b crash | tr -d '\r' | head -60 > "$OUT/cierres.txt"
exit 0
