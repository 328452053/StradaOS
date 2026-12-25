#!/bin/bash
# 2.57: el tema Halo en el emulador. Fotos del tema limpio (día, tarde y noche), con el mapa, con una y dos apps, en vertical y sus
# ajustes; y comprueba con dumpsys que cada app quede en su hueco. $1 = API, $2 = carpeta de salida
API=${1%%.*}; OUT=$2; mkdir -p "$OUT"
P=com.stradaos.launcher.debug; ACT=$P/com.stradaos.launcher.Main
espera() { adb wait-for-device; for i in $(seq 1 100); do [ "$(adb shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')" = "1" ] && break; sleep 3; done; sleep 12; }
foto() {
  timeout 20 adb shell screencap -p /data/local/tmp/s.png </dev/null && adb pull /data/local/tmp/s.png "$OUT/$1.png" >/dev/null 2>&1
  if [ "$API" -lt 18 ]; then   # en Android 4.2 «screencap» sale en negro: la captura del emulador
    rm -rf /tmp/e; mkdir -p /tmp/e; adb emu screenrecord screenshot /tmp/e >/dev/null 2>&1; sleep 1; f=$(ls -t /tmp/e/*.png 2>/dev/null | head -1); [ -n "$f" ] && cp "$f" "$OUT/$1.png"
  fi
  echo "foto $1"
}
casa() { adb shell am start -a android.intent.action.MAIN -c android.intent.category.HOME -n $ACT >/dev/null; sleep "${1:-4}"; }
go() { timeout 25 adb shell am start -n $ACT --es prueba "'$1'" >/dev/null; sleep "${2:-4}"; }
espera
if [ "$API" -ge 28 ]; then
  adb shell settings put global enable_freeform_support 1; adb shell settings put global force_resizable_activities 1; adb shell settings put global hide_error_dialogs 1
  adb shell settings put secure immersive_mode_confirmations confirmed
  adb root; sleep 3; adb reboot; sleep 10; espera; adb root; sleep 4; adb wait-for-device
fi
[ "$API" -ge 18 ] && { adb shell wm size ${TAM:-1024x600}; adb shell wm density ${DPI:-160}; sleep 4; }
G=""; [ "$API" -ge 23 ] && G=-g
adb install -r $G app-prueba.apk | tail -1
adb shell input keyevent 82; adb logcat -c
adb logcat -v time > "$OUT/logcat.txt" & RC=$!
( while true; do adb emu geo fix -75.5680 6.2442 1495 8 26 >/dev/null 2>&1; sleep 2; done ) & GEO=$!
APPS=()
if [ "$API" -ge 28 ]; then
  for a in com.google.android.apps.maps com.google.android.deskclock com.android.deskclock com.google.android.calendar com.android.calendar com.google.android.contacts com.android.settings; do
    [ "$API" = 29 ] && [ $a = com.google.android.apps.maps ] && continue
    adb shell cmd package resolve-activity --brief -c android.intent.category.LAUNCHER $a 2>/dev/null | grep -q "$a/" && APPS+=($a)
  done
fi
P1=${APPS[0]}; P2=${APPS[1]}; echo "apps: $P1 y $P2" | tee "$OUT/resumen.txt"
marco() { timeout 25 adb shell dumpsys window windows | tr -d '\r' | grep -A60 "Window #.*$1/" | awk '/Window #/ && n++ {exit} {print}' | grep -oE "(mFrame|[^a-zA-Z]frame)=(Rect\()?\[?[0-9-]+, ?[0-9-]+[^ ]*( - [0-9-]+, [0-9-]+)?" | head -1 | sed 's/Rect(//; s/ - /,/' | grep -oE "[0-9-]+" | head -4 | tr '\n' ' '; }
MINH=$((220*${DPI:-160}/160))
mira() {   # $1 nombre, $2 cuáles deben verse
  adb logcat -c; go halo:info 3
  local v=BIEN d=""
  for k in 1 2; do
    local a=$P1; [ $k = 2 ] && a=$P2
    local m=$(marco $a) q=$(adb logcat -d -s StradaHalo:I | tr -d '\r' | grep "estado .* $a " | tail -1 | grep -oE "\[[0-9-]+,[0-9-]+\]\[[0-9-]+,[0-9-]+\]" | grep -oE "[0-9-]+" | tr '\n' ' ')
    local r=$(python3 -c "
m='$m'.split(); q='$q'.split(); quiere='$k' in '$2'
cerca=len(m)==4 and len(q)==4 and all(abs(int(q[i])-int(m[i]))<=20 for i in (0,2)) and (all(abs(int(q[i])-int(m[i]))<=20 for i in (1,3)) or abs(int(m[3])-int(m[1])-$MINH)<=10)
ancho=${ANCHO:-1024}
fuera=len(m)<4 or int(m[0])>=ancho//2 and int(m[2])>ancho or int(m[0])<=0 and int(m[2])>=ancho
print('bien' if (cerca if quiere else fuera or not cerca) else 'mal')")
    [ "$r" = mal ] && v=FALLA; d="$d · app$k $r hueco[$q] está[$m]"
  done
  echo "$v | $1 (deben verse: $2)$d" | tee -a "$OUT/resumen.txt"
}
# escondidas: lo dice el registro («listo 1=no 2=no»), sin mandarle nada a StradaOS (cerraría Ajustes)
nada() { local l=$(grep "StradaHalo.*listo" "$OUT/logcat.txt" | tail -1); local v=FALLA; echo "$l" | grep -q "1=no 2=no" && v=BIEN; echo "$v | $1 (deben verse: 0) · ${l##*: }" | tee -a "$OUT/resumen.txt"; foto $1; }
adb shell am start -n $ACT --es prueba saltar >/dev/null; sleep 14
go idioma:es 6; go unidad:kmh 3; go tema:oscuro 4; go demo-aceite 3; go demo-mant 3; go pref:nav_app=internal 3
go tema-premium:halo 9; go inicio 3; go pista-demo:Night_Drive 3; go vel:88 4
go hora-demo:21:20 4; foto 01-limpio-noche
go hora-demo:17:45 6; go vel:119 4; foto 02-limpio-tarde
go tema:claro 8; go pista-demo:Night_Drive 2; go vel:119 4; foto 03-limpio-dia
go tema:oscuro 8; go hora-demo:21:20 5; go pista-demo:Night_Drive 2; go vel:64 3
go halo:rueda 3; foto 04-rueda
go halo:ver=0 8; go vel:64 3; foto 05-mapa
go halo:elegir=1 5; foto 06-elegir; go halo:cerrar 3
go tema:claro 8; go vel:64 3; foto 07-mapa-dia; go halo:elegir=0 5; foto 08-elegir-dia; go halo:cerrar 3; go tema:oscuro 8
if [ -n "$P2" ]; then
  go halo:b=$P2 9; go vel:72 2; mira 09-mapa-y-app 2; foto 09-mapa-y-app
  go halo:a=$P1 10; mira 10-dos-apps 12; foto 10-dos-apps
  go halo:orden 7; mira 11-una-sobre-otra 12; foto 11-una-sobre-otra; go halo:orden 7
  go halo:lado 7; mira 12-lado 12; foto 12-lado; go halo:lado 7
  go halo:ver=0 7; mira 13-sin-1 2; foto 13-sin-1; go halo:ver=0 7
  go halo:dos 6; nada 14-limpio
  go halo:dos 8; mira 15-dos 12
  go halo:elegir=0 5; nada 16-elegir-con-apps; go halo:cerrar 6; mira 17-cerrar 12
  go ajustes:2 6; nada 18-ajustes; casa 7; mira 19-inicio 12
  go tema:claro 10; go vel:72 3; mira 20-dia 12; foto 20-dia; go tema:oscuro 9
fi
go halo:info 2; go ajustes:11 7; foto 21-personalizacion; adb shell input swipe 500 500 500 60 600; sleep 2; foto 22-personalizacion-2; casa 5
if [ "$API" -ge 18 ]; then
  adb shell wm size ${TAMV:-600x1024}; sleep 14; go vel:72 3; foto 30-vertical; [ -n "$P2" ] && ANCHO=${TAMV%%x*} mira 30-vertical 12
  go halo:dos 7; go vel:72 3; foto 31-vertical-limpio
  go halo:ver=1 9; go vel:72 3; foto 32-vertical-una
  adb shell wm size ${TAM:-1024x600}; sleep 12
fi
if [ "$API" = 34 ]; then
  for t in 1280x720:240 1920x720:200 2000x1200:320 1024x768:160; do
    adb shell wm size ${t%%:*}; adb shell wm density ${t##*:}; sleep 14; go vel:72 3; foto 40-${t%%:*}-una; go halo:dos 7; go vel:72 3; foto 41-${t%%:*}-limpio; go halo:dos 9; foto 42-${t%%:*}-dos
  done
fi
kill $RC $GEO
grep -E "FATAL EXCEPTION|AndroidRuntime.*(Exception|Error|at com.strada)|Prueba «" "$OUT/logcat.txt" | grep -v "D/AndroidRuntime" | head -40 > "$OUT/cierres.txt"
grep -E "StradaHalo" "$OUT/logcat.txt" > "$OUT/halo.txt"; rm "$OUT/logcat.txt"
[ -s "$OUT/cierres.txt" ] && { echo "CIERRES:"; head -20 "$OUT/cierres.txt"; }
exit 0
