# Mitra wake-word model

The Android APK now bundles the English sherpa-onnx Zipformer KWS GigaSpeech
3.3M model. Users do not need to download or import a separate wake-word folder.

During the Android build, Gradle downloads the official archive, verifies its
pinned SHA-256, extracts the model, and packages the required INT8 encoder and
joiner, FP32 decoder, tokens and BPE tokenizer into APK assets.

On first app launch, Mitra copies those assets into app-private storage,
generates the single-word `MITRA @MITRA` keyword entry using the bundled
SentencePiece BPE model, and validates the native Sherpa KeywordSpotter.
This is local extraction; it does not contact the internet.

## Model limitations

- The upstream model supports English only. Telugu-accented pronunciation and
  Tenglish wake-word accuracy are not established.
- False activations, missed activations, microphone performance and battery
  impact require testing on the target phone.
- The wake-word model is separate from the multilingual ASR model. The APK also
  bundles sherpa-onnx multilingual Whisper Tiny for Telugu/English command
  transcription; it is copied into private app storage automatically on first
  hands-free setup. No manual ASR import or runtime model download is required.
- The Android microphone foreground service requires the relevant runtime
  permissions and remains visible through its ongoing microphone notification.
- On Android 14 and newer, a microphone foreground service cannot be started
  from a normal boot receiver. For wake restoration after device restart, the
  app offers a one-time Android system prompt to select Mitra as the default
  digital assistant. If the user skips this, hands-free can still be started
  while Mitra is visible, but may need to be started again after a restart.
- The Google Play AAB places the large offline models in an install-time Play
  Asset Delivery pack. These models are available at app launch and remain
  usable offline after installation; the first install is large and requires
  sufficient free device storage. Standalone QA APKs continue to bundle the
  same model assets directly.

See [third-party notices](../THIRD_PARTY_NOTICES.md) for model attribution and
licensing details.
