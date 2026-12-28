# Sherpa-ONNX Android integration

- Runtime: official Sherpa-ONNX Kotlin/JNI package, Apache-2.0 upstream; fetched through JitPack.
- The Voice button uses the Sherpa offline recognizer when a model is imported. Microphone capture is local, starts only after a user tap, has a 15-second upper bound, and stops after detected speech followed by silence.
- If no Sherpa model is imported, Android's on-device SpeechRecognizer remains the fallback; cloud recognition is not enabled.
- The Android app itself has no Internet permission and never downloads model files at runtime. The Android build downloads the pinned English KWS model archive, verifies its SHA-256, and packages only the required INT8 encoder/joiner, FP32 decoder, tokens and BPE tokenizer as APK assets.
- Model import: download and extract the multilingual Whisper `tiny` model from the official Sherpa-ONNX model page, then tap Voice > Import Sherpa model and select the extracted model folder. The importer copies the int8 encoder/decoder (preferred) and tokens file into private app storage.
- Official model source: https://huggingface.co/csukuangfj/sherpa-onnx-whisper-tiny and https://k2-fsa.github.io/sherpa/onnx/pretrained_models/whisper/export-onnx.html
- The Whisper multilingual model can be configured for Telugu or English. Tenglish accuracy, latency, memory use, and device compatibility are not guaranteed until tested on the target phone.
- The wake-word model is bundled in the APK. On first launch, the app copies it from APK assets into app-private storage, generates the MITRA keyword tokens locally, and validates the native Sherpa model. This is local extraction, not an internet download or a user folder import.
- Hands-free wake-word listening is provided by the Android foreground service after explicit user permission and startup. Android displays its ongoing microphone notification; OEM battery/background restrictions still apply.


## Telugu VITS import

- Select a folder containing exactly one Sherpa-compatible VITS `.onnx` model and `tokens.txt`; include `lexicon.txt` if the model requires it.
- When the app language is Telugu and no `mitra-tts.properties` is supplied, Mitra asks the user to confirm that the selected voice is Telugu before creating a declaration with `language=te` and `engine=sherpa-onnx-vits`. Existing declarations are not overwritten.
- Available `LICENSE`, `ATTRIBUTION`, and `voice.json` files are preserved in app-private model storage.
- The declaration is user confirmation plus a runtime loader check; it does not prove speech quality. Test Telugu pronunciation on the target phone before relying on voice output.

## Bundled Mitra wake-word model

- Model: sherpa-onnx Zipformer KWS GigaSpeech 3.3M (English-only).
- The Gradle variant-preparation tasks download the official upstream archive, check its pinned SHA-256, extract it during the build, and add only the required model/tokenizer files to generated APK assets. The compressed source archive and test audio are not packaged. `liteRelease` prepares the wake-word, multilingual ASR, and FP16 English TTS models, but not Telugu VITS or the separate local-brain model. Full/Play variants retain Telugu VITS and FP32 English TTS. The FP16 choice and lite Telugu omission reduce APK size but need physical-phone quality and latency validation.
- At first launch, `BundledWakeWordModelInstaller` atomically copies the model files into `filesDir/wake-word/english-kws`, uses the bundled SentencePiece BPE model to generate the `MITRA @MITRA` keyword entry, and validates the native KeywordSpotter before activating it.
- Subsequent launches reuse the validated private copy. No runtime network connection, external storage permission, SAF folder selection, or manual wake-model download is needed.
- The English KWS model does not establish Telugu/Tenglish wake-word accuracy. Real-device detection accuracy, false activations, battery impact and OEM background behaviour still require physical-phone testing.
- The GigaSpeech model directory is Apache-2.0 according to its upstream README and the sherpa-onnx maintainer's clarification; see [third-party notices](../THIRD_PARTY_NOTICES.md).


## Bundled Telugu offline speech

Full Android builds include the Telugu VITS voice `syspin-te-male` from
`codebucketsolutions/bolo-syspin-telugu-male` at revision `6650e4c`.
Gradle fetches the pinned model and token files during the build; the APK
contains them, and the app installs and validates them in private storage on
first use. No runtime model download or folder picker is required for Telugu
speech in those builds. `liteRelease` deliberately omits these assets; it keeps
Telugu ASR and text, and uses an imported Sherpa VITS voice or an Android
offline Telugu voice for speech. English neural TTS is bundled separately as
the LibriTTS-R VITS voice described above in every variant.
