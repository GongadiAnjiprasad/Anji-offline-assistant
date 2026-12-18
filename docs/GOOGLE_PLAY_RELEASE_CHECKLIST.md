# Google Play release compliance checklist

This checklist is maintained against the current Android app implementation. It is not a guarantee of Play approval; Play review and the final Play Console declarations remain authoritative.

## Verified in source

- [x] Android application targets and compiles against API 36 (Android 16).
- [x] The source manifest does not declare `INTERNET`, SMS, call-log, overlay, package-install, contacts, location, or storage permissions.\n- [x] The app declares a user-enabled `NotificationInboxService` protected by `BIND_NOTIFICATION_LISTENER_SERVICE`; this is sensitive access and can trigger Play Protect sideload blocking in select markets. See [the security audit](PLAY_PROTECT_RELEASE_AUDIT.md).\n- [x] The app declares `READ_PHONE_STATE` for cellular-call lifecycle handling; retain it only while that feature requires it.
- [x] Microphone is optional and requested at runtime only after the user taps Voice.
- [x] A pre-permission voice disclosure explains that the Android on-device speech service is used and typed chat remains available.
- [x] Conversations and notes are stored in app-private SQLite / preferences.
- [x] Android app backup is disabled for this build.
- [x] The app has no account creation, ads, analytics, or app-server sync in this build.
- [x] An in-app Privacy & data screen describes the current implementation.
- [x] A clear-memories action is available to erase local conversation history and notes.

## Required before a public Play submission

- [ ] Replace the privacy-policy draft placeholders with the developer's legal/publisher name and a monitored privacy contact.
- [ ] Publish the completed policy at a permanent, publicly accessible HTTPS webpage (not a PDF, login-gated, or geographically restricted page).
- [ ] Add that exact policy URL to the Play Console listing and provide an in-app policy link or complete policy text. The current in-app notice is an implementation summary, not a substitute for the completed legal policy.
- [ ] Audit the exact speech-recognition service on supported devices. Do not claim that all speech data is never transmitted unless the selected system service's behavior is verified and disclosed.
- [ ] Complete the Data safety form based on the final APK, every included SDK, and the actual speech-service behavior. Keep it consistent with the policy.
- [ ] Complete App content declarations: ads, target audience, content rating, app access/reviewer instructions, and any applicable permissions declarations.
- [ ] Prepare truthful app title, short/full descriptions, icon, feature graphic, and screenshots that show the actual app. Do not claim full AI reasoning, semantic memory, guaranteed offline voice, or features not implemented.
- [ ] Upload the required store screenshots and test listing assets on supported device sizes.
- [ ] Run Play pre-launch report, Android vitals checks, accessibility checks, and a physical-device test with airplane mode enabled.
- [ ] Verify the final release App Bundle, signing, version code, privacy URL, and Data safety answers together before submission.

## Current functional limitations that must be reflected in listing copy

- Memory retrieval is local keyword matching, not semantic/vector search.
- The response engine is command/rule based; a general local LLM is not integrated yet.
- Telugu/Tenglish speech recognition and offline TTS depend on the device's installed language models and services.
- Windows support is not part of this Android release.

## Policy references

- Google Play app review and App content declarations: https://support.google.com/googleplay/android-developer/answer/9859455
- User Data and privacy policy requirements: https://support.google.com/googleplay/android-developer/answer/10144311
- Target API requirements: https://support.google.com/googleplay/android-developer/answer/11926878
- Store listing and screenshots: https://support.google.com/googleplay/android-developer/answer/13393723
- Preview asset requirements: https://support.google.com/googleplay/android-developer/answer/9866151
