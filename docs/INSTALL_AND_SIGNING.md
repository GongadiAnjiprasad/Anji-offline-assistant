# Mitra Android installation and signing

## Launcher icon
The Android launcher uses a purpose-built adaptive icon: midnight navy background, a teal circular outline, a white M monogram and a small warm-gold accent. Both standard and round launcher icon resources are configured in the manifest.

## Build variants

The repository keeps offline behavior as the default:

```bash
# Normal offline QA build
gradle -p android --no-daemon assembleDebug

# Optional phase-1 hybrid build; ONLINE_ENABLED=true and src/online adds INTERNET
# Offline debug/release/playRelease/sideload/liteRelease manifests remove library INTERNET.
gradle -p android --no-daemon assembleOnline

# Optional smaller standalone APK: no bundled LLM/Telugu VITS; FP16 English TTS
gradle -p android --no-daemon assembleLiteRelease
```

The corresponding APKs are normally written to `android/app/build/outputs/apk/debug/app-debug.apk` and `android/app/build/outputs/apk/online/app-online.apk`. The lite APK is written to `android/app/build/outputs/apk/liteRelease/app-liteRelease.apk` (or its unsigned equivalent) and uses package ID `com.anji.offlineassistant.lite`. Lite retains offline speech, Telugu/English ASR, memory, reminders, files, and deterministic replies, but does not bundle the large Qwen LiteRT model or Telugu VITS. It uses the official FP16 LibriTTS English voice instead of the full build’s FP32 voice; voice quality and latency must be checked on the target phone. Lite Telugu speech uses an imported Sherpa VITS voice or an Android offline Telugu voice when available. Open-ended commands use the existing deterministic fallback until the user imports a compatible `.litertlm` model; the full release and Play AAB retain the bundled Telugu VITS, local AI model, and FP32 voice. The online build is a QA comparison, not a claim that a free provider will always be available. Do not install a build whose merged manifest or signature you do not trust.

After building with the Android SDK, inspect the actual merged manifests rather than relying only on source files:

```bash
aapt dump xmltree android/app/build/outputs/apk/debug/app-debug.apk AndroidManifest.xml
aapt dump xmltree android/app/build/outputs/apk/online/app-online.apk AndroidManifest.xml
```

`android.permission.INTERNET` must be absent from the offline APK and present in the online APK. Offline debug/release/playRelease/sideload/liteRelease manifests use Android's documented `tools:node="remove"` marker for library-contributed `INTERNET`; the online manifest adds it explicitly. The online client uses Android's platform `HttpURLConnection`, so OkHttp/Okio is not packaged into either variant. CI is configured to check the built APKs with `scripts/check_android_apk_permissions.py`; its Python tests use a fake `aapt` to exercise both outcomes. If a dependency introduces the permission into an offline package, stop the release and fix the variant isolation. A source-manifest audit alone is not a substitute for this merged-APK check. Platform reference: [HttpURLConnection](https://developer.android.com/reference/java/net/HttpURLConnection); manifest merging: [Manage manifest files](https://developer.android.com/build/manage-manifests).

## Online AI setup (optional)

1. Install the online QA APK and tap the visible **AI: Offline** button (it changes to **AI: Online** after opt-in). The voice command “online AI settings” opens the same disclosure.
2. Review what will be sent. For the zero-cost evaluation, use OpenRouter `openrouter/free` or an explicit model ending in `:free`; free availability and quotas can change. A custom provider may charge and is outside that evaluation.
3. Enter an HTTPS endpoint, model and your own provider API key. Mitra does not create an account, include a key in the repository, or guarantee provider capacity. The key is encrypted with AES-256-GCM using Android Keystore.
4. Choose **Save & enable** only after reviewing the disclosure. Deterministic commands, memory search and tool planning stay local; failed online requests fall back to the installed local model.
5. Choose **Use offline only** to disable replies without deleting the key, or **Disable & clear saved online settings** to disable replies and delete the saved settings/key.

No live provider request, account creation, camera/vision feature or physical-phone validation is performed by the build itself.

## APK signature and installation
The debug and online CI APKs use Android's automatically generated debug certificate. The release workflow also creates a signed release APK and signed Play AAB when the repository signing secrets are configured. [Build and test #585](https://github.com/GongadiAnjiprasad/Anji-offline-assistant/actions/runs/52228233557/job/161509796289) completed at commit `9e17f9f`: it built and audited all variants, ran debug and online instrumentation to exit code 0, installed `app-release.apk` as `com.anji.offlineassistant` and `app-sideload.apk` as `com.anji.offlineassistant.sideload` on the emulator, verified both installed package paths with `pm path`, and verified signature/package metadata and cleanup.

The CI-created release certificate is not a Play Store publishing identity that can be transferred to a personal account. It does not establish Play Protect trust. Android may still show an unknown-source, Play Protect, or OEM security warning on another device. The app cannot suppress or bypass those platform checks, and a CI signature or emulator installation check cannot guarantee that a particular phone will permit installation.

Install only if you trust the source and Android's security scan permits it. If Android explicitly blocks the package as harmful, do not bypass that block; report the exact warning text and device model for investigation.

## Stable release signing
For a distributable release, create a private Android upload/release keystore and store it only in GitHub Actions secrets. Never commit a keystore or passwords to this repository. The owner must control the production signing identity and protect it as a repository secret. The current CI signing configuration produced a signed release APK/AAB for the Arena branch, but that does not make it the owner's stable production/Play publishing key. An online QA APK must not be treated as a production release merely because it builds successfully.

## Updating an existing installation
Android accepts an in-place update only when the installed app has the same application ID and is signed with the same certificate. A different signing key generally requires uninstalling the previous build first, which removes that app's local data. Do not uninstall an existing installation until its data is backed up. Keep offline and online test installations on the same signing identity when you want to compare them without data loss.

The debug and online variants intentionally share an application ID during QA. Preferences, SQLite data, and Android Keystore entries can therefore leak between test runs even with the same signature. CI clears the app data with `adb shell pm clear com.anji.offlineassistant` between the debug and online emulator test tasks; manual variant testing must do the same when isolation is required.

Implementation references: [Android manifest merging and merged-manifest inspection](https://developer.android.com/build/manage-manifests) and [Android cryptography / Android Keystore guidance](https://developer.android.com/privacy-and-security/cryptography). The references explain the build and storage mechanisms; the linked CI run separately records this checkout's builds, audits and emulator installation.
