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
   - Actual Android ONNX implementation supports Indic Tiny model IDs for configured languages, including Telugu; model bank assets are separately downloaded and SHA-pinned. Engine uses native-script text, Matcha flow decoder and Vocos vocoder at 24 kHz.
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
