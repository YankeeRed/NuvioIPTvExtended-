#!/usr/bin/env bash
# Starts an Android TV emulator, installs the app and uses it with the remote as the steps file says.
# Steps: key NAME [times] | long NAME | text WORDS | wait SECONDS | shot NAME | sh COMMAND. Pictures go into the log.
set -u
apk=$1; steps=$2
image="system-images;android-34;android-tv;x86"
sdk="$ANDROID_HOME/cmdline-tools/latest/bin"
echo 'KERNEL=="kvm", GROUP="kvm", MODE="0666", OPTIONS+="static_node=kvm"' | sudo tee /etc/udev/rules.d/99-kvm.rules > /dev/null
sudo udevadm control --reload-rules; sudo udevadm trigger --name-match=kvm
yes | "$sdk/sdkmanager" --install emulator platform-tools "$image" > /dev/null || exit 1
export ANDROID_AVD_HOME="$HOME/.android/avd"; mkdir -p "$ANDROID_AVD_HOME"
echo no | "$sdk/avdmanager" create avd -n tv -k "$image" -d tv_1080p --force || exit 1
printf 'hw.keyboard=yes\nhw.dPad=yes\nhw.ramSize=3072\ndisk.dataPartition.size=6G\n' >> "$ANDROID_AVD_HOME/tv.avd/config.ini"
adb=$ANDROID_HOME/platform-tools/adb
# The TV only lets in a key it got while starting, so the key has to be there first.
mkdir -p "$HOME/.android"; [ -f "$HOME/.android/adbkey" ] || "$adb" keygen "$HOME/.android/adbkey"
"$adb" start-server
"$ANDROID_HOME/emulator/emulator" -avd tv -skip-adb-auth -no-window -no-audio -no-boot-anim -no-snapshot -gpu swiftshader_indirect -cores 4 > emulator.log 2>&1 &
timeout 240 "$adb" wait-for-device shell 'while [ "$(getprop sys.boot_completed)" != 1 ]; do sleep 2; done' || { "$adb" devices; tail -40 emulator.log; exit 1; }
"$adb" install -r -g "$apk" || exit 1
pkg=com.nuvio.livetv.mobile.debug
"$adb" logcat -c
"$adb" shell monkey -p $pkg -c android.intent.category.LEANBACK_LAUNCHER 1 || exit 1
while read -r what rest; do
  [ -z "${what:-}" ] && continue
  case $what in
    \#*) continue ;;
    key) set -- $rest; for _ in $(seq "${2:-1}"); do "$adb" shell input keyevent "KEYCODE_$1" < /dev/null; sleep 0.4; done ;;
    long) "$adb" shell input keyevent --longpress "KEYCODE_$rest" < /dev/null ;;
    text) "$adb" shell input text "$rest" < /dev/null ;;
    wait) sleep "$rest" ;;
    sh) "$adb" shell "$rest" < /dev/null ;;
    shot)
      "$adb" exec-out screencap -p < /dev/null > shot.png
      convert shot.png -resize 1280x -quality 72 shot.jpg || { python3 -m pip -q install pillow; python3 -c "from PIL import Image; i=Image.open('shot.png').convert('RGB'); i.resize((1280,720)).save('shot.jpg',quality=72)"; }
      echo "PICTURE $rest.jpg"; base64 -w 1000 shot.jpg; echo "PICTURE END" ;;
  esac
  echo "did: $what $rest"
done < "$steps"
"$adb" shell pidof $pkg || echo "THE APP IS GONE"
"$adb" logcat -d -b crash | tail -60
"$adb" emu kill || true
exit 0
