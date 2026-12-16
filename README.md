# Anji Offline Assistant

Offline-first personal assistant for Windows and Android.

## Current implementation
- Android native prototype with typed local commands.
- Local note storage using Android app-private preferences.
- Optional on-device Android speech recognition path (Android 13+); it refuses cloud fallback.
- English (India) and Telugu (India) recognition language selection.
- Android TTS only selects a voice marked as not requiring a network connection.
- Python desktop command core and JSON local-memory module.

## Important limitations
- Android on-device speech recognition depends on the device's installed speech service and downloaded language model. Telugu availability varies by device; it has not yet been verified on the target phone.
- Android TTS needs an installed offline voice for the selected language.
- No wake word is configured.
- No Windows speech engine or production Windows UI is integrated yet.
- No APK/installer is published until builds and offline behavior are tested.

## Build notes
Android project uses Android Gradle Plugin 8.7.3, Kotlin 2.0.21, compile SDK 35, and min SDK 26.
