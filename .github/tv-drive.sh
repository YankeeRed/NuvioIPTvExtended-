#!/usr/bin/env bash
# Starts an Android TV emulator, installs the app and uses it with the remote as the steps file says.
# Steps: key NAME [times] | long NAME | text WORDS | wait SECONDS | shot NAME | see | tap WORDS ON SCREEN | sh COMMAND | do FILE. Pictures go into the log.
set -u
apk=$1
# TV_SETUP: a name for the pictures, the Android version and how the emulator draws.
read -r name api gpu <<< "${TV_SETUP:-a 34 -gpu swiftshader_indirect}"
steps=.github/tv-steps-$name.txt
[ -n "${TV_ONLY:-}" ] && [[ "$TV_ONLY" != *"$name"* ]] && exit 0
# How smooth it is, and the update, take an app built as a release, so they have their own runs.
[[ "$name" == [fghik] ]] && [ -z "${TV_ONLY:-}" ] && exit 0
image="system-images;android-$api;android-tv;x86"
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
"$ANDROID_HOME/emulator/emulator" -avd tv -skip-adb-auth -no-window -no-audio -no-boot-anim -no-snapshot $gpu -cores 4 > emulator.log 2>&1 &
# Newer versions drop the connection now and then, and it has to be made again.
alive() {
  for _ in 1 2 3 4 5 6; do
    [ "$(timeout 20 "$adb" get-state 2> /dev/null)" = device ] && return 0
    "$adb" reconnect offline > /dev/null 2>&1; sleep 5
    [ "$(timeout 20 "$adb" get-state 2> /dev/null)" = device ] && return 0
    "$adb" kill-server; "$adb" start-server > /dev/null 2>&1; sleep 10
  done
  return 1
}
booted() { [ "$(timeout 20 "$adb" shell getprop sys.boot_completed < /dev/null 2> /dev/null | tr -d '\r')" = 1 ]; }
for _ in $(seq 60); do booted && sleep 10 && booted && break; alive; sleep 5; done
booted || { "$adb" devices; tail -40 emulator.log; exit 1; }
"$adb" install -r -g "$apk" || { alive; sleep 15; "$adb" install -r -g "$apk"; } || exit 1
pkg=$("$adb" shell pm list packages com.nuvio | head -n 1 | tr -d '\r' | cut -d: -f2)
python3 -m pip -q install pillow
"$adb" logcat -c
# Newer versions crash the emulator while it draws the app, and the update needs none of its pages.
[[ "$name" == [hi] ]] || "$adb" shell monkey -p $pkg -c android.intent.category.LEANBACK_LAUNCHER 1 || exit 1
# The tool that reads the screen fails now and then; what it read before would be misleading.
look() {
  for _ in 1 2 3; do
    rm -f ui.xml; "$adb" shell 'rm -f /sdcard/ui.xml; uiautomator dump /sdcard/ui.xml' < /dev/null > /dev/null 2>&1
    "$adb" pull /sdcard/ui.xml ui.xml > /dev/null 2>&1 && return
  done
  echo '<none/>' > ui.xml; echo "COULD NOT READ THE SCREEN"
}
run_steps() {
while read -r what rest; do
  alive || { echo "THE EMULATOR IS GONE"; tail -40 emulator.log; exit 1; }
  [ -z "${what:-}" ] && continue
  case $what in
    \#*) continue ;;
    key) set -- $rest; for _ in $(seq "${2:-1}"); do "$adb" shell input keyevent "KEYCODE_$1" < /dev/null; sleep 0.4; done ;;
    # Like key, and says where the remote is after each.
    trace) for k in $rest; do "$adb" shell input keyevent "KEYCODE_$k" < /dev/null; sleep 0.6; look; echo "$k"; python3 .github/tv-find.py ui.xml --focused; done ;;
    long) "$adb" shell input keyevent --longpress "KEYCODE_$rest" < /dev/null ;;
    text) "$adb" shell input text "$rest" < /dev/null ;;
    # carry WORDS: walks with the arrows onto a list's handle, moves the row two down and puts it down.
    carry) found=""
      for round in $(seq 14); do
        for k in DPAD_DOWN DPAD_RIGHT DPAD_RIGHT DPAD_RIGHT; do
          "$adb" shell input keyevent "KEYCODE_$k" < /dev/null; sleep 0.4; look
          python3 .github/tv-find.py ui.xml --focused | grep -qi "$rest" && { found=1; break 2; }
        done
      done
      if [ -z "$found" ]; then echo "NOT ON SCREEN: a handle the remote gets to ($rest)"; else
        echo "CARRY before"; python3 .github/tv-find.py ui.xml
        for k in DPAD_CENTER DPAD_DOWN DPAD_DOWN DPAD_CENTER; do "$adb" shell input keyevent "KEYCODE_$k" < /dev/null; sleep 0.9; done
        sleep 1; look; echo "CARRY after"; python3 .github/tv-find.py ui.xml; python3 .github/tv-find.py ui.xml --focused
      fi ;;
    spots) look; python3 .github/tv-find.py ui.xml --spots ;;
    see) look; python3 .github/tv-find.py ui.xml || true ;;
    tap)
      # Further down the page? Scroll and look again.
      for try in 1 2 3 4 5; do
        look
        if at=$(python3 .github/tv-find.py ui.xml $rest); then "$adb" shell input tap $at < /dev/null; break; fi
        [ $try = 5 ] && { echo "NOT ON SCREEN: $rest"; python3 .github/tv-find.py ui.xml || true; break; }
        "$adb" shell input swipe 1100 850 1100 350 400 < /dev/null; sleep 1
      done ;;
    # prof NAME KEYS: how smooth the keys go, and what the main thread does meanwhile.
    prof) set -- $rest; part=$1; shift
      "$adb" shell dumpsys gfxinfo $pkg reset < /dev/null > /dev/null
      "$adb" shell "input keyevent $(printf 'KEYCODE_%s ' "$@")" < /dev/null; sleep 2
      echo "SMOOTH $part"; "$adb" shell dumpsys gfxinfo $pkg < /dev/null | grep -E "Total frames|Janky frames|percentile|Number Slow UI|Number Missed" | sort -u
      back=""; for k in "$@"; do case $k in DPAD_DOWN) k=DPAD_UP ;; DPAD_UP) k=DPAD_DOWN ;; DPAD_LEFT) k=DPAD_RIGHT ;; DPAD_RIGHT) k=DPAD_LEFT ;; esac; back="KEYCODE_$k $back"; done
      "$adb" shell "am profile start --sampling 1000 $pkg /data/local/tmp/p.trace" < /dev/null
      "$adb" shell "input keyevent $back" < /dev/null; sleep 2
      "$adb" shell "am profile stop $pkg" < /dev/null; sleep 4
      "$adb" pull /data/local/tmp/p.trace p.trace > /dev/null 2>&1; echo "WORK $part"; python3 .github/tv-profile.py p.trace ;;
    # work NAME KEYS: the processor time the app's main thread takes for the keys there and back, six times over, in hundredths of a second.
    work) set -- $rest; part=$1; shift; there=""; back=""
      for k in "$@"; do there="$there KEYCODE_$k"; case $k in DPAD_DOWN) k=DPAD_UP ;; DPAD_UP) k=DPAD_DOWN ;; DPAD_LEFT) k=DPAD_RIGHT ;; DPAD_RIGHT) k=DPAD_LEFT ;; esac; back="KEYCODE_$k $back"; done
      for round in 1 2 3 4 5 6; do
        "$adb" shell "p=\$(pidof $pkg); a=\$(cut -d' ' -f14,15 /proc/\$p/task/\$p/stat); for k in $there $back; do input keyevent \$k; sleep 0.3; done; sleep 1; b=\$(cut -d' ' -f14,15 /proc/\$p/task/\$p/stat); set -- \$a \$b; echo WORKED $part \$((\$3+\$4-\$1-\$2))" < /dev/null
      done ;;
    # idle NAME: how many frames are drawn and how much work is done in six seconds without a button.
    idle) "$adb" shell dumpsys gfxinfo $pkg reset < /dev/null > /dev/null
      echo "IDLE $rest $("$adb" shell "p=\$(pidof $pkg); w() { cut -d' ' -f14,15 \$1 | tr ' ' '+'; }; a=\$((\$(w /proc/\$p/task/\$p/stat))); b=\$((\$(w /proc/\$p/stat))); sleep 6; echo main \$((\$(w /proc/\$p/task/\$p/stat)-a)) all \$((\$(w /proc/\$p/stat)-b))" < /dev/null | tr -d '\r') $("$adb" shell dumpsys gfxinfo $pkg < /dev/null | grep "Total frames rendered" | head -n 1)" ;;
    # cold HOW: as if opened for the first time today, three times over: how long it takes to open, and the work of the
    # start and of the first walk down Home, in hundredths of a second over all of the app's threads and its main one.
    cold) "$adb" shell cmd package compile -m $rest -f $pkg < /dev/null > /dev/null
      at=$("$adb" shell cmd package resolve-activity --brief -c android.intent.category.LEANBACK_LAUNCHER $pkg < /dev/null | tail -n 1 | tr -d '\r')
      for round in 1 2 3; do
        "$adb" shell "am force-stop $pkg; sleep 3; am start -W -n $at | grep -E 'TotalTime|Error'; sleep 9; p=\$(pidof $pkg); w() { cut -d' ' -f14,15 \$1 | tr ' ' '+'; }; m=/proc/\$p/task/\$p/stat; a=/proc/\$p/stat; s=\$((\$(w \$a))); n=\$((\$(w \$m))); input keyevent KEYCODE_DPAD_RIGHT; for k in 1 2 3 4 5 6 7 8; do input keyevent KEYCODE_DPAD_DOWN; sleep 0.3; done; sleep 1; echo COLD $rest start all \$s main \$n first walk all \$((\$(w \$a)-s)) main \$((\$(w \$m)-n))" < /dev/null
        "$adb" shell dumpsys gfxinfo $pkg < /dev/null | grep -E "Total frames|Janky frames:|50th perc|90th perc|99th perc" | grep -v gpu | head -n 5 | paste -sd' '
      done ;;
    # compile HOW: lets Android prepare the app, as it does by itself some night after an install, and starts it again.
    compile) "$adb" shell cmd package compile -m $rest -f $pkg < /dev/null; "$adb" shell am force-stop $pkg < /dev/null
      "$adb" shell dumpsys package dexopt < /dev/null | grep -A4 "\[$pkg\]"
      "$adb" shell monkey -p $pkg -c android.intent.category.LEANBACK_LAUNCHER 1 < /dev/null > /dev/null ;;
    roam) ADB="$adb" python3 .github/tv-roam.py $rest < /dev/null ;;
    do) run_steps ".github/$rest" ;;
    wait) sleep "$rest" ;;
    # PKG stands for the app.
    sh) "$adb" shell "${rest//PKG/$pkg}" < /dev/null ;;
    shot)
      timeout 60 "$adb" exec-out screencap -p < /dev/null > shot.png
      python3 -c "from PIL import Image; i=Image.open('shot.png').convert('RGB'); i.resize((1280,720)).save('shot.jpg',quality=72)" || continue
      echo "PICTURE $name-$rest.jpg"; base64 -w 1000 shot.jpg; echo "PICTURE END" ;;
  esac
  echo "did: $what $rest"
done < "$1"
}
# A channel and a film to play, served to the emulator as http://10.0.2.2:8000/.
which ffmpeg > /dev/null || sudo apt-get -qq install -y ffmpeg > /dev/null
mkdir -p served
timeout 150 ffmpeg -nostdin -v error -f lavfi -i testsrc=size=640x360:rate=25 -f lavfi -i sine=frequency=300 -t 600 -c:v libx264 -preset ultrafast -pix_fmt yuv420p -c:a aac -f mpegts served/one.ts
cp served/one.ts served/two.ts
printf '#EXTM3U\n#EXTINF:-1 group-title="Test",Channel One\nhttp://10.0.2.2:8000/one.ts\n#EXTINF:-1 group-title="Test",Channel Two\nhttp://10.0.2.2:8000/two.ts\n' > served/tv.m3u
(cd served && python3 -m http.server 8000 > /dev/null 2>&1 &)
run_steps "$steps"
"$adb" shell pidof $pkg || echo "THE APP IS GONE"
timeout 30 "$adb" logcat -d -b crash | tail -60
timeout 20 "$adb" emu kill || true
exit 0
