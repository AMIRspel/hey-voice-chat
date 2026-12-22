set -eu
mkdir checks
python3 tests/check_server.py
export PATH="$ANDROID_HOME/emulator:$ANDROID_HOME/cmdline-tools/latest/bin:$ANDROID_HOME/platform-tools:$PATH"
export ANDROID_USER_HOME=$HOME/.android
export ANDROID_AVD_HOME=$HOME/.android/avd
mkdir -p "$ANDROID_AVD_HOME"
sdkmanager "emulator" "system-images;android-${API:-30};google_apis;x86_64" >/dev/null
echo no | avdmanager create avd --path "$ANDROID_AVD_HOME/hey.avd" -n hey -k "system-images;android-${API:-30};google_apis;x86_64" --force
sudo chmod 666 /dev/kvm
echo "avd.ini.encoding=UTF-8" > "$ANDROID_AVD_HOME/hey.ini"
echo "path=$ANDROID_AVD_HOME/hey.avd" >> "$ANDROID_AVD_HOME/hey.ini"
echo "target=android-${API:-30}" >> "$ANDROID_AVD_HOME/hey.ini"
ls "$ANDROID_AVD_HOME/hey.avd"
adb start-server
emulator -avd hey -no-window -no-snapshot -no-boot-anim -camera-front emulated -camera-back emulated -noaudio -gpu swiftshader > checks/boot.log 2>&1 &
# Only change the disposable CI checkout. No production endpoint or signing credentials.
sed -i 's|https://amirspel.ir/hey/|http://127.0.0.1:8123/hey/|' app/src/main/java/ir/amirspel/hey/VoiceService.kt
sed -i 's/usesCleartextTraffic="false"/usesCleartextTraffic="true"/' app/src/main/AndroidManifest.xml
sed -i '/^echo json_encode/i if($op==="create") file_put_contents("/tmp/room",$code);' server/hey/index.php
sed -i '/^echo json_encode/i if($op==="poll" && $i===1 && ($p["stats"]["mic"]??null)===0) touch("/tmp/muted");' server/hey/index.php
# Log decoded remote video in the debug-only test checkout.
sed -i '/if(v.members\["kind"\]=="video"||/i\            if(v.type=="inbound-rtp" && n("framesDecoded")>0) android.util.Log.i("HeyTest","Remote frames decoded")' app/src/main/java/ir/amirspel/hey/Engine.kt
sed -i 's/target?.onFrame(frame)/if(this === (org.webrtc.ContextUtils.getApplicationContext() as Hey).remote) android.util.Log.i("HeyTest","Remote sink received frame");target?.onFrame(frame)/' app/src/main/java/ir/amirspel/hey/Camera.kt
# Exercise guest-requested ICE recovery and bandwidth protection in debug only.
engine=app/src/main/java/ir/amirspel/hey/Engine.kt
sed -i '/private var healthy=0/a\    private var injected=false' "$engine"
# Simulate a four-second inbound gap while the peer reports an active sender.
sed -i '/val expected=t-peerAt/i\        if(s.guest && !injected && t-s.since>5000){injected=true;lastReceive=t-4200;peerAt=t;s.other.put("mic",1).put("up",22).put("age",0)}' "$engine"
sed -i '/lastRecovery=t$/a\            android.util.Log.i("HeyTest","Audio stall detected")' "$engine"
sed -i '/^echo json_encode/i if($op==="poll" && $i===1 && !empty($p["batch"]) && !file_exists("/tmp/lost")){touch("/tmp/lost");failCall(503);}' server/hey/index.php
sed -i '/lastRemoteSdp=d.description/i\                        if(lastRemoteSdp.isNotEmpty())android.util.Log.i("HeyTest","Restart negotiated")' "$engine"
sed -i '/stats.put("fec"/a\        android.util.Log.i("HeyTest","FEC advertised="+stats.optBoolean("fec")+" cap="+stats.optInt("target"))' "$engine"
sed -i '/val loss=peer.optDouble/i\        if(s.guest && !limited && !stats.has("limited"))peer.put("loss",6.0)' "$engine"
sed -i '/limited=poor/a\                android.util.Log.i("HeyTest","Video limited="+limited)' "$engine"
php -S 127.0.0.1:8123 -t server >checks/server.log 2>&1 &
# Only the guest owns a Telecom call. Both processes run on the same virtual phone.
service=app/src/main/java/ir/amirspel/hey/VoiceService.kt
cp "$service" /tmp/original.kt
sed -i 's/if(!triedTelecom /if(false /' "$service"
sed -i 's/getBoolean("stable",false)/getBoolean("stable",true)/' "$engine"
gradle assembleDebug
sed -i 's/getBoolean("stable",true)/getBoolean("stable",false)/' "$engine"
cp /tmp/original.kt "$service"
cp app/build/outputs/apk/debug/app-debug.apk /tmp/host.apk
sed -i "s/applicationId 'ir.amirspel.hey'/applicationId 'ir.amirspel.guest'/" app/build.gradle
sed -i '/val incoming=v.type==/a\            android.util.Log.i("HeyAudio",if(incoming)"rx="+delta("bytesReceived") else "tx="+delta("bytesSent"))' app/src/main/java/ir/amirspel/hey/Engine.kt
gradle assembleDebug
timeout 60 adb wait-for-device
for i in {1..60}; do if adb shell getprop sys.boot_completed | grep -q 1; then break; fi; sleep 2; done
trap 'adb logcat -d >checks/android.log; adb exec-out screencap -p >checks/last.png' EXIT
adb shell wm size 320x640
adb shell wm density 160
adb shell input keyevent 82
adb reverse tcp:8123 tcp:8123
adb shell settings put secure immersive_mode_confirmations confirmed
adb install -g /tmp/host.apk
adb install -g app/build/outputs/apk/debug/app-debug.apk
adb shell am start -W -n ir.amirspel.hey/.MainActivity
sleep 3
adb exec-out screencap -p >checks/home.png
adb shell wm size 412x892
sleep 3
adb exec-out screencap -p >checks/home-large.png
adb shell wm size 320x640
sleep 3
adb shell input tap 160 488
sleep 7
adb exec-out screencap -p >checks/wait.png
adb shell am start -W -n ir.amirspel.guest/ir.amirspel.hey.MainActivity
sleep 3
adb shell input tap 160 556
sleep 2
adb shell input text "$(cat /tmp/room)"
sleep 1
adb exec-out screencap -p >checks/join-code.png
adb shell input keyevent ENTER
sleep 9
test -f /tmp/muted
adb exec-out screencap -p >checks/joined-muted.png
adb shell input tap 125 553
sleep 14
adb exec-out screencap -p >checks/call.png
# The live stats and clock keep the UI hierarchy busy. Use the fixed 320x640 test device.
adb shell input keyevent HOME
sleep 9
adb shell dumpsys telecom >checks/telecom.txt
adb shell dumpsys activity services ir.amirspel.guest >checks/background.txt
adb shell input keyevent KEYCODE_SLEEP
sleep 12
adb shell dumpsys power | grep 'mWakefulness=' >checks/lock.txt
adb shell dumpsys activity services ir.amirspel.guest >checks/locked-service.txt
adb logcat -d -s HeyAudio:I HeyCall:I >checks/audio.txt
adb shell input keyevent KEYCODE_WAKEUP
adb shell wm dismiss-keyguard
adb shell am start -W -n ir.amirspel.guest/ir.amirspel.hey.MainActivity
sleep 3
adb exec-out screencap -p >checks/resumed.png
adb shell input tap 231 38
sleep 2
adb exec-out screencap -p >checks/stats.png
adb shell input keyevent BACK
sleep 1
adb shell input tap 125 553
sleep 5
adb exec-out screencap -p >checks/muted.png
adb shell input tap 54 553
sleep 2
adb shell input tap 193 553
sleep 12
adb exec-out screencap -p >checks/video.png
adb shell input tap 193 553
sleep 3
adb shell input tap 256 553
sleep 6
adb exec-out screencap -p >checks/ended.png
adb shell input swipe 38 38 38 38 1200
sleep 2
adb shell uiautomator dump /sdcard/question.xml
adb pull /sdcard/question.xml checks/question.xml
coords=$(python3 - <<'PY'
import re,xml.etree.ElementTree as ET
for v in ET.parse("checks/question.xml").iter():
 if v.get("text","").lower()=="start test" or v.get("content-desc","").lower()=="start test":
  a,b,c,d=map(int,re.findall(r'\d+',v.get("bounds")))
  print((a+c)//2,(b+d)//2)
  break
else: sys.exit(1)
PY
)
adb shell input tap $coords
sleep 5
adb exec-out screencap -p >checks/test.png
adb shell input keyevent BACK
test -f /tmp/muted
grep -q '\[410\]' checks/server.log
adb logcat -d -s HeyTest:I | grep -q "Remote frames decoded"
adb logcat -d -s HeyTest:I | grep -q "Remote sink received frame"

adb logcat -d -s HeyTest:I >checks/recovery.txt
grep -q 'FEC advertised=true cap=24' checks/recovery.txt
grep -q 'FEC advertised=true cap=40' checks/recovery.txt
grep -q 'Audio stall detected' checks/recovery.txt
grep -q '\[503\]' checks/server.log
grep -q 'Restart negotiated' checks/recovery.txt
grep -q 'Video limited=true' checks/recovery.txt
grep -q 'System call active' checks/audio.txt
grep -q 'isForeground=true' checks/locked-service.txt
python3 - <<'END'
import re
s=open("checks/audio.txt").read()
for k in ["rx","tx"]:
 values=[float(x) for x in re.findall(k+r"=([0-9.]+)",s)]
 assert len(values)>=10 and all(n>0 for n in values[-7:]),values
END
