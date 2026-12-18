#!/usr/bin/env bash
set -euo pipefail
echo 'Включите беспроводную отладку. Выберите «Связать устройство с помощью кода».'
read -rp 'IPv4:порт из окна сопряжения: ' pair
[[ $pair =~ ^([0-9.]+):[0-9]+$ ]] || exit 1
ip=${pair%:*}
adb pair "$pair"
read -rp 'Порт подключения на основном экране беспроводной отладки: ' port
[[ $port =~ ^[0-9]+$ ]] || exit 1
device=$ip:$port
adb connect "$device"
trap 'adb disconnect "$device"' EXIT
pkg=ru.tantsev.likepaper
perm=android.permission.WRITE_SECURE_SETTINGS
adb -s "$device" shell pm path "$pkg"
read -rp "Разрешить like-paper менять защищённые настройки на $device для Ч/Б? [да/нет] " answer
[[ $answer == да ]] || exit 1
adb -s "$device" shell pm grant "$pkg" "$perm"
adb -s "$device" shell dumpsys package "$pkg" | grep -F "$perm: granted=true"
echo 'Готово. Выключите беспроводную отладку и вернитесь в like-paper.'
