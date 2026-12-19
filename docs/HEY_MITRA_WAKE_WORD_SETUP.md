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
- The wake-word model is separate from the multilingual ASR model. Hands-free
  command transcription still requires a compatible ASR model to be imported.
- The Android foreground service requires the relevant Android permissions
  and remains visible through its microphone notification.

See [third-party notices](../THIRD_PARTY_NOTICES.md) for model attribution and
licensing details.
