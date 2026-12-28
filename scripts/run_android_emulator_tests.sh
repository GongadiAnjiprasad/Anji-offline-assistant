#!/usr/bin/env bash
set -euo pipefail

mkdir -p "$RUNNER_TEMP/mitra-test-tts" android/app/build/reports

echo "Staging the pinned Telugu TTS model for instrumentation tests"
curl --fail --location --retry 2 --retry-delay 2 --connect-timeout 30 --max-time 300 \
  "https://huggingface.co/codebucketsolutions/bolo-syspin-telugu-male/resolve/6650e4c/model.onnx?download=true" \
  --output "$RUNNER_TEMP/mitra-test-tts/model.onnx"
curl --fail --location --retry 2 --retry-delay 2 --connect-timeout 30 --max-time 60 \
  "https://huggingface.co/codebucketsolutions/bolo-syspin-telugu-male/resolve/6650e4c/tokens.txt?download=true" \
  --output "$RUNNER_TEMP/mitra-test-tts/tokens.txt"
echo "Telugu TTS model staged"
test "$(stat -c%s "$RUNNER_TEMP/mitra-test-tts/model.onnx")" -gt 1000000

adb shell mkdir -p /data/local/tmp/mitra-test-tts
adb push "$RUNNER_TEMP/mitra-test-tts/model.onnx" /data/local/tmp/mitra-test-tts/model.onnx
adb push "$RUNNER_TEMP/mitra-test-tts/tokens.txt" /data/local/tmp/mitra-test-tts/tokens.txt
adb logcat -c

clear_app_data() {
  local output="" status=1 packages="" packages_status=1 detail
  if output=$(adb shell pm clear com.anji.offlineassistant 2>&1); then
    printf '%s\n' "$output"
    return 0
  else
    status=$?
  fi
  printf '%s\n' "$output"
  echo "pm clear returned $status; checking the installed package list."
  if packages=$(adb shell pm list packages 2>&1); then
    packages_status=0
  else
    packages_status=$?
  fi
  packages=${packages//$'\r'/}
  if [[ $packages_status -eq 0 && "$packages" == *"package:"* ]] &&
      ! grep -Fqx 'package:com.anji.offlineassistant' <<< "$packages"; then
    echo "App is not installed; there is no app data to clear."
    return 0
  fi
  if [[ $packages_status -eq 0 ]]; then
    detail="package is still installed"
  else
    detail="pm list packages: $packages"
  fi
  detail=$(printf '%s | %s' "$output" "$detail" | tr '\r\n' '  ' | sed 's/%/%25/g')
  echo "::error::App data cleanup failed (pm clear=$status, package-list=$packages_status): $detail"
  return "$status"
}

verify_installable_apk() {
  local apk="$1" package_name="$2" install_output="" installed_path="" status
  echo "::notice::Installing signed APK $apk as $package_name on the emulator"
  adb uninstall "$package_name" >/dev/null 2>&1 || true
  if install_output=$(timeout --kill-after=30s 300s adb install -r "$apk" 2>&1); then
    printf '%s\n' "$install_output"
  else
    status=$?
    printf '%s\n' "$install_output"
    echo "::error::ADB install failed for $package_name (exit $status)."
    return "$status"
  fi
  if ! grep -q '^Success' <<< "$install_output"; then
    echo "::error::ADB did not report a successful install for $package_name."
    return 1
  fi
  if ! installed_path=$(adb shell pm path "$package_name" 2>&1); then
    echo "::error::Could not query installed package $package_name: $installed_path"
    return 1
  fi
  if ! grep -q 'package:' <<< "$installed_path"; then
    echo "::error::Installed package query returned no APK path for $package_name."
    return 1
  fi
  echo "::notice::Verified emulator install for $package_name: $installed_path"
  adb uninstall "$package_name" >/dev/null
}

set +e
echo "Running debug instrumentation tests (bounded to 15 minutes)"
timeout --kill-after=30s 900s gradle -p android --no-daemon connectedDebugAndroidTest > android/app/build/reports/mitra-debug-android-test.log 2>&1
DEBUG_TEST_EXIT=$?
cat android/app/build/reports/mitra-debug-android-test.log
echo "Debug instrumentation exit code: $DEBUG_TEST_EXIT"
clear_app_data
CLEAR_APP_EXIT=$?
echo "App data cleanup exit code: $CLEAR_APP_EXIT"
echo "Running online instrumentation tests (bounded to 15 minutes)"
timeout --kill-after=30s 900s gradle -p android --no-daemon -PmitraTestBuildType=online connectedOnlineAndroidTest > android/app/build/reports/mitra-online-android-test.log 2>&1
ONLINE_TEST_EXIT=$?
cat android/app/build/reports/mitra-online-android-test.log
echo "Online instrumentation exit code: $ONLINE_TEST_EXIT"
set -e

adb logcat -d -v threadtime > android/app/build/reports/mitra-emulator-logcat.txt || true

if [[ "$DEBUG_TEST_EXIT" -ne 0 || "$CLEAR_APP_EXIT" -ne 0 || "$ONLINE_TEST_EXIT" -ne 0 ]]; then
  echo "Android instrumentation failed (debug=$DEBUG_TEST_EXIT clear=$CLEAR_APP_EXIT online=$ONLINE_TEST_EXIT)."
  python3 scripts/report_android_test_failures.py android/app/build/outputs/androidTest-results/connected || true
  exit 1
fi

# The full CI job builds signed release and reduced-sideload APKs before this
# script. Focused emulator-only jobs do not, so they skip this optional check.
if [[ -f android/app/build/outputs/apk/release/app-release.apk ]]; then
  verify_installable_apk \
    android/app/build/outputs/apk/release/app-release.apk \
    com.anji.offlineassistant
  verify_installable_apk \
    android/app/build/outputs/apk/sideload/app-sideload.apk \
    com.anji.offlineassistant.sideload
  if [[ -f android/app/build/outputs/apk/liteRelease/app-liteRelease.apk ]]; then
    verify_installable_apk \
      android/app/build/outputs/apk/liteRelease/app-liteRelease.apk \
      com.anji.offlineassistant.lite
  fi
  echo "::notice::Signed APK install checks passed for full, sideload, and available lite variants"
else
  echo "::notice::No signed release APK present; skipping signed APK device install check."
fi

echo "Android debug and online instrumentation tests passed."
