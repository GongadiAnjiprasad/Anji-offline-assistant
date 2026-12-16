# Anji Offline Assistant

Offline-first personal assistant for Windows and Android. This branch currently focuses on the Android implementation.

## Android implementation
- Local conversation history and keyword-based memory retrieval using SQLite.
- Optional LiteRT-LM local language model import; model inference has no cloud fallback.
- Optional Sherpa-ONNX multilingual ASR import for local speech recognition, with Android on-device recognition as a no-cloud fallback.
- Optional Sherpa-ONNX VITS TTS import for local neural speech output; imported AI and TTS models are restored from app-private storage on subsequent launches.
- Optional Sherpa-ONNX keyword spotting for the “Hello” wake phrase while the app is open and the user has enabled it.
- Telugu, English and Tenglish command normalization and UI language selection. Recognition accuracy depends on the selected model and needs target-phone validation.
- Permission-conscious phone actions: calls open the dialer, SMS opens a reviewable composer, alarms open the Clock UI, and sensitive actions are not silently sent.
- Local reminders, notification history/privacy controls, and read-only file listing/search within a user-selected folder.

## Offline and model setup
The app does not download model weights automatically. Users must supply compatible model files through the in-app import controls:
- **AI Model**: a supported `.litertlm` model.
- **Voice**: a compatible Sherpa-ONNX multilingual ASR model directory.
- **TTS Model**: a compatible Sherpa-ONNX VITS model directory containing an ONNX model and `tokens.txt`; include `lexicon.txt` when required by that model.
- **Wake**: compatible Sherpa-ONNX KWS model files.

Model weights and model-card licences are separate from the runtime library licence. Check each model's own terms before redistributing it. The app does not bundle model weights or silently use a network service as a fallback.

## Known limitations
- Telugu and code-switched Tenglish ASR quality, latency and memory use have not been verified on the user's physical phone.
- Telugu neural TTS works only with a compatible Telugu VITS voice model; a generic VITS model does not imply Telugu support.
- Wake-word listening is foreground-only; it is not an always-on background service.
- The local memory search is lexical/keyword-based, not embedding-based semantic retrieval.
- The automation agent/planner is not implemented as a full autonomous workflow engine.
- File management is read-only and limited to the folder explicitly selected by the user.
- Windows desktop integration is not yet at feature parity with Android.
- A CI-built APK is not proof of successful installation or real-device acceptance.

## Validation
GitHub Actions runs Python tests, Android debug and unsigned release builds, and Android emulator instrumentation tests. Physical-phone checks are still required for Telugu/Tenglish ASR, neural TTS model compatibility, wake-word behaviour, background/battery behaviour and actual installation.
