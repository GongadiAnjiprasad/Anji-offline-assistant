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
