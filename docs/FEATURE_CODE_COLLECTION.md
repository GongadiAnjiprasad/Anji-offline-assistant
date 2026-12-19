# Hello assistant — feature code collection

Collection date: 2026-12-16  
Target repository: `GongadiAnjiprasad/Anji-offline-assistant`  
Working branch: `feature/conversation-memory-ui`  
Runtime requirement: offline-first with no paid APIs/credits; Android first, Windows later.

This is a source-code collection and reuse decision register. A repository being public or described as open-source is not, by itself, permission to copy its code. Files are only candidates for import when a repository licence permits reuse and the specific implementation passes review. Do not copy unlicensed repositories into this project.

## Feature coverage map

| Product feature | Candidate source files / project | Collection decision |
|---|---|---|
| Voice-first Android shell and assistant UX | AVA: `presentation/chat/ChatScreen.kt`, `presentation/main/MainActivity.kt` | MIT source; reference only until UI architecture is adapted. |
| Offline ASR | Existing Sherpa-ONNX integration: `SherpaOfflineAsr.kt`; sherpa-onnx upstream | Already integrated as runtime adapter; model files remain separately installed and need device tests. |
| Wake word / keyword spotting | Existing `SherpaWakeWordDetector.kt`; sherpa-onnx upstream. LowYourTone: `engine/PocketSphinxEngine.kt`, `service/WakeWordService.kt` | Prefer current Sherpa implementation. LowYourTone MIT but PocketSphinx AAR is bundled separately and needs its own licence/API audit; do not copy blindly. |
| Offline TTS | Sherpa-ONNX TTS / Piper voice models | Runtime/model/voice licences must be checked separately; Telugu voice quality and compatibility not yet verified. |
| Local LLM | Existing `LiteRtLocalBrain.kt`; AVA `ai/providers/LlamaLocalClient.kt`; Naomi `LocalBrain.kt` | Keep current LiteRT-LM adapter pending target-device benchmark. AVA is MIT but includes cloud providers elsewhere; Naomi has no LICENSE file found and mixes cloud clients. |
| Conversation history and persistent memory | Existing `ConversationMemory.kt`, `MemoryRelevance.kt`; AVA `data/database/*`; llmdroid `data/ConversationHistory.kt` | Keep existing SQLite memory. AVA is MIT; llmdroid licence not found, so reference only. Semantic memory still requires embeddings/recall evaluation. |
| Notification listener / sender announcements | AVA `services/NotificationListenerService.kt`; Sanna `native/NotificationListenerService.kt`, `native/NotificationHeadlessService.kt` | AVA MIT implementation is incomplete: it extracts WhatsApp/Messenger/Telegram notification text but leaves speech and reply as TODO. Sanna has no LICENSE file found; do not copy. Build our own listener with user-controlled allowlist and duplicate suppression. |
| Message read-aloud and reply workflow | AVA notification listener; Sanna notification/SMS/WhatsApp skills | No verified drop-in code. Sanna unlicensed; AVA reply method is TODO. Implement only through Android-supported notification reply actions/accessibility with explicit send approval. |
| Foreground wake-word service / boot recovery | AVA `services/VoiceAssistantService.kt`, `services/BootReceiver.kt`; LowYourTone `service/WakeWordService.kt`, `service/BootReceiver.kt` | MIT candidates. Review Android 14+ microphone foreground-service start restrictions and OEM battery behaviour before adapting. |
| Phone actions / app launch / settings | Existing `DeviceActionRouter.kt`; AVA `utils/AppController.kt`, `utils/PhoneController.kt`; NOVA `commands/CommandExecutor.kt` | Keep least-privilege existing router. AVA MIT but includes root/sensitive permissions in its manifest; never import broad manifest. NOVA has no LICENSE file found and embeds signing credentials in its Gradle file; do not reuse. |
| Accessibility UI automation | AVA `services/AvaAccessibilityService.kt`; Sanna `native/SannaAccessibilityService.kt`; llmdroid `accessibility/*` | Sanna/llmdroid licence not found. AVA MIT candidate but must be security-reviewed; accessibility should be opt-in and never used to bypass Android security. |
| Alarms, reminders, timers, scheduler | Sanna `native/SchedulerModule.kt`, `SchedulerReceiver.kt`, `TimerModule.kt`, `TimerReceiver.kt`; AVA WorkManager/service patterns | Sanna unlicensed; AVA MIT patterns may be adapted after review. Prefer Android AlarmManager/WorkManager with transparent user controls. |
| Contact picker / dialler / SMS composer | Existing `DeviceActionRouter.kt` and `MainActivity.kt` | Already implemented with system picker/dialler composer; never auto-place calls or send messages. |
| Custom routines / wake actions | LowYourTone `action/ActionDispatcher.kt`, Room entities/DAOs, action confirmation receiver | MIT candidate but large action surface includes high-risk operations; only allowlist safe actions and require confirmation. |
| Agent loop / multi-step planning | Sanna agent loop and skill files; llmdroid `agent/AgentLoop.kt` | Sanna and llmdroid licence not found; architecture reference only. No verified offline-only complete agent loop yet. |
| Windows companion | Existing Python command core | No Android project is a direct Windows implementation. Build a separate Windows adapter after Android acceptance. |

## Repository licence and compatibility register

### Eligible for selective MIT code review

