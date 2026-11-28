#!/usr/bin/env bash
# Automatic phone test, run on an Android emulator by GitHub Actions.
#   smoke.sh <apk> <api> ui   : opens the app, taps every tab and the search screen, checks nothing crashes.
#   smoke.sh <apk> <api> e2e  : really starts a location simulation and checks Android reports the fake place.
set -u
APK="$1"; API="$2"; MODE="$3"
PKG=com.gpsswitch.locationchanger
OUT="results/api$API-$MODE"
mkdir -p "$OUT"
fail() { echo "TEST FAILED: $*"; adb logcat -d > "$OUT/logcat.txt"; shot "failure"; exit 1; }
shot() { adb shell screencap -p /sdcard/s.png && adb pull /sdcard/s.png "$OUT/$1.png" >/dev/null 2>&1 || true; }
alive() {
  sleep "${1:-3}"
  if adb logcat -d | grep -q "FATAL EXCEPTION"; then adb logcat -d | grep -A40 "FATAL EXCEPTION"; fail "app crashed"; fi
  adb shell pidof $PKG >/dev/null || fail "app is not running"
}
# Finds a visible text on screen and taps its center.
tap_text() {
  adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1
  adb pull /sdcard/ui.xml ui.xml >/dev/null 2>&1
  local xy
  xy=$(python3 - "$1" <<'PY'
import re, sys, xml.etree.ElementTree as ET
label = sys.argv[1]
for n in ET.parse("ui.xml").iter("node"):
    if n.get("text") == label or n.get("content-desc") == label:
        x1, y1, x2, y2 = map(int, re.findall(r"\d+", n.get("bounds")))
        print((x1 + x2) // 2, (y1 + y2) // 2)
        break
PY
)
  [ -n "$xy" ] || fail "could not find '$1' on screen"
  adb shell input tap $xy
}

# Fails unless the given text is visible on screen.
expect_text() {
  adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1
  adb pull /sdcard/ui.xml ui.xml >/dev/null 2>&1
  grep -q "text=\"$1\"" ui.xml || fail "expected to see '$1'"
}

adb install -r "$APK" || fail "install failed"
adb logcat -c || true

if [ "$MODE" = "ui" ]; then
  adb shell am start -W -n $PKG/.MainActivity || fail "could not open"
  alive 6; shot "1-home"
  tap_text "Map";       alive 8; shot "2-map"
  tap_text "Search country, city or neighborhood"; alive 3; shot "3-search"
  tap_text "Madinah";   alive 6; shot "4-map-madinah"
  expect_text "Simulate this location"
  tap_text "Favorites"; alive 3; shot "5-favorites"
  tap_text "Settings";  alive 3; shot "6-settings"
  tap_text "العربية";   alive 6; shot "7-settings-arabic"
  tap_text "الرئيسية";  alive 3; shot "8-home-arabic"
  echo "UI test passed: every screen opened without crashing."
else
  adb shell pm grant $PKG android.permission.ACCESS_FINE_LOCATION
  adb shell pm grant $PKG android.permission.ACCESS_COARSE_LOCATION
  [ "$API" -ge 33 ] && adb shell pm grant $PKG android.permission.POST_NOTIFICATIONS
  adb shell appops set $PKG android:mock_location allow
  adb shell settings put secure location_mode 3 || true
  adb shell cmd location set-location-enabled true || true
  adb shell am start -W -n $PKG/.MainActivity -a $PKG.TEST_SIMULATE --ed lat 24.4672 --ed lng 39.6111 || fail "could not open"
  alive 12; shot "1-simulating"
  adb shell dumpsys location > "$OUT/dumpsys-location.txt"
  if grep -Eq "24\.46[67][0-9]*, ?39\.61[01]" "$OUT/dumpsys-location.txt"; then
    echo "Android reports the fake location (Madinah) ✓"
  else
    grep -i -A3 "last location\|test provider\|mock" "$OUT/dumpsys-location.txt" | head -60
    fail "Android does not report the simulated location"
  fi
  adb shell dumpsys activity services $PKG | grep -q MockLocationService || fail "simulation service is not running"
  tap_text "Stop simulation"; alive 4; shot "2-stopped"
  if adb shell dumpsys activity services $PKG | grep -q MockLocationService; then fail "service did not stop"; fi
  echo "End-to-end test passed: location changed to Madinah, then stopped cleanly."
fi
adb logcat -d > "$OUT/logcat.txt"
