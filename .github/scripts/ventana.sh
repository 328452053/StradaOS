#!/bin/bash
# Waze/Maps en el lugar del mapa (MapWin, 2.53) dentro de StradaOS Prueba, en un emulador con ventanas libres encendidas:
# se abre, se acomoda al mover el panel de Cristal, se esconde con los diálogos y los Ajustes, vuelve, cambia con el botón
# redondo y se prueba en todos los temas. $1 = API, $2 = carpeta de salida
API=$1; OUT=$2; mkdir -p "$OUT"
P=com.stradaos.launcher.debug; A=$P/com.stradaos.launcher.Main; MAPS=com.google.android.apps.maps
[ "$API" = 29 ] && MAPS=com.android.settings   # el Maps viejo de esa imagen se cierra por memoria
espera() { adb wait-for-device; for i in $(seq 1 100); do [ "$(adb shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')" = "1" ] && break; sleep 3; done; sleep 12; }
foto() { sleep "${2:-1}"; adb exec-out screencap -p > "$OUT/$1.png"; echo "== $1"; }
go() { adb shell am start -n $A --es prueba "$1" >/dev/null; sleep "${2:-4}"; }
hook() { adb shell am start -n $A --es prueba "$1" >/dev/null; sleep "${2:-5}"; }
espera
adb shell settings put global enable_freeform_support 1
adb shell settings put global force_resizable_activities 1
adb shell settings put secure immersive_mode_confirmations confirmed
adb shell settings put system accelerometer_rotation 0; adb shell settings put system user_rotation 0
adb root; sleep 3; adb reboot; sleep 10; espera
adb root; sleep 4; adb wait-for-device
adb shell wm size ${TAM:-1280x720}; adb shell wm density ${DPI:-200}; sleep 3
adb install -r -g app-prueba.apk | tail -1
adb shell pm grant $MAPS android.permission.ACCESS_FINE_LOCATION 2>/dev/null
adb shell pm grant $MAPS android.permission.POST_NOTIFICATIONS 2>/dev/null
adb shell input keyevent 82; adb logcat -c
( while true; do adb emu geo fix -74.0836 4.6533 >/dev/null 2>&1; sleep 2; done ) &
GEO=$!
estado() { adb logcat -d -s StradaVentana:I | tr -d '\r' | grep 'estado ' | tail -1 | sed 's/.*estado //'; }
marco() { adb shell dumpsys window windows | tr -d '\r' | grep -A40 "Window{.*$MAPS/" | grep -oE "(mFrame|frame)=(Rect\()?\[?[0-9-]+, ?[0-9-]+[^ ]*( - [0-9-]+, [0-9-]+)?" | head -1; }
arriba() { adb shell dumpsys activity activities | tr -d '\r' | grep -E "ResumedActivity" | head -1 | grep -oE "[a-z.]+/[A-Za-z.]+" | head -1; }
paso() { hook ventana:info 3; foto "$1" 1; echo "$1 | $(estado) | app: $(marco) | arriba: $(arriba)" | tee -a "$OUT/resumen.txt"; }
vivo() { adb shell pidof $P >/dev/null || echo "CIERRE en $1" | tee -a "$OUT/resumen.txt"; }
boton() { B=$(estado | grep -oE "boton=[0-9]+,[0-9]+" | cut -d= -f2); adb shell input tap ${B%,*} ${B#*,}; sleep "${1:-6}"; }
go saltar 20; go idioma:es 5; go tema:oscuro 5
go tema-premium:cristal 10; go inicio 8; go pista-demo:Noches_de_carretera 4
foto c00-antes 1
go ventana:app=$MAPS 16; paso c01-abierta
go cristal:ocultar+ 5; paso c02-panel-oculto
go cristal:der+ 5; paso c03-panel-derecha
go cristal:izq+ 5; paso c04-panel-izquierda
hook ventana:info 3; boton 5; paso c05-boton-a-nuestro-mapa
hook ventana:info 3; boton 7; paso c06-boton-a-la-app
go ventana:elegir 4; foto c07-elegir 1; echo "c07 | $(estado)" >> "$OUT/resumen.txt"; adb shell input keyevent 4; sleep 4; paso c08-elegir-atras
go ajustes:8 5; foto c09-ajustes 1; go inicio 4; paso c10-vuelve-de-ajustes
go cajon 4; foto c11-cajon 1; go inicio 4; paso c12-vuelve-del-cajon
adb shell am start -a android.settings.SOUND_SETTINGS >/dev/null; sleep 6; adb shell am start -n $A >/dev/null; sleep 6; paso c13-vuelve-de-otra-app
go ventana:boton=0.5,0.9 4; paso c14-boton-movido
go tema:claro 7; paso c15-claro; go tema:oscuro 6
vivo cristal
for t in tema-gratis:1 tema-premium:aurora tema-premium:cobalto tema-premium:faro tema-premium:carbono tema-premium:cards tema-premium:cockpit tema-premium:mirage; do
  n=$(echo $t | sed 's/tema-gratis:1/clasico/; s/tema-premium://')
  go $t 10; paso t-$n; hook ventana:cambiar 5; paso t-$n-mapa; hook ventana:cambiar 6; vivo $n
done
go tema-gratis:1 8; go pref:map_win_size=map 7; paso t-clasico-solo-mapa; go pref:map_win_size= 5
# se abre sola al volver a encender StradaOS
adb shell am force-stop $P; sleep 2; adb shell am start -n $A >/dev/null; sleep 16; paso z1-al-abrir
adb shell am force-stop $P; adb shell am force-stop $MAPS; adb shell am start -n $A >/dev/null; sleep 20; paso z2-al-abrir-sin-la-app
go ventana:app= 5; paso z3-sin-app
kill $GEO
adb logcat -d -s StradaVentana:I | tr -d '\r' > "$OUT/registro.txt"
adb logcat -d -v brief | grep -E "AndroidRuntime|FATAL" | head -40 > "$OUT/cierres.txt"
cat "$OUT/cierres.txt"
exit 0
