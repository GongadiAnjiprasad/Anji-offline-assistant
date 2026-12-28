#!/usr/bin/env bash
set -euo pipefail

mkdir -p "$RUNNER_TEMP/mitra-test-tts" android/app/build/reports

echo "::notice::Staging the pinned Telugu TTS model for instrumentation tests"
curl --fail --location --retry 2 --retry-delay 2 --connect-timeout 30 --max-time 300 \
  "https://huggingface.co/codebucketsolutions/bolo-syspin-telugu-male/resolve/6650e4c/model.onnx?download=true" \
  --output "$RUNNER_TEMP/mitra-test-tts/model.onnx"
curl --fail --location --retry 2 --retry-delay 2 --connect-timeout 30 --max-time 60 \
  "https://huggingface.co/codebucketsolutions/bolo-syspin-telugu-male/resolve/6650e4c/tokens.txt?download=true" \
  --output "$RUNNER_TEMP/mitra-test-tts/tokens.txt"
echo "::notice::Telugu TTS model staged"
test "$(stat -c%s "$RUNNER_TEMP/mitra-test-tts/model.onnx")" -gt 1000000

adb shell mkdir -p /data/local/tmp/mitra-test-tts
adb push "$RUNNER_TEMP/mitra-test-tts/model.onnx" /data/local/tmp/mitra-test-tts/model.onnx
adb push "$RUNNER_TEMP/mitra-test-tts/tokens.txt" /data/local/tmp/mitra-test-tts/tokens.txt
adb logcat -c

clear_app_data() {
  local output="" status=1 path_output="" path_status=1 detail
  if output=$(adb shell pm clear com.anji.offlineassistant 2>&1); then
    printf '%s\n' "$output"
    return 0
  else
    status=$?
  fi
  printf '%s\n' "$output"
  echo "::notice::pm clear returned $status; checking whether the app is installed."
  if path_output=$(adb shell pm path com.anji.offlineassistant 2>&1); then
    path_status=0
  else
    path_status=$?
  fi
  printf '%s\n' "$path_output"
  if [[ "$path_output" == *"com.anji.offlineassistant not found"* ]] ||
      [[ $path_status -eq 0 && "$path_output" != *"package:"* ]]; then
    echo "::notice::App is not installed; there is no app data to clear."
    return 0
  fi
  detail=$(printf '%s | %s' "$output" "$path_output" | tr '\r\n' '  ' | sed 's/%/%25/g')
  echo "::error::App data cleanup failed (pm clear=$status, pm path=$path_status): $detail"
  return "$status"
}

set +e
echo "::notice::Running debug instrumentation tests (bounded to 15 minutes)"
timeout --kill-after=30s 900s gradle -p android --no-daemon connectedDebugAndroidTest > android/app/build/reports/mitra-debug-android-test.log 2>&1
DEBUG_TEST_EXIT=$?
cat android/app/build/reports/mitra-debug-android-test.log
echo "::notice::Debug instrumentation exit code: $DEBUG_TEST_EXIT"
clear_app_data
CLEAR_APP_EXIT=$?
echo "::notice::App data cleanup exit code: $CLEAR_APP_EXIT"
echo "::notice::Running online instrumentation tests (bounded to 15 minutes)"
timeout --kill-after=30s 900s gradle -p android --no-daemon -PmitraTestBuildType=online connectedOnlineAndroidTest > android/app/build/reports/mitra-online-android-test.log 2>&1
ONLINE_TEST_EXIT=$?
cat android/app/build/reports/mitra-online-android-test.log
echo "::notice::Online instrumentation exit code: $ONLINE_TEST_EXIT"
set -e

adb logcat -d -v threadtime > android/app/build/reports/mitra-emulator-logcat.txt || true

if [[ "$DEBUG_TEST_EXIT" -ne 0 || "$CLEAR_APP_EXIT" -ne 0 || "$ONLINE_TEST_EXIT" -ne 0 ]]; then
  echo "Android instrumentation failed (debug=$DEBUG_TEST_EXIT clear=$CLEAR_APP_EXIT online=$ONLINE_TEST_EXIT)."
  python3 scripts/report_android_test_failures.py android/app/build/outputs/androidTest-results/connected || true
  exit 1
fi

echo "Android debug and online instrumentation tests passed."
