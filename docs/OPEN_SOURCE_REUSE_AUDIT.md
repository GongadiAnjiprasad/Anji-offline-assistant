# Open-source reuse audit — Android-first

Audit date: 2026-12-16  
Target: Anji Offline Assistant (Android first; Windows later)  
Constraints: fully offline at runtime, Telugu + English + Tenglish, persistent local conversation memory, no paid APIs/credits, least-privilege phone actions.

## Decision

Do not replace this project wholesale with a third-party assistant. No candidate audited here is a verified drop-in match for all requirements. Keep this repository as the product shell and memory/consent layer; reuse mature permissively licensed engines and models behind narrow adapters. Avoid reimplementing speech inference, wake-word inference, and TTS engines.

## Audited candidates

### 1. Keerthanreddy01/Vaani — MIT — not suitable as the base

- Repository: https://github.com/Keerthanreddy01/Vaani
- License file is MIT.
- The Android README claims Telugu support and fully offline operation, but the inspected implementation's `VoskManager.kt` hard-codes `vosk-model-small-en-us-0.15`; the download URL is English-only.
- `IMPLEMENTATION_COMPLETE.md` also documents that same English-only model for speech recognition. Telugu support in `VaaniMultilingualHelper.kt` is response text/TTS locale selection, not evidence of Telugu ASR.
- The inspected Android manifest declares INTERNET, CALL_PHONE, SEND_SMS, READ_CONTACTS, WRITE_SETTINGS, CAMERA, location, overlay, accessibility, microphone, boot and wake-lock permissions. This is broader than the current product's privacy/least-privilege requirement.
- Some action implementations are placeholders or report success without confirming the underlying action (for example, volume methods); contact lookup is marked TODO.
- Conclusion: do not import its assistant/service code as-is. It is useful only as a reference for onboarding and service wiring; every reused section would need line-level review and permission reduction.

### 2. judejulius/Jarvis — GPL-3.0 — useful reference, not the base

- Repository: https://github.com/judejulius/jarvis
- The project documents offline wake-word detection, a foreground service, boot recovery, phone actions, and an on-device model path.
- Its own `docs/LIMITATIONS.md` says offline recognition and offline voice are English-only; Hindi/Hinglish uses Google's recognizer and may use the internet. It also says whole conversations are not persisted across restarts; only explicit notes and a short in-memory exchange window are retained.
- Its documented local LLM path uses Termux and a 1.5B model; the same limitations document reports weak Hinglish results on the tested phone.
- GPL-3.0 is a copyleft license. Importing/deriving the complete app would create source-distribution and licensing obligations that are incompatible with silently keeping this repository MIT.
- Conclusion: use only as an architectural reference unless the project owner explicitly chooses a GPL-3.0 release.

### 3. Neyam Vaani — Apache-2.0 claim — not currently a usable implementation

- Project site: https://neyam-opensc.github.io/neyam-vaani/
- The site describes a planned multilingual offline Android assistant and a stack based on Whisper, Qwen, Piper, and NLLB.
- Its published roadmap says Phase 0 (bootstrap) is in progress and voice input, voice output, on-device LLM, orchestration and actions are planned.
- Its language page describes Telugu as early use-case testing, not a released, verified language pack.
- Conclusion: monitor as a future reference; do not base a build or promise functionality on roadmap claims.

### 4. Sherpa-ONNX — Apache-2.0 — selected reusable speech runtime

- Repository: https://github.com/k2-fsa/sherpa-onnx
- Official project documents offline Android support for ASR, TTS, voice activity detection, keyword spotting and related audio functions.
- Reuse the official Android AAR/API rather than writing native inference code.
- Model choice remains separate from runtime choice. A multilingual Whisper model must be benchmarked with real Telugu, English and code-switched Tenglish utterances on the target phone before being called supported.

### 5. Piper Telugu voices — model-by-model audit required

- Official voice catalogue: https://github.com/rhasspy/piper-voices
- Telugu voices surfaced in the catalogue include Maya, Padmavathi and Venkatesh.
- Reuse Piper-compatible Telugu ONNX voices for offline TTS after verifying each voice's model-card licence, attribution and redistribution terms. Do not bundle model files until that check is complete.

### 6. Vosk Telugu model — not selected for primary ASR

- Official model catalogue: https://alphacephei.com/vosk/models
- The listed `vosk-model-small-te-0.42` is 58 MB and Apache-2.0, but its published FLEURS test WER is 87.9.
- Conclusion: not a suitable primary recognizer based on the published score; retain only as a possible fallback/experiment if target-device tests show a use case.

## Existing repository audit

- Android now has Sherpa-ONNX ASR and KWS adapters, an optional Sherpa-ONNX VITS TTS adapter, and a LiteRT-LM local-brain adapter. All model weights remain user-supplied; no model is automatically downloaded.
- The VITS TTS adapter imports a local ONNX model plus `tokens.txt` and optional `lexicon.txt`, and routes generated PCM through Android `AudioTrack`. The app now restores imported LiteRT-LM and TTS models from app-private storage on subsequent launches.
- Android also contains consent-gated phone-action intents, local reminders, notification capture/privacy/reply controls, and read-only selected-folder file listing/search. These are bounded integrations, not unrestricted device control or a general automation agent.
- The feature branch adds local SQLite transcript persistence and lexical keyword retrieval. That memory layer is not semantic embedding search.
- The Windows desktop core is not at Android feature parity. No Shruti model/library is integrated; earlier references to it as already integrated were inaccurate.

## Reuse-first implementation sequence

1. Keep the app shell, local SQLite transcript/history, explicit clear-data control and tests. Do not rebuild an existing inference engine.
2. Add the official Sherpa-ONNX Android runtime behind an ASR adapter. Evaluate multilingual Whisper model sizes on the actual phone; test Telugu script, English and mixed Tenglish separately.
3. Add Piper Telugu voice selection/download as an optional first-run language pack; verify model licences and SHA-256 before use. Keep typed replies if no offline voice is installed.
4. Add a local LLM runtime (llama.cpp or another verified Android runtime) only after measuring device RAM/storage. No cloud fallback. Test Tenglish conversational prompts and long-context memory retrieval before enabling it by default.
5. Implement intent routing and phone actions as narrow, testable adapters. Ask permission just in time; require confirmation for calls, messages and destructive/sensitive actions. Do not import broad permissions from Vaani.
6. Add wake-word detection and a microphone foreground service only after the selected KWS model, Android-version rules, notification controls and device battery behaviour are verified. Always-on listening is opt-in and cannot be guaranteed across all OEM battery managers.
7. Android acceptance tests first (offline airplane mode, Telugu/Tenglish ASR, TTS, memory recall, app actions, screen lock, reboot). Windows integration starts only after Android is stable.

## Explicit non-goals

- No cloud APIs, paid inference credits, or mandatory internet.
- No claiming Telugu/Tenglish is supported based only on UI translations or TTS locale labels.
- No 24/7 background guarantee without real-device testing.
- No importing GPL-3.0 app code without an explicit licensing decision.
