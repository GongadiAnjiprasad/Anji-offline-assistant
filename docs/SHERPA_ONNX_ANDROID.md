# Sherpa-ONNX Android integration

- Runtime: official Sherpa-ONNX Kotlin/JNI package, Apache-2.0 upstream; fetched through JitPack.
- The Voice button uses the Sherpa offline recognizer when a model is imported. Microphone capture is local, starts only after a user tap, has a 15-second upper bound, and stops after detected speech followed by silence.
- If no Sherpa model is imported, Android's on-device SpeechRecognizer remains the fallback; cloud recognition is not enabled.
- No Internet permission or automatic model download is used by the app.
- Model import: download and extract the multilingual Whisper `tiny` model from the official Sherpa-ONNX model page, then tap Voice > Import Sherpa model and select the extracted model folder. The importer copies the int8 encoder/decoder (preferred) and tokens file into private app storage.
- Official model source: https://huggingface.co/csukuangfj/sherpa-onnx-whisper-tiny and https://k2-fsa.github.io/sherpa/onnx/pretrained_models/whisper/export-onnx.html
- The Whisper multilingual model can be configured for Telugu or English. Tenglish accuracy, latency, memory use, and device compatibility are not guaranteed until tested on the target phone.
- Model files are separate from the APK; this avoids bundling a large model and lets the user decide whether to spend storage/data downloading it.
- No wake-word service or always-on background microphone is included.


## Telugu VITS import

- Select a folder containing exactly one Sherpa-compatible VITS `.onnx` model and `tokens.txt`; include `lexicon.txt` if the model requires it.
- When the app language is Telugu and no `mitra-tts.properties` is supplied, Mitra asks the user to confirm that the selected voice is Telugu before creating a declaration with `language=te` and `engine=sherpa-onnx-vits`. Existing declarations are not overwritten.
- Available `LICENSE`, `ATTRIBUTION`, and `voice.json` files are preserved in app-private model storage.
- The declaration is user confirmation plus a runtime loader check; it does not prove speech quality. Test Telugu pronunciation on the target phone before relying on voice output.
