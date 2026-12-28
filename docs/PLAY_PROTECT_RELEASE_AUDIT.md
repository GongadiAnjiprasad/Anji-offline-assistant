# Mitra Android security and Play Protect release audit

**Status: source/manifest audit added; not a Google Play approval or a Play Protect clearance.**

## Findings from the current Android manifest

- `RECORD_AUDIO`: required for the optional, user-started voice/wake-word feature.
- `READ_PHONE_STATE`: used to react to cellular-call lifecycle changes and pause/resume speech.
- `FOREGROUND_SERVICE` and `FOREGROUND_SERVICE_MICROPHONE`: support the foreground microphone service.
- `POST_NOTIFICATIONS`: supports visible foreground-service notifications.
- `RECEIVE_BOOT_COMPLETED`: supports reminder rescheduling after reboot.
- `NotificationInboxService` is declared with `android.permission.BIND_NOTIFICATION_LISTENER_SERVICE`. This is an intentional user-enabled feature for notification history/read-aloud/explicit inline replies.

The current manifest does not declare SMS permissions, call-log permissions, `INTERNET`, `SYSTEM_ALERT_WINDOW`, `REQUEST_INSTALL_PACKAGES`, or an AccessibilityService.

## Play Protect diagnosis

Google's current developer guidance says that, in select markets, an app installed from an internet-sideloading source can be blocked when it declares sensitive access including `NOTIFICATION_LISTENER`, `RECEIVE_SMS`, `READ_SMS`, or `ACCESSIBILITY`. The user's reported warning text matches Google's documented "App blocked to protect your device" warning.

**Most likely trigger in this app:** the declared notification listener. This is a strong evidence-based hypothesis, not a confirmed per-app Google verdict. A debug/release signature change does not remove this manifest capability and cannot guarantee the warning will disappear.

Official guidance: https://developers.google.com/android/play-protect/warning-dev-guidance

## Release choices

1. **Full-feature Mitra:** keep notification access, explain it clearly in-app, request it only after the user chooses the notification feature, and pursue Google Play distribution / Play Protect review as appropriate. Do not promise direct sideload installation will be allowed.
2. **Sideload-safe build:** a separate `sideload` build type now removes the `NotificationInboxService` component from the merged manifest and makes notification-reading/inline-reply commands explicitly unavailable. The full `debug` build retains the notification feature. CI builds both APKs and checks the sideload APK manifest. This is a reduced-feature distribution option, not a guarantee that Play Protect will permit installation.
3. Never disable Play Protect, disguise permission declarations, or ask users to bypass a security block.

## CI guard

`scripts/check_android_manifest_security.py` checks the source manifest for unexpected SMS/call-log/overlay/package-install/Internet permissions and verifies that the notification listener remains protected by Android's binding permission. It prints a prominent Play Protect review warning because the notification-listener capability is intentional but can affect sideload installation.

The CI guard is not a malware scan and does not inspect every merged/transitive manifest or certify the generated APK. A release review must inspect the merged release manifest and the final APK.

## Remaining release gates

- [ ] Decide whether notification features are mandatory in the first public build or whether a reduced sideload variant is acceptable.
- [ ] Review the exact release APK/AAB selected for the eventual publisher, not only the source manifest.
- [ ] Create and protect a long-lived owner-controlled production signing key; never commit the keystore or passwords. The current Arena CI signing configuration does not establish that identity.
- [ ] Build a release-signed APK/AAB and verify its certificate, package ID, version, and SHA-256. The Arena CI run completed these build/signature checks; the final publisher artifact still needs its own verification.
- [ ] Complete a dependency/SBOM and vulnerability review for the exact release.
- [ ] Complete privacy policy, in-app disclosures, Data safety and Play Console declarations against actual behavior.
- [ ] Submit to Google Play / request Play Protect review if the warning persists after compliance review.
- [ ] Keep the user's physical-device installation and permission tests as a separate acceptance step.

## Signing status

[Build and test #585](https://github.com/GongadiAnjiprasad/Anji-offline-assistant/actions/runs/52228233557/job/161509796289) succeeded at commit `9e17f9f`. It built and verified a signed release APK, signed Play AAB and release-signed reduced sideload APK, and installed both the signed release and reduced sideload APKs on the emulator with `pm path` verification. The artifacts remain available from that run as `mitra-signed-release-apk` (`18025220529`), `mitra-play-store-aab` (`18022239523`), and `mitra-sideload-safe-apk` (`18023716179`).

This proves build/signature/emulator behavior, not Play Protect trust or physical-device installation. A valid CI signature is not a stable publisher identity. The production release signing key must be created and controlled by the app owner and stored as a protected CI secret before a personal production submission.

## Sideload-safe variant implementation

- Build the full-feature QA APK with `gradle -p android assembleDebug`.
- Build the reduced sideload APK with `gradle -p android assembleSideload`.
- The sideload variant uses package ID `com.anji.offlineassistant.sideload` so it can coexist with a full build.
- The sideload manifest overlay removes the notification-listener service; app commands for notification capture, history, reading, and inline replies explain that the capability is unavailable.
- CI verifies the generated APK signature, package ID, and absence of the notification-listener service from the final APK manifest.
- The release signing key, Google review/appeal outcome, and actual Play Protect install result remain separate release/device acceptance gates.
