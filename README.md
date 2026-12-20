# Mitra Offline Assistant

Local-first personal assistant for Android and Windows, with Telugu, English and Tenglish goals. Android is the primary hands-free implementation. Windows has a persistent local assistant, optional phrase-gated voice loop and bounded local tools, but is not at Android feature parity.

## Identity
- Assistant name: **Mitra**
- Android wake phrase: **Mitra**
- User address: **Anji**
- Responses should be contextual and natural; fixed sample phrases are not a required response template.

## Android implementation
- Local conversation history with SQLite lexical retrieval. If you import a compatible multilingual TensorFlow Lite embedding model (`model.tflite` plus either matching WordPiece `vocab.txt` or SentencePiece `sentencepiece.bpe.model`) through Guided setup, Mitra also stores normalized dense vectors and performs local cosine-similarity recall. The multilingual-E5 SentencePiece adapter uses separate query/passage prefixes. Existing messages are backfilled (up to 2,000 per indexing pass); new messages are indexed as they are saved. If the embedding model is absent or fails, lexical retrieval remains available. No cloud fallback is used.
- LiteRT-LM Qwen3-0.6B INT4 is bundled in the APK, copied into private app storage on first launch, and initialized locally. Inference has no cloud fallback. The model can drive an extensible local tool loop (up to eight steps) using read-only tools for memory search, local time, recent conversation, filename search and bounded TXT/MD/CSV/JSON/XML/LOG reading in the user-selected SAF folder. Mutating tools are not silently executed.
- Sherpa-ONNX multilingual Whisper ASR is bundled in the APK, installed automatically into private app storage on first use, and uses language auto-detection for Telugu and English. No ASR folder import or runtime model download is required.
- Telugu Sherpa-ONNX VITS and English Piper VITS (LibriTTS-R) voices are bundled in the APK and installed automatically into private app storage. Speech synthesis is local and does not require Android-installed offline voices or network access.
- Voice-first launch flow: Mitra opens on the animated glass waveform orb and automatically begins the permission/model readiness flow. After the user grants Android permissions, the app installs and validates both its APK-bundled English wake-word model and multilingual Telugu/English Whisper ASR automatically. The app then starts a visible microphone foreground service: local wake-word detection → command capture → ASR → local command/AI response → spoken reply → wake-word listening. Android still requires explicit runtime/special permissions; the app cannot silently grant them.
- Cellular call-state monitoring pauses wake listening and stops speech output during ringing/active calls; listening resumes when the cellular call ends, subject to Android permission and device behaviour. VoIP calls are not guaranteed to be detected.
- Telugu, English and Tenglish command normalization and UI language selection. Recognition quality depends on imported model compatibility and requires physical-phone validation.
- The hands-free voice path uses the same persistent assistant display name and friend-style persona as the app conversation path; the wake phrase remains fixed as “Mitra”.
- During hands-free use, spoken commands can switch the reply language to Telugu, English or Tenglish; the preference is stored locally. Tenglish speech output still depends on the installed offline voice/model language coverage.
- Permission-conscious phone actions: calls open the dialer, SMS opens a reviewable composer, alarms open the Clock UI, and sensitive actions are not silently sent.
- Local one-time and recurring reminders, notification history/privacy controls, and read-only file listing/search within a user-selected folder.

## Windows / desktop
- Local text-mode Mitra shell with persistent JSON memory and local mode preferences. Optional dense semantic recall uses an explicitly installed Ollama embedding model over a loopback-only endpoint (`MITRA_EMBEDDING_MODEL`). An optional local tool-calling agent uses `MITRA_AGENT_MODEL` and Ollama on loopback only; its registered tools cover local time, memory search, explicit note saving, exact safe app launches and read-only home-folder filename listing and bounded text-file reading. No arbitrary shell or code execution is exposed.
- Supports persistent assistant renaming through English/Tenglish voice or text commands (for example, “From now on your name is Alex” / “Inka nunchi nee peru Bujji”); the adopted display name survives restart while the fixed wake phrase remains “Mitra”.
- Supports saving, recalling and clearing local notes, help, local time, and allowlisted Windows app launches (`settings`, `calculator`, `notepad`, `file explorer`, `task manager`). Arbitrary shell commands and paths are rejected.
- Supports `mode normal`, `mode fast`, `mode focus`, `mode driving`, `mode learning`, and `mode silent`; the selection persists locally. Silent mode keeps text replies but suppresses voice output. Driving mode blocks live Freefall computer execution, and Focus mode avoids playful diversions.
- Optional Windows voice input/output uses the locally installed `System.Speech` recognizer and synthesizer through PowerShell; no cloud speech API or Python speech dependency is used. Run `python desktop/main.py --voice` for one-shot speech or `python desktop/main.py --hands-free` for the `Mitra` phrase-gated loop. The installed Windows recognizer/voice and language packs determine which languages work; Telugu/Tenglish accuracy is not guaranteed. The phrase-gated loop is not a dedicated low-power wake-word model and repeatedly opens the local recognizer, so battery/latency must be measured on the target PC. Windows settings/device-control automation parity is not claimed.