1. **AVA Android Assistant** — https://github.com/crftsmnd/ava-android-assistant  
   - Repository declares MIT; retain its copyright and licence notice for any copied substantial portions.
   - Kotlin Android app, min SDK 26, compile SDK 34, Java 17.
   - Selected files: notification listener, foreground voice service, wake-word wrapper, app/phone controllers, Room database.
   - Important limitations found in source: notification speech is TODO; notification reply is TODO; manifest requests INTERNET, SMS/call, contacts, camera, broad storage, overlay, privileged settings and root-related capabilities. Do not copy its manifest or cloud clients wholesale.

2. **LowYourTone** — https://github.com/tech-anupam/LowYourTone  
   - Repository declares MIT; retain its copyright and licence notice for any copied substantial portions.
   - Kotlin/Compose app, min SDK 26, compile SDK 36, Java 17.
   - Selected files: wake-word service, engine interface, PocketSphinx adapter, action dispatcher, confirmation receiver, Room models/DAOs.
   - Important limitation: its build references a separately bundled PocketSphinx AAR in `app/libs`; that binary's provenance/licence must be checked independently. Its action dispatcher contains high-risk action types and must not be imported wholesale.

### Reference only — no repository licence file found during this audit

3. **Sanna** — https://github.com/sannabotdev/sannabotapp  
   - Feature map includes notifications, accessibility, scheduler, timers, SMS, wake-word, skills and multi-step agent orchestration.
   - Android native modules are React Native bridge modules, not a drop-in Kotlin app.
   - No LICENSE file was found at repository root. Do not copy source until the owner provides a clear licence.

4. **Naomi / Personal AI Assistant** — https://github.com/mukeshchandu/Personal-AI-Assistant  
   - Kotlin app with offline command router, Vosk wake service, local brain, memory store, WhatsApp sender and voice components.
   - README explicitly describes Groq/Gemini cloud fallback; that conflicts with this product's offline-only requirement.
   - No LICENSE file was found at repository root. Do not copy source until a clear licence is provided.

5. **NOVA** — https://github.com/Aniketsingh2104/NOVA  
   - Kotlin app with custom STT/TTS, wake engine, intent engine, accessibility service, routines and command executor.
   - No LICENSE file was found at repository root. Its Gradle file contains hard-coded release signing credentials; do not copy those or its build configuration.

6. **LLMDroid** — https://github.com/Zabuddia/llmdroid  
   - Kotlin app with accessibility agent loop, Vosk/Whisper STT, wake word and local conversation history.
   - No LICENSE file was found at repository root. Reference only unless licensing is clarified. Its OpenAI client/network layer conflicts with offline-only use unless removed.

7. **Takeout Assistant** — https://github.com/takeoutfm/takeout_assistant  
   - Flutter/Dart project with Vosk, Porcupine, foreground-task and device controls; not a native Kotlin module.
   - Repository topics identify AGPLv3, but a root LICENSE file was not found in the queried path. Treat as copyleft pending exact licence confirmation; do not transplant code into this app without an explicit licensing decision. Porcupine dependency also requires separate account/licence and offline-runtime review.

## Existing project components retained

- `ConversationMemory.kt` — local SQLite transcript persistence and retrieval.
- `MemoryRelevance.kt` — synonym-assisted lexical matching; not semantic embeddings.
- `LiteRtLocalBrain.kt` — local LiteRT-LM inference adapter; model weights are imported separately.
- `SherpaOfflineAsr.kt` — offline ASR adapter; Whisper model files are imported separately.
- `SherpaWakeWordDetector.kt` — Sherpa-ONNX keyword spotting adapter; KWS model files are imported separately.
- `DeviceActionRouter.kt` — safe system-intent routing, contact picker, dialler and SMS composer.
- `MainActivity.kt` — current Android UI and integration point.

## Import rules

1. Preserve upstream copyright and licence notices for copied MIT/Apache code.
2. Record exact upstream repository, commit SHA, file path, local destination, modifications and dependency/model licences.
3. Do not import cloud API clients, secrets, signing credentials, root shell, privileged permissions or broad manifest permissions.
4. Never auto-call, auto-send messages, or perform destructive actions. Require a user confirmation step.
5. No model/voice binaries are included until their separate licences, checksums, size and target-device performance are verified.
6. An upstream README feature claim is not proof that its code works. Inspect implementation and tests, then run our own CI and device tests.
7. Keep all work on `feature/conversation-memory-ui`; do not merge to `main` or publish an APK before acceptance tests pass.

## Next implementation priorities

1. Fix the existing Android test failure in dialler URI encoding.
2. Complete the notification listener and read-aloud consent workflow using platform APIs; test duplicate suppression and privacy/lock-screen behaviour.
3. Build the foreground microphone service around the existing Sherpa KWS adapter, with explicit opt-in, persistent notification and Android-version-safe lifecycle.
4. Expand safe Tenglish command routing and system actions with tests.
5. Benchmark actual multilingual ASR, Telugu TTS and local LLM model files on the target phone.
6. Add semantic memory only after selecting an offline embedding model and measuring storage/RAM.
7. Build Windows only after Android passes offline and real-device acceptance tests.


## Expanded source-level audit — 2026-12-16

The following repositories were newly inspected beyond the initial seven. This section distinguishes actual source inspection from README-only feature claims.

### New source inspection results

8. **Offline Telugu ASR for Android** — https://github.com/hrushik98/offline-telugu-asr-android
   - Repository contains a root MIT LICENSE; it explicitly excludes upstream model weights from that licence.
   - Inspected MainActivity.kt, FbankExtractor.kt, and android-app/app/build.gradle.kts.
   - Actual implementation: streaming 16 kHz audio capture, energy-based VAD, partial re-decode, ONNX Runtime encoder/CTC decoder, PyTorch preprocessing, selectable fp32/int8 bundles.
   - Compatibility: min SDK 26 / Java 17, but it adds ONNX Runtime 1.26.0 and PyTorch Android 2.1.0 and expects an arm64 phone. Model preparation requires gated AI4Bharat access and roughly 2.5 GB download; model licences remain separate.
   - Decision: strongest Telugu ASR candidate found so far. Do not transplant the full Activity. Extract/port the recognizer pipeline behind our existing SherpaOfflineAsr interface only after model terms, memory/CPU, and target-device tests. It is not Tenglish-tested in the inspected README.

