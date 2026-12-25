#!/bin/bash
# ¿Qué pieza del dibujo de Halo tumba el emulador de Android 14? $1 = tema, $2 = piezas apagadas, $3 = modo (inicio | galeria), $4 = salida
T=$1; S=$2; M=$3; OUT=$4; mkdir -p "$OUT"; P=com.stradaos.launcher.debug; ACT=$P/com.stradaos.launcher.Main
go() { timeout 20 adb shell am start -n $ACT --es prueba "'$1'" >/dev/null 2>&1; sleep "${2:-4}"; }
sleep 15; adb shell wm size 1024x600; adb shell wm density 160; sleep 4; adb install -r -g app-prueba.apk | tail -1
adb shell am start -n $ACT --es prueba saltar >/dev/null; sleep 12; go demo-mant 3; go tema-premium:$T 8; go halo-estres:$S 4
t0=$(date +%s); r="VIVO"
while [ $(( $(date +%s) - t0 )) -lt 1080 ]; do
  [ $M = galeria ] && { go ajustes:11 5; go pestana-temas:1:$T 5; } || sleep 10
  timeout 15 adb shell getprop sys.boot_completed 2>/dev/null | grep -q 1 || { sleep 5; timeout 15 adb shell getprop sys.boot_completed 2>/dev/null | grep -q 1 || { r="MURIO"; break; }; }
done
echo "$r a los $(( $(date +%s) - t0 )) s | tema=$T apagado=$S modo=$M | proceso del emulador: $(pgrep -fc qemu-system)" | tee "$OUT/r-$T-$S-$M.txt"
free -m | head -2 >> "$OUT/r-$T-$S-$M.txt"; sudo dmesg 2>/dev/null | grep -iE "killed process|segfault|out of memory" | tail -3 >> "$OUT/r-$T-$S-$M.txt"
exit 0
