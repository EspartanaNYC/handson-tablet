#!/bin/bash
# Teste automático no celular virtual: instala, liga o HandsOn e confere as ações
# (apps abertos, voltar ao app, volume e rolagem com o dedo virtual).
# A câmera do celular virtual não tem mão de verdade: os gestos em si são testados
# com mãos simuladas (app/src/test). Aqui conferimos o que cada gesto faz no Android.
set -x
PKG=app.handson.celular
mkdir -p telas
adb logcat -c
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb shell pm grant $PKG android.permission.CAMERA
adb shell pm grant $PKG android.permission.POST_NOTIFICATIONS || true
adb shell am start -n $PKG/.MainActivity
sleep 10
adb exec-out screencap -p > telas/01_inicio.png
adb shell input swipe 540 1700 540 700 400; sleep 2
adb exec-out screencap -p > telas/02_gestos.png
adb shell input swipe 540 1700 540 300 400; sleep 2
adb shell input swipe 540 1700 540 300 400; sleep 2
adb exec-out screencap -p > telas/03_ajustes.png

# ativa o serviço de acessibilidade e liga
adb shell settings put secure enabled_accessibility_services $PKG/$PKG.HandsOnService
adb shell settings put secure accessibility_enabled 1
sleep 8
adb shell am start -n $PKG/.MainActivity --es teste ligar
sleep 12
adb exec-out screencap -p > telas/04_ligado.png

T() { adb shell am broadcast -a app.handson.celular.TESTE --es acao "$1"; }
foco() { adb shell dumpsys window | grep -E "mCurrentFocus" | head -1; }

# abre Configurações; "mão aberta" mostra os apps abertos
adb shell am start -a android.settings.SETTINGS; sleep 5
adb exec-out screencap -p > telas/05_config.png
echo "ANTES: $(foco)" > telas/apps.txt
T recentes; sleep 5
adb exec-out screencap -p > telas/06_apps_abertos.png
echo "APPS ABERTOS: $(foco)" >> telas/apps.txt
adb shell input keyevent KEYCODE_BACK; sleep 3
cat telas/apps.txt

# virar a tela: na lista de todos os apps / tela inicial, a passada rápida para o lado troca de página
adb shell input keyevent KEYCODE_HOME; sleep 4
adb exec-out screencap -p > telas/07_inicio_antes.png
T virar; sleep 3
adb exec-out screencap -p > telas/07_inicio_virou.png
T virar_dir; sleep 3
adb exec-out screencap -p > telas/07_inicio_virou_direita.png
echo "VIROU PARA A DIREITA: $(foco)" >> telas/apps.txt
adb shell input keyevent KEYCODE_HOME; sleep 2
adb shell am start -a android.settings.SETTINGS; sleep 4

# joia: abre o YouTube Music (no celular virtual ele não está instalado: abre a página da loja)
T joia; sleep 5
adb exec-out screencap -p > telas/07_joia.png
echo "JOIA: $(foco)" >> telas/apps.txt
T musica; sleep 1
adb shell am start -a android.settings.SETTINGS; sleep 4

# volume: o mindinho aumenta
vol() { adb logcat -d -s vol.Events | tr -d '\r' | grep "level_changed STREAM_MUSIC" | tail -1 | grep -o "STREAM_MUSIC [0-9]*"; }
V0=$(vol)
T volume; sleep 1; T volume; sleep 1
V_MEIO=$(vol)
T volume_menos; sleep 1
adb exec-out screencap -p > telas/08_volume.png
V1=$(vol)
echo "antes: $V0" > telas/volume.txt; echo "subiu: $V_MEIO" >> telas/volume.txt; echo "desceu: $V1" >> telas/volume.txt
cat telas/volume.txt
sleep 4

# rolagem: o dedo virtual arrasta a tela de Configurações para cima
adb exec-out screencap -p > telas/09_antes_de_rolar.png
T rolar; sleep 3
adb exec-out screencap -p > telas/10_depois_de_rolar.png

( echo "servico:"; adb shell dumpsys activity services $PKG | grep -E "isForeground|foregroundId" ) > telas/primeiro_plano.txt
adb logcat -d > telas/logcat.txt
grep -E "FATAL EXCEPTION|AndroidRuntime|HandsOn" telas/logcat.txt | head -300 > telas/resumo_log.txt
FALHA=0
if grep -q "FATAL EXCEPTION" telas/logcat.txt; then echo "O APP FECHOU SOZINHO (crash)"; FALHA=1; fi
grep "APPS ABERTOS" telas/apps.txt | grep -qi "settings" && { echo "A tela de apps abertos não apareceu"; FALHA=1; }
[ -n "$V_MEIO" ] && [ -n "$V1" ] && [ "$V_MEIO" != "$V1" ] || { echo "O volume não subiu e desceu"; FALHA=1; }
[ $FALHA = 0 ] && echo "Tudo certo"
exit $FALHA
