# Sherpa-ONNX Android integration

- Runtime: official com.github.k2-fsa:sherpa-onnx:v2.0.1 Kotlin/JNI package (Apache-2.0 upstream).
- Maven repository: JitPack.
- Adapter: SherpaOfflineAsr uses the upstream OfflineRecognizer API with a multilingual Whisper model.
- Model weights are not bundled in the APK and are not downloaded automatically. This avoids silently consuming storage/data and keeps model licensing/size review separate.
- Expected private app-storage directory: files/speech-models/whisper-multilingual/ with encoder.onnx, decoder.onnx, and tokens.txt.
- Model language is selected as te or en; mixed Tenglish accuracy is not guaranteed and needs real-device evaluation.
- No Internet permission, cloud fallback, wake-word service, or background microphone service is added.
- The current Voice UI still uses Android's on-device recognizer until a verified model package and audio-capture lifecycle are wired and tested.
