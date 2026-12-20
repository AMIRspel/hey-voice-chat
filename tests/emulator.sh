set -eu
mkdir checks
python3 tests/check_server.py
export PATH="$ANDROID_HOME/emulator:$ANDROID_HOME/cmdline-tools/latest/bin:$ANDROID_HOME/platform-tools:$PATH"
export ANDROID_USER_HOME=$HOME/.android
export ANDROID_AVD_HOME=$HOME/.android/avd
mkdir -p "$ANDROID_AVD_HOME"
sdkmanager "emulator" "system-images;android-30;google_apis;x86_64" >/dev/null
echo no | avdmanager create avd --path "$ANDROID_AVD_HOME/hey.avd" -n hey -k "system-images;android-30;google_apis;x86_64" --force
sudo chmod 666 /dev/kvm
echo "avd.ini.encoding=UTF-8" > "$ANDROID_AVD_HOME/hey.ini"
echo "path=$ANDROID_AVD_HOME/hey.avd" >> "$ANDROID_AVD_HOME/hey.ini"
echo "target=android-30" >> "$ANDROID_AVD_HOME/hey.ini"
ls "$ANDROID_AVD_HOME/hey.avd"
adb start-server
emulator -avd hey -no-window -no-snapshot -no-boot-anim -noaudio -gpu swiftshader > checks/boot.log 2>&1 &
# Only change the disposable CI checkout. No production endpoint or signing credentials.
sed -i 's|https://amirspel.ir/hey/|http://127.0.0.1:8123/hey/|' app/src/main/java/ir/amirspel/hey/VoiceService.kt
sed -i 's/usesCleartextTraffic="false"/usesCleartextTraffic="true"/' app/src/main/AndroidManifest.xml
sed -i '/^\$op=/a if($op==="create") file_put_contents("/tmp/room",$p["room"]);' server/hey/voice.php
php -S 127.0.0.1:8123 -t server >checks/server.log 2>&1 &
gradle assembleDebug
cp app/build/outputs/apk/debug/app-debug.apk /tmp/host.apk
sed -i "s/applicationId 'ir.amirspel.hey'/applicationId 'ir.amirspel.guest'/" app/build.gradle
gradle assembleDebug
timeout 60 adb wait-for-device
for i in {1..60}; do if adb shell getprop sys.boot_completed | grep -q 1; then break; fi; sleep 2; done
trap 'adb logcat -d >checks/android.log; adb exec-out screencap -p >checks/last.png' EXIT
adb shell wm size 320x640
adb shell wm density 160
adb shell input keyevent 82
adb reverse tcp:8123 tcp:8123
adb install -g /tmp/host.apk
adb install -g app/build/outputs/apk/debug/app-debug.apk
tap(){
  adb shell uiautomator dump /sdcard/ui.xml
  adb pull /sdcard/ui.xml checks/ui.xml
  coords=$(python3 - "$1" <<'PY'
import re,sys,xml.etree.ElementTree as ET
for v in ET.parse("checks/ui.xml").iter():
 if v.get("content-desc")==sys.argv[1] or v.get("text")==sys.argv[1]:
  a,b,c,d=map(int,re.findall(r'\d+',v.get("bounds")))
  print((a+c)//2,(b+d)//2)
  break
else: sys.exit(1)
PY
)
  adb shell input tap $coords
}
adb shell am start -W -n ir.amirspel.hey/.MainActivity
sleep 3
adb exec-out screencap -p >checks/home.png
tap "Start a call"
sleep 5
adb exec-out screencap -p >checks/wait.png
adb shell am start -W -a android.intent.action.SEND -t text/plain --es android.intent.extra.TEXT "http://127.0.0.1:8123/hey/#$(cat /tmp/room)" -n ir.amirspel.guest/ir.amirspel.hey.MainActivity
sleep 2
tap "Join call"
sleep 14
adb exec-out screencap -p >checks/call.png
# The live stats and clock keep the UI hierarchy busy. Use the fixed 320x640 test device.
adb shell input tap 117 537
sleep 5
adb exec-out screencap -p >checks/muted.png
adb shell input tap 191 537
sleep 6
adb exec-out screencap -p >checks/ended.png
adb shell uiautomator dump /sdcard/ended.xml
adb pull /sdcard/ended.xml checks/ended.xml
grep -q 'Call ended' checks/ended.xml
grep -q '\[410\]' checks/server.log