9. **OfflineVoiceAI-Android** — https://github.com/edgeaitechnologies/offline-voice-ai
   - Inspected README, project tree and public Kotlin API files: VoiceAIManager.kt, SttEngine.kt, TtsEngine.kt, SttListeningConfig.kt, VoiceAIListener.kt, TtsSpeakingListener.kt, TtsStreamingCallback.kt, AssetExtractor.kt.
   - README documents Vosk STT + Sherpa-ONNX VITS TTS, coroutine API, streaming TTS and silence timeout. Its documented example models are English Vosk and English Piper.
   - No root LICENSE file was present in the inspected repository tree. Do not copy or depend on this library until licensing is clarified. The example English voices do not solve Telugu TTS.

10. **OffHand** — https://github.com/MRDarshan7/OffHand
   - Inspected Validator.kt, DateResolver.kt, CompositeActionParser.kt, action state/data models and parser tests.
   - Strong implementation pattern: parser output is treated as a draft; a separate validator resolves contacts/dates and flags missing fields; user confirmation precedes execution; Room-backed state machine/outbox is tested.
   - The inspected tree did not contain a root LICENSE file. Do not copy its source until licensing is clarified. Its six actions are email, calendar event, reminder, laptop file, laptop clipboard and note; it is not a general phone assistant and includes network bridge/email delivery components that must not enter our offline core.

11. **AmitAI** — https://github.com/amiitdev/AmitAI
   - Inspected source: WakeWordService.kt, LocalTts.kt, AmitSchedulerModule.kt, ScheduleReceiver.kt, AutomationPolicy.kt, AmitAccessibilityService.kt, MicGate.kt.
   - Useful architecture references: foreground microphone service, mic ownership gate, offline Sherpa-ONNX Piper/Kitten TTS, scheduled jobs, and explicit automation policy.
   - The inspected repository tree did not contain a root LICENSE file. Do not copy source until licensing is clarified. It is React Native + Kotlin rather than a direct native Kotlin drop-in. Its documented voice assets are English; Telugu suitability is not established.

12. **Nova — Real-Time Offline Android Voice Assistant** — https://github.com/mathanroot/nova-ai
   - Inspected: WakeWordForegroundService.kt, ConversationManager.kt, IntentParser.kt, action handlers, wake-word manager, audio recorder and unit tests.
   - Useful architecture references: explicit assistant state machine, foreground wake-word lifecycle, follow-up conversation state, pause/continuation handling, deterministic intent registry and system intent actions.
   - The inspected repository tree did not contain a root LICENSE file. Do not copy source until licensing is clarified. README's offline claims and code structure are not proof of Telugu/Tenglish support or real-device background reliability.

13. **The Machine** — https://github.com/hasan-ismail/themachine
   - Repository declares GNU AGPL-3.0. README says it is still in development; its stated v1 scope is alarms, timers and reminders, with wake word, multilingual recognition, general chat and automations explicitly out of scope.
   - Model stack is Whisper English, Gemma and Piper English; large model storage/RAM requirements. Not a fit for Telugu/Tenglish assistant scope.
   - Decision: reference only; do not import into this project without an explicit copyleft decision.

### Expanded coverage conclusions

- **Telugu ASR:** a real MIT-licensed Android implementation now inspected; upstream gated model terms, model weights, device load and Tenglish performance remain unresolved.
- **Telugu TTS:** no compatible, licence-cleared, tested Telugu neural voice implementation has yet been verified. Android system TTS may work only if the device has an installed offline Telugu voice; this must be tested on the target phone.
- **Notification reading/reply:** no licence-cleared, complete drop-in implementation has been found. Build our own Android NotificationListenerService and RemoteInput reply flow, with per-app opt-in, duplicate suppression, lock-screen privacy and explicit send approval.
- **Always-on wake word:** there are useful foreground-service patterns in inspected code, but candidate source licensing is unresolved for AmitAI/Nova. Existing Sherpa KWS adapter remains the safe base; Android OS restrictions and OEM battery management need physical-device validation.
- **Memory:** existing SQLite transcript memory remains lexical. AmitAI memory code is unlicensed in the inspected tree; no licence-cleared, benchmarked Android offline embedding implementation has yet been selected.
- **Offline local LLM:** current LiteRT-LM integration remains the project base. Candidate repos use differing runtimes/weights and do not establish a drop-in improvement. Need model licence, ABI, RAM, latency and multilingual benchmark.
- **Action safety:** OffHand's independent validator/confirmation pattern is valuable but unlicensed in the inspected tree. Reimplement the pattern independently rather than copying code.
- **Windows:** none of these Android repositories provides a compatible Windows implementation.

### Remaining collection is not yet 100%

This audit is not a claim that every relevant public repository or model has been found. Remaining work includes a wider repository/model search, Telugu TTS and multilingual Tenglish evaluation, a licence-cleared semantic embedding candidate, complete notification workflow source review, Android 14–16 foreground-service compliance, and real-device benchmarks. Only source code with verified reuse rights can be copied; unlicensed projects may be used as technical references, not source donors.


## Telugu TTS and semantic-memory research — additional findings

