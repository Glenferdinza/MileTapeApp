# Rekam layar emulator jejak_test jadi lembar gambar. Pakai: rekam.sh detik "perintah adb shell" fps kolom
cd "$(dirname "$0")/.."; . tools/env.sh
adb shell "screenrecord --time-limit $1 --size 540x1140 /sdcard/v.mp4 & sleep 1; $2; wait"; adb pull /sdcard/v.mp4 build/shots/v.mp4 >/dev/null; adb shell rm /sdcard/v.mp4
ffmpeg -v error -y -i build/shots/v.mp4 -vf "fps=$3,scale=200:-1,tile=$4" -frames:v 1 build/shots/g.png