### Optional Freefall computer use (Windows)
- Mitra can invoke the separately installed Freefall Windows client for app-scoped screen understanding and computer-use tasks.
- `computer preview <app.exe> <task>` is dry-run; `computer guide <app.exe> <task>` does not act; `computer run <app.exe> <task>` explicitly enables background actions in that app.
- This integration requires a local Ollama, LM Studio or vLLM model. Hosted providers and remote model endpoints are blocked. Freefall remains a separate preview dependency; Android does not gain PC-control features.
- Setup and privacy details: [Freefall Windows integration](docs/FREEFALL_WINDOWS_INTEGRATION.md).

## Offline and model setup
The wake-word, Telugu/English Whisper ASR, Telugu VITS TTS, English Piper VITS TTS, and Qwen3-0.6B INT4 local AI model are bundled in the APK and installed locally on first use. Semantic-memory embedding weights remain optional and may be supplied through in-app import controls:
- **AI Model**: a supported `.litertlm` model.
- **Voice**: a compatible Sherpa-ONNX multilingual ASR model directory.
- **TTS Model (optional override)**: a compatible Sherpa-ONNX VITS model directory; the built-in Telugu and English voices work without importing one.
- **Wake**: the English sherpa-onnx GigaSpeech KWS model is bundled in the APK and installed locally on first launch; no manual wake-model import is required. The model is English-only and wake-word accuracy needs physical-phone testing.
- **Semantic memory (optional)**: a compatible TensorFlow Lite sentence-embedding model folder containing `model.tflite` and exactly one matching tokenizer: WordPiece `vocab.txt` or SentencePiece `sentencepiece.bpe.model`. Import it from Guided setup. The selected adapter validates the model's input/output tensor names, dtypes and shapes before activation. The app uses TensorFlow Lite; ONNX files are not accepted by these adapters. Model weights are not bundled.

The English wake-word model is bundled under its upstream Apache-2.0 model-directory terms; the Telugu VITS weights are MIT-licensed with CC-BY-4.0 training-corpus terms; the English Piper voice and Qwen3-0.6B model have their respective upstream notices. See [third-party notices](THIRD_PARTY_NOTICES.md). Semantic-memory weights remain user-supplied. The app does not download model weights at runtime or silently use a network service as a fallback.