14. **NekoSpeak** — https://github.com/siva-sub/NekoSpeak
   - Root application code declares MIT. Its README explicitly warns that bundled dependencies and model packs carry separate licences.
   - Inspected actual Android engine: engines/src/main/java/com/nekospeak/tts/engine/indic/IndicTinyEngine.kt; catalogue: data/src/main/java/com/nekospeak/tts/data/IndicCatalog.kt; Telugu model notice: app/src/main/assets/licenses/indic-tiny/te-LICENSE.md.
   - Telugu voice pack exists as indic_tiny_te with female/male voice identifiers. It uses a Matcha-style text encoder/flow decoder + Vocos ONNX vocoder at 24 kHz. The catalogue pins asset revisions, byte sizes and SHA-256 hashes.
   - Telugu model weights are CC-BY-4.0; the copied Vocos weights are MIT; app code is MIT. Attribution is mandatory for the model and Rasa dataset. eSpeak-NG GPL-3 is also present in the wider application, so do not copy or bundle unrelated NekoSpeak modules/dependencies wholesale.
   - Decision: best verified Telugu TTS candidate found so far. Selectively adapt only the isolated IndicTinyEngine and its required MIT-licensed engine/runtime support, preserve notices, and verify the complete dependency chain. Do not import NekoSpeak's entire app. Benchmark pronunciation, naturalness, memory and latency on the actual phone before enabling it.

15. **OnDeviceLLMExamples — Nomic embeddings** — https://github.com/shubhamkislay/OnDeviceLLMExamples
   - Inspected README, EmbeddingModel.kt and project tree. It demonstrates ONNX Runtime local text embeddings, BERT tokenization, mean pooling and L2 normalization; model is 768-dimensional and around 106 MB, plus tokenizer vocabulary.
   - No root LICENSE file was present in the inspected tree. Do not copy its code unless licensing is clarified. Nomic model and tokenizer licences must also be checked separately.
   - Decision: useful technical reference, not an approved source-code donor. Evaluate whether a smaller multilingual model is more suitable for Telugu/Tenglish and phone RAM.

16. **Kokoro Offline TTS Android** — https://github.com/KamalMahanna/Offline-TTS
   - README declares Apache-2.0 for the app; inspected KokoroTtsEngine.kt uses Sherpa-ONNX, sentence chunking and streaming callback output.
   - Model card and individual voice assets have their own terms; the inspected default Kokoro catalog is not a verified Telugu voice. The repository is useful as an Apache-licensed streaming TTS reference only, not as the Telugu voice solution.
   - Decision: do not import its UI or model assets. Compare its TTS streaming lifecycle against our existing speech-output adapter if useful.

### Telugu TTS status update

A Telugu neural TTS engine and model are now identified with explicit app-code and model licences. This is a candidate for selective integration, not yet a tested feature in Hello. The source's own benchmark data is not a substitute for testing on our target handset and on Telugu/Tenglish mixed sentences.


17. **iTantra — Universal Communication Ecosystem** — https://github.com/Precise-Goals/iTantra-Communication-Ecosystem
   - README describes an Android offline Indic speech pipeline using SraVaani/IndicConformer ASR, sherpa-onnx VITS voices, neural Silero VAD, model SHA-256 verification and a persistent foreground service. It reports Telugu STT/TTS among 10 Indic languages.
   - The repository metadata did not expose a verified licence file in this audit. The README badge claims Apache-2.0 for app code, but the individual Telugu voice assets are explicitly listed as CC-BY-NC-4.0. Do not copy code until the actual application licence is verified, and do not use the non-commercial Telugu voice assets in a commercial distribution.
   - Decision: technical reference for Indic ASR/TTS pipeline and integrity-checked model delivery only. The project is a communication transceiver, not a personal assistant; its network/mesh features are out of scope.

18. **Android Notification-Blocker sample** — https://github.com/kix2902/Notification-Blocker
   - Inspected BlockerListener.kt and the root Apache-2.0 licence. It demonstrates the basic NotificationListenerService callback and package-level notification filtering.
   - It does not implement read-aloud, sender extraction, duplicate suppression, or RemoteInput replies.
   - Decision: only a small Apache-2.0 platform callback example; implement Hello's consent-based read/reply flow independently using Android's documented NotificationListenerService and RemoteInput APIs.

19. **Nomic ONNX embedding example** — https://github.com/shubhamkislay/OnDeviceLLMExamples
   - Further status: its source tree still has no root licence file; code remains reference-only. The embedding model is English-oriented and not yet a verified Telugu/Tenglish semantic-memory solution. Do not import.

### Platform constraint recorded for wake-word implementation

Android's official foreground-service rules are a hard requirement, not an implementation preference. Apps targeting Android 12+ generally cannot start a foreground service from the background; Android 14+ checks microphone while-in-use permission when creating a microphone foreground service. The wake-word service must therefore be started through a user-visible, permission-granted flow while the app is eligible, show its persistent notification, and handle OS/OEM stops. It must not promise an invisible, unrestricted always-on listener.


14. **NekoSpeak** — https://github.com/siva-sub/NekoSpeak
   - Inspected IndicTinyEngine.kt, IndicCatalog.kt, ModelArtifacts.kt, README and the Telugu model notice file.
   - Actual Android TensorFlow Lite implementation supports Indic Tiny model IDs for configured languages, including Telugu; model bank assets are separately downloaded and SHA-pinned. Engine uses native-script text, Matcha flow decoder and Vocos vocoder at 24 kHz.
   - Catalog metadata states ~91 MB, two voices, CC BY 4.0 for the Indic Tiny model bank and MIT for Vocos; Telugu-specific Rasa/LIMMITS attribution must be preserved. The model weights are not bundled and are not covered by the app's source-code licence.
   - Decision: promising Telugu offline TTS candidate. Need inspect the exact Telugu model notice, verify the pinned Telugu bank entry and upstream terms, inspect NekoSpeak root source licence and transitive ONNX/JTransforms dependencies, then benchmark on the target Android phone. Do not copy the full app; isolate engine/catalog only if licence and ABI compatibility are confirmed.