## Known limitations
- Telugu and code-switched Tenglish ASR accuracy, latency and memory use are not yet verified on the user's physical phone; CI validates the bundled multilingual model files and native recognizer initialization. The IndicConformer Android project is a possible separate integration route, but its model preparation/weights and pipeline are not drop-in replacements for the current Sherpa Whisper adapter; no gated model weights are copied or bundled here.
- The bundled Telugu Sherpa-ONNX VITS and English Piper VITS voices are installed locally. Speech quality, pronunciation, and device compatibility still require physical-phone testing.
- Wake listening starts after the user grants the required permissions and the APK-bundled KWS/ASR models validate. The microphone foreground service is configured to survive launcher-task removal and request system recreation after process reclamation while its active state remains enabled. Android 14+ may let users dismiss the ongoing notification without stopping the service; Android's Active apps Stop control, Force stop, reboot/OEM restrictions, battery management and hardware-specific behaviour can still stop or limit listening. Wake-word acoustic accuracy and battery impact require physical-phone testing.
- Cellular call pause/resume is implemented through Android telephony call state; third-party VoIP call detection is not guaranteed.
- Android semantic memory uses a user-imported compatible TensorFlow Lite embedding model and a local SQLite vector table with cosine ranking, alongside lexical/synonym search. The embedding model's language coverage and quality depend on the selected weights; no model is bundled. Without a compatible model, retrieval remains lexical. Windows semantic recall uses an optional local Ollama embedding model; it is separate from the Android TensorFlow Lite model.
- Android automation retains approval-gated reminders, local app launches, Clock timers and alarms. Ordered workflows of 2–10 supported steps can be planned, atomically approved and resumed after a successful prefix. Separately, the local LiteRT model now has an extensible read-only tool loop (memory, time, recent conversation and selected-folder filename search), capped at eight steps. It is not unrestricted computer control or an unattended background agent; side-effecting tools remain approval-gated.
- Reminder creation waits for Android 13+ notification permission before saving. Notification-denied reminders stop after three retries and remain visible as blocked; Android 12+ may deliver reminders approximately when exact-alarm access is unavailable. Recurring reminders support fixed intervals from one minute through 30 days and skip missed occurrences after downtime.
- File management is read-only and limited to the folder explicitly selected by the user.
- Windows desktop integration is not at Android feature parity: Windows app launching is limited to a fixed allowlist, and Android-specific telephony, notification, reminder, SAF and full hands-free lifecycle features are not ported.
- A CI-built APK is not proof of successful installation or real-device acceptance.

## Validation
GitHub Actions runs Python tests, Android debug and unsigned release builds, and Android emulator instrumentation tests. Physical-phone checks are still required for Telugu/Tenglish ASR, neural TTS compatibility, wake-word accuracy, cellular-call interruption, battery use and actual installation.


## Multi-step automation and Telugu speech models

- Multi-step workflows use `agent run sequence #ID,#ID`. Every referenced task must already be individually approved and queued. Mitra validates the full sequence before the first action, runs steps in order, and stops on the first failure. Completed task states are retained; rerunning the same sequence skips the already-succeeded prefix and continues with queued steps.
- Telugu VITS speech output uses the Sherpa-ONNX VITS adapter. Import requires exactly one `.onnx` model and `tokens.txt` (plus `lexicon.txt` when the model needs it). If the app is set to Telugu and no `mitra-tts.properties` is present, Mitra asks the user to confirm that the selected voice is Telugu before writing `language=te` and `engine=sherpa-onnx-vits`; an existing declaration is preserved and validated. The importer also retains available `LICENSE`, `ATTRIBUTION` and `voice.json` files. This is a user-confirmed compatibility declaration, not proof of pronunciation quality; physical-device listening tests are still required.
- Wake-word runtime failures use bounded exponential recovery (five attempts). If recovery is exhausted, the foreground session stops visibly and the user must start it again; the service does not spin indefinitely.

- Recommended open Telugu VITS import candidate: [bolo-syspin-telugu-male](https://huggingface.co/codebucketsolutions/bolo-syspin-telugu-male). Its published files include `model.onnx` (114 MB) and `tokens.txt`; the model card identifies it as Sherpa-ONNX VITS, with MIT weights and CC-BY-4.0 SYSPIN training data. This repository does not bundle the weights. The Mitra runtime still needs to initialize and synthesize successfully on the target Android build before the candidate can be called validated.

## First-launch guided setup

- The first app launch opens a guided setup hub, and the **Setup & permissions** control reopens it later.
- The hub groups hands-free setup (microphone, Android notification permission, phone-state permission and bundled multilingual ASR and wake-word models), optional notification-listener access, optional read-only folder selection through Android's Storage Access Framework, optional local AI model import; the bundled Telugu offline TTS voice needs no import.
- Android still presents runtime permission prompts and special-access Settings screens separately; Mitra does not and cannot silently grant them. Users can skip optional features and continue using typed chat.
- Mitra does not request broad all-files/storage access. File listing remains read-only and restricted to the folder the user explicitly selects.
- Hands-free listening starts only after the user selects that setup action, grants the required permissions, the app validates its bundled wake/ASR models, and the foreground service successfully starts. The service remains visible with Android's ongoing microphone notification.