15. **OnDeviceLLMExamples** — https://github.com/shubhamkislay/OnDeviceLLMExamples
   - Inspected repository tree and README; no root LICENSE was found in the checked path and the candidate embedding source path was not present.
   - Decision: reference only; not a source donor without a clear licence. Continue searching for a permissively licensed offline embedding model/runtime suitable for Android.

### Updated Telugu voice status
- Telugu neural TTS is no longer an entirely unknown area: NekoSpeak exposes an actual Indic Tiny ONNX engine and catalog entry for Telugu. However, model terms, exact Telugu model notice, source licence, dependencies and phone performance are still being checked; it is not yet approved for integration.
- Telugu ASR candidate from the MIT-licensed offline-telugu-asr-android project remains separate; the gated model terms and 2.5 GB preparation requirement remain a blocker to treating it as ready-to-ship.


#### NekoSpeak follow-up verification
- Confirmed root application/source repository licence is MIT.
- Confirmed the Telugu catalog entry is pinned to revision `fb552545f06d76d7b5d6365827b69c0bda465767`, with config, flow decoder, text encoder, manifest and Vocos vocoder assets; the ONNX engine is real Android Kotlin source.
- Confirmed Telugu model notice: acoustic model and text/flow ONNX weights are CC BY 4.0, trained on Telugu Rasa (AI4Bharat); attribution to the model and Rasa authors/dataset is required. Vocos vocoder weights are MIT and based on LibriTTS CC BY 4.0. The notice states no GPL/eSpeak inference dependency.
- NekoSpeak engines module requires min SDK 26 / Java 17, but compile SDK 37. It depends on ONNX runtime module, JTransforms and other internal modules. This is not a one-file drop-in; dependency graph, ABI and our compile toolchain must be reconciled.
- Status: source licence and Telugu model licence are verified from repository files; **integration is still not approved** until dependency notices, model SHA download and playback tests are complete. Target phone performance and Telugu naturalness cannot be confirmed without device playback.


### Additional source audit — notification handling and semantic memory

20. **OAssist** — https://github.com/outsidepro-arts/OAssist
   - Root source licence inspected: MIT. Inspected the Android NotificationListenerService implementation and its file-backed MemoryStore.
   - Notification listener is deliberately passive: notification callbacks are ignored and the service exposes an instance for explicit on-demand reads. It avoids automatically streaming notification contents into the model.
   - MemoryStore provides a small suspendable read/write/append/clear interface, atomic file writes and a bounded memory prompt. This is a useful architecture pattern, but it is a single text memory file, not semantic retrieval.
   - Decision: eligible for selective MIT-licensed architecture/code reuse with copyright notice, after checking package/dependency fit. Do not import the full OAssist application or its privileged/accessibility tools.

21. **NO RADAR** — https://github.com/CallesnikovProduction/no-radar-addon-open-source
   - Root licence inspected: Apache-2.0. Inspected notification listener/registry/dispatch-gate source paths, unit-test tree and RemoteInputExecutor.
   - Useful source patterns: separate notification snapshots from listener lifecycle; explicit dispatch gate to suppress repeated callbacks and semantically duplicate reposts; session IDs prevent late callbacks from a previous session; RemoteInputExecutor supplies a reply through the notification action's PendingIntent.
   - The repository README describes an active pre-release engineering preview, not production-ready unattended messaging. Notification reply is only possible when the source app exposes a compatible RemoteInput action. A successful PendingIntent send does not prove that the recipient received the message.
   - Decision: strong Apache-2.0 candidate for selective notification deduplication and reply adapter reuse. Integrate only behind Hello's explicit user approval; never auto-send generated text. Preserve Apache notices and test Android/API compatibility.

22. **Multilingual E5 Small ONNX model** — https://huggingface.co/intfloat/multilingual-e5-small
   - Hugging Face model page identifies the model as MIT-licensed and multilingual (94 languages). The ONNX export includes a standard model around 470 MB and an optimized O4 export around 235 MB; tokenizer assets are additional.
   - This is a plausible Telugu semantic-memory candidate, unlike English-oriented Nomic Embed. However, 235–470 MB is a significant download/storage footprint for this phone assistant, and no target-device latency/RAM or Telugu/Tenglish retrieval evaluation has been run.
   - Decision: candidate only, not selected or downloaded. Test a small, quantized multilingual model and benchmark Telugu script, Romanized Telugu, English and mixed queries before adding embeddings to SQLite. Do not assume that language coverage alone guarantees good Tenglish retrieval.

### New audit conclusions
- Notification feature now has a clearer permissively licensed source candidate: NO RADAR (Apache-2.0), with tests and duplicate-suppression architecture. OAssist (MIT) provides a separate passive notification-access and local text-memory pattern.
- Semantic memory still has no approved, lightweight model for this target device. Multilingual E5 Small is MIT and covers 94 languages, but its ONNX weights are large and Tenglish accuracy/device performance remain unverified.
- Android background microphone restrictions remain a platform constraint: the wake-word feature cannot be promised as unrestricted invisible always-on operation. User-visible start, permission, foreground notification and OS/OEM lifecycle handling are required.
- These are research findings only. No new code from these repositories has been merged into the app by this documentation update.


## Deep research expansion — full-feature Android assistant architectures

### 23. Jandal AI — Apache-2.0
Repository: https://github.com/NickMonrad/kernel-ai-assistant

- Inspected root README and Apache-2.0 licence, recursive Git tree (5,145 paths), Android manifest, app Gradle configuration, wake-word service, mic-contention gate, wake-session journal, system VoiceInteractionService, alarm scheduler, speech foreground service, RAG repository, SQLite vector store, embedding worker and episodic distillation use case.
- Most comprehensive Android architecture found in this research pass. It has local LiteRT/LiteRT-LM inference, deterministic QuickIntentRouter, Room/DataStore, conversation history, core memories, episodic summaries, semantic retrieval using embeddings + sqlite-vec, model management, hardware tiering, thermal controls, model-download consent, diagnostics, alarms/timers, reminders, lists, notes, calendar, media, navigation, contacts and voice interaction.
- RAG indexes saved messages, retrieves semantically relevant past messages, and combines retrieved messages with core memories and episodic summaries. MemoryEmbeddingWorker rebuilds indexes after model changes; EpisodicDistillationUseCase summarizes conversations and stores standalone episodic memories.
- Wake implementation includes foreground wake service, Android VoiceInteractionService integration, mic ownership/contention arbitration, pause/re-arm logic when another app records, session journal and diagnostics. This is a technical reference, not proof it will work on every OEM/device.
- Clock scheduler uses AlarmManager and reports exact-alarm/notification constraints; fallback is inexact when exact scheduling is unavailable.
- README says model files are not committed; some models require Hugging Face sign-in/terms acceptance. Gemma model tiers are multi-GB; embedding and speech assets are separately downloaded. This is not a ready-made zero-download bundle. Network is used for model downloads and optional Nextcloud sync, so only selected offline modules are relevant.
- App manifest requests broad permissions including internet, location, contacts, calendar, microphone, calls, exact alarms, full-screen intent, settings and usage access. Do not copy manifest wholesale; Hello must request only feature-required permissions with clear consent.
- Repository licence is Apache-2.0, but model weights, voice packs, wake-word assets and third-party dependencies have independent licences/notices. Audit each asset separately.
- Decision: highest-priority selective source donor/reference for semantic memory, episodic consolidation, deterministic intents, alarm scheduling, wake lifecycle and device diagnostics. Do not copy the whole 5,145-path app. Extract narrow modules and preserve Apache notices; reconcile SDK, LiteRT versions, JNI/sqlite-vec ABI, model terms and app architecture before adoption.

### 24. Dicio Android — GPL-3.0
Repository: https://github.com/DicioTeam/dicio-android

- Inspected root GPL-3.0 licence, README, WakeService, OpenWakeWordDevice and RecognitionService adapter; tree contains tests, modular skill framework, STT, wake and TTS abstractions.
- Provides on-device skill ranking, modular voice assistant, Vosk STT, OpenWakeWord/TFLite wake detection, foreground wake service and RecognitionService integration. README language list does not include Telugu.
- It reads current status-bar notifications as a skill, but this is not Hello's consent-first read-aloud and approved-reply experience.
- README describes automatic model downloads and external information skills (DuckDuckGo/OpenWeatherMap/Lingva); only offline components are relevant.
- Decision: useful architecture reference for pluggable speech devices, skills and wake lifecycle. GPL-3.0 is copyleft; do not transplant source into Hello unless the project explicitly accepts GPL obligations. Model assets need separate licence review.

### 25. Nova offline Android assistant — licence not verified
Repository: https://github.com/mathanroot/nova-ai

- Inspected README and recursive source tree: state machine, foreground wake service, microphone ownership/audio focus, Vosk STT, pause/continuation detection, typed intent handlers, alarms, timers, reminders, calendar, calls, SMS, device controls, VoiceInteractionService and unit tests.
- README claims fully offline operation and lists 20 deterministic intent handlers. Useful architecture map for Hello's command router and multi-turn follow-up handling.
- No root LICENSE file found at inspected path. Reference only; do not copy source until a clear licence is provided. README claims are not independent proof of real-device always-on reliability or language quality.

### 26. NOVA Offline AI Voice Controller — README claims MIT; root LICENSE absent
Repository: https://github.com/Aniketsingh2104/NOVA

- Inspected README and source tree for Kotlin NLU, wake-word engine, TTS, AccessibilityService-based phone control and custom neural components.
- README states MIT, but a separate root LICENSE file was not present in the inspected path. Licence is not independently verified until actual licence text is available.
- README claims extensive offline functions; these are not equivalent to verified source-level behaviour, security review or target-device tests.
- Decision: architecture reference only; do not copy until licence and code quality are checked.

### 27. Project Charlie — README claims MIT; root LICENSE absent
Repository: https://github.com/vinaytz/ProjectCharlie

- Inspected README and source tree for whisper.cpp + llama.cpp JNI, sequential model loading, Room fact memory, microphone capture, foreground service and Android TTS.
- Targets a 6 GB RAM device and describes loading one large model at a time to reduce peak memory. Speech model is tiny.en, so it is not a Telugu/Tenglish solution.
- README says MIT but no separate root LICENSE file was found in the inspected path. Treat licence as unverified; third-party whisper.cpp/llama.cpp and model licences must be checked separately.
- Decision: architecture/performance reference only until licensing and exact source implementation are verified.

### 28. Voice Relay — MIT
Repository: https://github.com/msnilsen/voice-relay

- Inspected root MIT licence, README and recursive source tree. Kotlin wake-word flow, speech recognition and TTS provider interfaces, OpenWakeWord, Android foreground wake service, notification listener, and unit tests for notification handlers and hotword service.
- Explicitly a webhook relay: it posts transcribed speech to a configured endpoint. Its default architecture conflicts with Hello's strictly offline/no-cloud requirement.
- Includes cloud TTS providers; an Android TTS provider does not make every pipeline offline.
- Decision: selectively reuse only generic lifecycle/interface patterns if isolated from HTTP/webhook/cloud paths; no full-app adoption.

### 29. Jarvis — GPL-3.0
Repository: https://github.com/judejulius/jarvis

- Public README confirms GPL-3.0 and describes local offline mode alongside cloud/local model providers, accessibility automation, wake word, Kokoro TTS and model downloads.
- It explicitly notes Android restrictions: lock-screen accessibility actions are unavailable; Android 14+ may block microphone service start at boot; real-world wake reliability is not guaranteed by synthetic test data.
- Decision: reference for task-agent safety and explicit confirmation UX only; GPL-3.0 and mixed cloud architecture make it unsuitable for direct integration under current constraints without an explicit licence/architecture decision.

### 30. Research ranking after this pass
1. Jandal AI (Apache-2.0): best broad donor/reference for memory/RAG, episodic memory, local inference, deterministic skills, reminders and mature wake lifecycle. Selective module extraction only.
2. NO RADAR (Apache-2.0): best identified notification deduplication and RemoteInput reply source.
3. NekoSpeak (MIT app source + CC BY 4.0 Telugu model): promising Telugu offline TTS candidate, subject to dependency and device testing.
4. offline-telugu-asr-android (MIT source; model access/terms separate): promising Telugu ASR candidate, with large gated model preparation and device performance still to validate.
5. OAssist (MIT): passive notification access and simple local memory-store patterns.
6. Dicio (GPL-3.0): useful modular skills/STT/wake reference, but copyleft blocks casual source transplantation.
7. Nova (licence unverified), NOVA (README says MIT but no root licence found), Project Charlie (README says MIT but no root licence found): reference only pending licence and source verification.
8. Voice Relay (MIT) and Jarvis (GPL-3.0): limited isolated patterns only; webhook/cloud or copyleft constraints.

### Scope and completion statement
- This audit searches selected public GitHub repositories and inspects source paths relevant to Hello. It does not and cannot enumerate every repository on GitHub or prove no other relevant project exists.
- Repository count is not a defensible percentage of all GitHub code. Completion should be measured against Hello's feature matrix, with source coverage, licence verification, compatibility review and device-test evidence reported separately.
- This section records research only. It does not import code into the Android app, alter main, merge PRs, or generate an APK.


## Windows companion research (Android-first project; Windows later)

### 31. Emma — MIT
Repository: https://github.com/fabiobanyu/emma-voice-assistant

- Inspected root MIT licence, README, recursive tree (88 paths), wakeword.py, tools.py, requirements.txt and memory-related test path.
- Windows 10/11 voice-first assistant with wake-word detection using Vosk/OpenWakeWord, desktop app/file/media actions, reminders/calendar, voiceprint, overlay and a substantial test suite (README claims 294 passing tests).
- It uses Google Gemini Live for the primary conversation/tool selection and has cloud dependencies in requirements (google-genai, Spotify integration); it is not a fully offline assistant. Local wake detection does not mean the entire conversation is offline.
- Decision: candidate for Windows UI/overlay, test structure, local wake detector and safe desktop action patterns only. Do not import its cloud model pipeline into Hello. Inspect each action before reuse.

### 32. Trigger — MIT
Repository: https://github.com/Uomocapra/trigger

- Inspected root MIT licence, README, recursive tree (85 paths), wake.py, intent.py and requirements-local.txt.
- Strong engineering patterns: two-stage wake detection (Sherpa keyword spotter proposes, Vosk confirms), phrase normalization, constrained JSON intent schema, strict action validation, fast deterministic command path, and a sizable test suite for wake, correction, gaming pause and app/media actions.
- Default setup asks for Groq speech-to-text and OpenRouter LLM keys. Local requirements add faster-whisper as optional PC-side STT, but README/default setup is not a complete zero-cloud conversation stack.
- Decision: selectively reuse generic wake confirmation, intent validation and Windows audio/foreground-app gating patterns. Ensure local STT + local LLM only if used in Hello.

### 33. Local AI Assistant — MIT
Repository: https://github.com/Maexle4/Local-AI-Assistant

- Inspected MIT licence, README and main.py. Uses Vosk offline STT, local Ollama model and system TTS on Windows; README describes German-first operation.
- Main script includes OpenWeatherMap API and Nanoleaf local network integration, and contains user-configured placeholder API key/coordinates/device paths. Not a pure offline implementation end-to-end.
- Decision: useful minimal Windows Vosk/Ollama/TTS reference; adapt language/model/action layers and remove external weather/network services for Hello.

### 34. Windows research candidates not approved for code reuse
- IvanHarhan/jarvis: README describes Windows offline Vosk wake + faster-whisper + Silero TTS, Russian-first; no root LICENSE found in inspected path. Reference only.
- Raul12-bit/jarvis: README requires internet and Groq for its brain; no root LICENSE found in inspected path. Not offline-only and no verified licence.
- Aurelius voice assistant: MIT badge and licence file; Gemini Live cloud conversation with local wake word. Not compatible with offline-only brain; reference only for local desktop controls.
- Decision: Windows code reuse should prioritize Trigger and Emma only for isolated patterns, and the small MIT Local-AI-Assistant only after security cleanup. Full desktop agent integrations need a separate threat model and confirmation policy.

### Windows-specific safety and scope
- Windows actions must use allow-listed application/process/file operations, not arbitrary model-generated shell commands.
- File deletion, sending messages, purchases, shutdown, changing security settings and remote-control actions require explicit confirmation.
- Windows and Android should share product-level command/memory contracts, not share platform-specific UI/service implementations.


## Current implementation status — 2026-12-18

This status note supersedes older "not yet implemented" statements above where the repository has since gained working code. It distinguishes implementation from device validation.

| Area | Current repository implementation | Remaining validation / limitation |
|---|---|---|
| Offline ASR and wake word | Sherpa-ONNX ASR and KWS adapters; imported models are checked for required files and Hey Mitra token consistency. | Real Telugu/Tenglish recognition and acoustic wake accuracy need the target phone. |
| Telugu TTS | Sherpa-ONNX VITS import/runtime, Telugu language declaration confirmation, attribution and voice metadata preservation. | A declared Telugu model is not proof of pronunciation; voice quality/latency need device playback. NekoSpeak Indic Tiny remains a separate candidate, not integrated. |
| Notifications | Own NotificationListenerService, bounded local history/privacy controls and RemoteInput reply bridge with explicit on-screen confirmation. | Requires user-enabled special access; only notifications exposing compatible inline-reply actions can be replied to. |
| Foreground wake lifecycle | User-started microphone foreground service, cellular-call pause gate, bounded five-attempt recovery and visible stop on exhaustion. | Android/OEM background and battery policies can still stop/restrict service; no unrestricted invisible always-on guarantee. |
| Memory | Local SQLite transcript history and lexical retrieval; optional Android TensorFlow Lite multilingual WordPiece embeddings are persisted in a model-scoped vector table and cosine-ranked. Existing messages are backfilled in bounded batches; new messages are indexed after save. Windows supports optional local Ollama embeddings with a JSON vector sidecar. | Embedding quality depends on the user-imported compatible model; no weights are bundled. If the model is unavailable, lexical retrieval remains the fallback. Windows embeddings require an installed local Ollama model and loopback endpoint. |
| Multi-step automation / agent | Existing 2–10 step approval-gated workflow runner remains. Android also has an extensible LiteRT-driven local tool loop (up to eight steps) with read-only memory, time, recent-conversation, selected-folder filename search and bounded text-file reading. Windows optionally has a loopback-only Ollama tool-calling loop with local memory, time, explicit note save, safe app launch and home-folder filename search and bounded text-file reading. | Tool access is explicitly registered and bounded; no arbitrary shell/code execution. Mutating Android tools are not silently executed. This is not an unrestricted unattended agent. |
| Phone actions and files | Dialler/composer handoff, Clock actions and read-only SAF folder browsing/search. | No silent calls/messages and no broad storage access. |
| First-run permissions/setup | This PR adds first-launch guided setup plus a persistent setup entry point for hands-free permissions/models and optional notification, folder, AI and TTS setup. | Android prompts and special Settings grants remain separate user actions. |
| Windows | Local Python shell, optional System.Speech, local Ollama tool-calling agent, optional loopback Ollama semantic embeddings, built-in safe app allowlist plus exact Start Menu shortcut launch, and read-only home-folder filename listing and bounded text-file reading. | Android telephony, notification listener/replies, Clock/AlarmManager, SAF permission flow and foreground wake lifecycle remain platform-specific. Arbitrary shell/path execution is not allowed; full feature parity is not claimed. |

Physical-phone checks (installation, Play Protect outcome, Telugu/Tenglish speech, wake accuracy, OEM lifecycle and battery) are validation tasks for the user and are not counted as assistant-side code implementation. No CI result is represented as a physical-device test.


## Follow-up implementation — semantic memory and local tool loops

- Android optional semantic model import is available from Guided setup. The selected folder must contain `model.tflite` and the matching WordPiece `vocab.txt`. The TensorFlow Lite model must expose two or three int32 inputs named `input_ids`, `attention_mask` and optionally `token_type_ids`, each shaped `[1, 128]`, plus one float32 output shaped `[1, dimensions]` or `[1, 128, dimensions]`. ONNX files are not supported by the current Android adapter. The app computes normalized vectors locally and stores them in SQLite, scoped to the imported model identity.
- Existing Android transcript rows are indexed in batches of at most 2,000; subsequent launches continue indexing any remaining rows. New user/assistant messages are indexed after the transcript is saved. A failed embedding never blocks transcript persistence; lexical retrieval remains the fallback.
- Android local agent planning is a separate JSON tool-call loop, with at most eight iterations and a host-provided registry. The current registered tools are read-only: local memory search, local time, recent conversation and filename search within the SAF folder explicitly selected by the user. Tools marked approval-required are returned as pending approval and are never run by the loop.
- Windows optional semantic vectors use Ollama's local embedding endpoint only. Set `MITRA_EMBEDDING_MODEL` to an already installed local embedding model. Windows optional tool calling uses `MITRA_AGENT_MODEL`; the HTTP endpoint must be loopback and is configured with `MITRA_OLLAMA_BASE_URL`. No model is downloaded by Mitra.
- Windows app launching now checks the built-in safe allowlist first, then an exact-name `.lnk` shortcut under the user's or machine's Windows Start Menu Programs directory. It does not accept arbitrary paths, shell fragments or fuzzy matches.
- Platform-specific Android phone/notification/SAF/foreground-service features are not claimed as Windows parity. Device tests for ASR, TTS and wake-word quality remain the user's responsibility.
