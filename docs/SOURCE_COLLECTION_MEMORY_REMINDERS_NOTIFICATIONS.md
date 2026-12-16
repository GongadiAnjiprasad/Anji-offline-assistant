# Source collection — memory, reminders, notifications

Date: 2026-12-16
Target: Hello Android assistant
Branch: feature/conversation-memory-ui
Status: source files fetched and inspected; not yet vendored into the app.

This manifest records exact upstream files that were fetched from GitHub, their blob SHAs, and intended use. The upstream source remains authoritative at the linked URLs. Do not treat README feature claims as proof of runtime quality.

## 1. Long-term memory

### Jandal AI — Apache-2.0
Repository: https://github.com/NickMonrad/kernel-ai-assistant
Licence: https://github.com/NickMonrad/kernel-ai-assistant/blob/main/LICENSE

Fetched and inspected:
- `core/memory/src/main/java/com/kernel/ai/core/memory/rag/RagRepository.kt`
  - Blob SHA: `f67cde5729e19e372d97afd3dd5553523c010667`
  - URL: https://github.com/NickMonrad/kernel-ai-assistant/blob/main/core/memory/src/main/java/com/kernel/ai/core/memory/rag/RagRepository.kt
  - Purpose: indexes saved messages with embeddings; retrieves semantically relevant history; combines core memories and episodic summaries; applies a bounded context budget.
- `core/memory/src/main/java/com/kernel/ai/core/memory/repository/MemoryRepository.kt`
  - Fetched from upstream; repository interface includes core and episodic memory CRUD, semantic search, access tracking, pruning and vector-index reset.
- `docs/SPECIFICATION.md`
  - URL: https://github.com/NickMonrad/kernel-ai-assistant/blob/main/docs/SPECIFICATION.md
  - Purpose: architecture, local-first design, sqlite-vec and embedding model description.

Additional source paths identified from recursive Git tree (not all individually fetched yet):
- `core/memory/src/main/java/com/kernel/ai/core/memory/vector/VectorStore.kt`
- `core/memory/src/main/java/com/kernel/ai/core/memory/worker/MemoryEmbeddingWorker.kt`
- `core/memory/src/main/java/com/kernel/ai/core/memory/usecase/EpisodicDistillationUseCase.kt`
- `core/memory/src/main/java/com/kernel/ai/core/memory/repository/MemoryRepositoryImpl.kt`

Decision: strongest Apache-licensed architecture/source donor for semantic retrieval and long-term memory. Not a drop-in: it depends on Room, an embedding engine, sqlite-vec/NDK and a larger DI architecture. Need isolate dependencies and benchmark an offline multilingual embedding model before importing.

### OAssist — MIT
Repository: https://github.com/outsidepro-arts/OAssist
Licence: https://github.com/outsidepro-arts/OAssist/blob/master/LICENSE

Fetched and inspected:
- `core/data/src/main/kotlin/ru/outsideproarts/oassist/core/data/memory/MemoryStore.kt`
  - Purpose: suspendable local file-backed memory interface, atomic writes and bounded memory prompt.
- `app/src/main/kotlin/ru/outsideproarts/oassist/notify/OAssistNotificationListener.kt`
  - Purpose: passive notification listener pattern; notification reading is on-demand rather than automatically feeding every notification into the model.

Decision: MIT source is eligible for selective reuse with copyright/licence notice. MemoryStore is simple text storage, not semantic memory. OAssist is not a fully offline drop-in; do not import its full app or cloud/provider layer.

## 2. Reminders and scheduler

### Jandal AI — Apache-2.0
Fetched and inspected:
- `app/src/main/java/com/kernel/ai/alarm/AlarmManagerClockScheduler.kt`
  - Blob SHA: `afd4aad03da920819fe307dc9f78f6b790406068`
  - URL: https://github.com/NickMonrad/kernel-ai-assistant/blob/main/app/src/main/java/com/kernel/ai/alarm/AlarmManagerClockScheduler.kt
  - Purpose: schedules AlarmManager events; checks notification and exact-alarm capability; falls back to inexact scheduling when exact alarms are unavailable.
- `app/src/main/java/com/kernel/ai/alarm/AlarmBroadcastReceiver.kt`
  - Blob SHA: `94a7aa917f86b8e105611e10941515024569d463`
  - URL: https://github.com/NickMonrad/kernel-ai-assistant/blob/main/app/src/main/java/com/kernel/ai/alarm/AlarmBroadcastReceiver.kt
  - Purpose: receives scheduled events and hands off to the alert/clock repository.
- Test source identified: `app/src/test/java/com/kernel/ai/alarm/AlarmManagerClockSchedulerTest.kt`

Decision: useful Apache-licensed implementation patterns. Must adapt manifest, notification permission, exact-alarm restrictions, reboot restoration, cancellation and app lifecycle to Hello's smaller architecture. Never copy broad Jandal permissions wholesale.

## 3. Notifications

### NO RADAR — Apache-2.0
Repository: https://github.com/CallesnikovProduction/no-radar-addon-open-source
Licence: https://github.com/CallesnikovProduction/no-radar-addon-open-source/blob/main/LICENSE

Fetched and inspected:
- `app/src/main/java/com/callesnikovdev/noradar/core/notification/NRNotificationListener.kt`
  - Blob SHA: `e8c35e64b1d6d198d5c9fe935d4852f690d6907f`
  - URL: https://github.com/CallesnikovProduction/no-radar-addon-open-source/blob/main/app/src/main/java/com/callesnikovdev/noradar/core/notification/NRNotificationListener.kt
  - Purpose: NotificationListenerService lifecycle, active-tray recovery, listener instance ownership and stale callback protection.
- `app/src/main/java/com/callesnikovdev/noradar/core/notification/NRNotificationReader.kt`
  - Blob SHA: `b26b45d97fafc7e1e9e0d7538e76823efc99ab99`
  - URL: https://github.com/CallesnikovProduction/no-radar-addon-open-source/blob/main/app/src/main/java/com/callesnikovdev/noradar/core/notification/NRNotificationReader.kt
  - Purpose: extracts notification snapshots; filters own-app, unsafe group summaries, outgoing echoes and empty payloads; exposes compatible RemoteInput actions only when present.
- `app/src/main/java/com/callesnikovdev/noradar/core/notification/NRActiveNotificationRegistry.kt`
  - Purpose: active notification identity/registry.
- `app/src/main/java/com/callesnikovdev/noradar/core/notification/NRNotificationDispatchGate.kt`
  - Purpose: deduplication and stale-dispatch gate.
- Tests identified: `NRActiveNotificationRegistryTest.kt`, `NRNotificationDispatchGateTest.kt`, `NRNotificationConnectionOwnershipTest.kt`, `NRNotificationRemovalClassifierTest.kt`.

Decision: strongest Apache-licensed source candidate for notification lifecycle and duplicate suppression. Its automated reply/orchestration subsystem is not to be imported as-is. Hello must read only after user request/approval and must never auto-send; any reply action requires a separate explicit confirmation.

### OAssist — MIT
See the passive listener path in section 1. Useful as an alternative on-demand privacy pattern.

## Collection status and remaining work

- 3 requested feature areas have identified, fetched and inspected relevant source code.
- Exact source hashes are recorded above where returned by GitHub.
- The complete upstream source trees have not been copied into Hello; this is deliberate until dependency closure, licence notices, SDK/API compatibility and privacy review are completed.
- Remaining collection: fetch every supporting DAO/entity/vector/embedding/worker file for Jandal memory; fetch all NO RADAR registry/gate/RemoteInput executor and corresponding tests; fetch OAssist manifest/service metadata and verify its memory-store tests; inspect dependency versions and Android SDK requirements.
- No percentage of all GitHub can be claimed. Measure completeness against this finite feature checklist and report the remaining source files explicitly.
- No app code was changed, no merge or production release occurred.


## Verified follow-up collection (2026-12-16)

The following files were fetched individually through the GitHub connector and their returned blob SHAs recorded. These are source-collection records only; no upstream source has been copied into the Android app.

### Jandal AI — additional memory and reminder files

| Path | Blob SHA | What it contributes |
|---|---|---|
| `core/memory/src/main/java/com/kernel/ai/core/memory/repository/MemoryRepositoryImpl.kt` | `dec330d9896db0f9f80d3fc0ba5dca76d73068ae` | Room-backed core/episodic/identity memory operations and vector search/pruning |
| `core/memory/src/main/java/com/kernel/ai/core/memory/usecase/EpisodicDistillationUseCase.kt` | `34ce09df4751575c358fc1676c7ec11d7f7b6916` | Distills conversation history into episodic memories with token/context safeguards |
| `core/memory/src/main/java/com/kernel/ai/core/memory/worker/MemoryEmbeddingWorker.kt` | `c65938adb4dde707b50ff4528aeb95502de92d6c` | WorkManager backfill/migration of semantic memory indexes |
| `core/memory/src/main/java/com/kernel/ai/core/memory/vector/VectorStore.kt` | `6938429d0372473a586fcdcb00233998bbb3d9d2` | Vector-store interface: create, upsert, delete, nearest-neighbour search |
| `core/memory/src/main/java/com/kernel/ai/core/memory/vector/VectorStoreJni.kt` | `f79c66f6a00939b2c8eb78861824b3306f6d086e` | JNI bridge to native SQLite/sqlite-vec implementation |
| `core/memory/src/main/java/com/kernel/ai/core/memory/dao/ScheduledAlarmDao.kt` | `8e7a7e946a15862861ca3ce47b0c6adba01f2c40` | Persistent alarm/timer queries, state changes and deletion |
| `core/memory/src/main/java/com/kernel/ai/core/memory/entity/ScheduledAlarmEntity.kt` | `0e99ed43983d82ee286fafe40c7d9bea8243357a` | Room alarm/timer entity, repeat, snooze and completion fields |
| `core/memory/src/test/java/com/kernel/ai/core/memory/MemoryRepositoryImplTest.kt` | `188fb222ab136aeccf496666e9208fc6c57abb66` | Unit tests for memory repository/vector persistence |
| `core/memory/src/test/java/com/kernel/ai/core/memory/usecase/EpisodicDistillationUseCaseTest.kt` | `4be5c8c9ea7660dcce61b3b06c93fd73cb14e810` | Unit tests for episodic distillation and cancellation/context handling |
| `app/src/test/java/com/kernel/ai/alarm/AlarmManagerClockSchedulerTest.kt` | `b9f503e61e87dd945262df21878fadfa147da8c1` | Tests exact-alarm scheduling and inexact fallback |
| `core/memory/build.gradle.kts` | `7d7e1735879af296692533cfaf313d32718091f7` | Module dependencies, Room/KSP/Hilt/WorkManager, NDK/CMake and test setup |
| `gradle/libs.versions.toml` | `43ae664b20f46e1c669d8acf1c4e2bc828ed1611` | Upstream version catalog; declares minSdk 35, compileSdk 36, Kotlin 2.3.21, Room 2.7.1, WorkManager 2.11.2 and other versions |

Compatibility warning: this upstream memory module declares minSdk 35 and uses native C++/NDK/sqlite-vec plus Hilt, Room, WorkManager and an embedding engine. Hello currently targets minSdk 26. It is not safe to transplant this module unchanged; selected algorithms/interfaces need a smaller compatible implementation or a deliberate minSdk decision.

### NO RADAR — additional notification files

| Path | Blob SHA | What it contributes |
|---|---|---|
| `app/src/main/java/com/callesnikovdev/noradar/core/notification/NRActiveNotificationRegistry.kt` | `01f42ee62a8de05ef32e4b0695e086195234e3d6` | Active notification snapshots and tokenized expected-removal tracking |
| `app/src/main/java/com/callesnikovdev/noradar/core/notification/NRNotificationDispatchGate.kt` | `f9e585247da5bae7831bcd0770dddde5fa0d8c7a` | Session-scoped duplicate/stale notification delivery gate |
| `app/src/main/java/com/callesnikovdev/noradar/core/sending/RemoteInputExecutor.kt` | `9776e1658ed6e8add51543bccf49ad10b4bffe78` | Android RemoteInput PendingIntent execution; requires explicit user approval in Hello |
| `app/src/test/java/com/callesnikovdev/noradar/core/notification/NRActiveNotificationRegistryTest.kt` | `45805e22ee23ecd4cb540da20cfb8fd2187c732c` | Registry removal/replacement race tests |
| `app/src/test/java/com/callesnikovdev/noradar/core/notification/NRNotificationDispatchGateTest.kt` | `995be62659e57be019d48fe64b0ada1ee9e7b3ef` | Duplicate callback, recovery and stale-session tests |
| `app/src/test/java/com/callesnikovdev/noradar/core/notification/NRNotificationConnectionOwnershipTest.kt` | `6bea5f7f21db6fae7356588bd037bf94936a730a` | Prevents stale listener instances disconnecting newer instances |
| `app/src/test/java/com/callesnikovdev/noradar/core/notification/NRNotificationRemovalClassifierTest.kt` | `138eecbe09adbe073389bcc7c05c90a9d9921395` | Tests notification-removal reason classification |
| `app/src/main/AndroidManifest.xml` | `79735fdb43c9b79565f37fbc2d7c1054738b38a0` | Notification listener and foreground-service declarations plus permissions |

### OAssist — additional privacy and memory references

| Path | Blob SHA | What it contributes |
|---|---|---|
| `core/data/src/main/kotlin/ru/outsideproarts/oassist/core/data/memory/MemoryStore.kt` | `5580b6f39c6680f72787ac226a467752558006a2` | Local file-backed memory interface and atomic write pattern |
| `app/src/main/kotlin/ru/outsideproarts/oassist/notify/OAssistNotificationListener.kt` | `1d4e5e728800439c00b1b65d622b2aafccb95483` | Passive notification listener; callbacks intentionally do not stream content to the model |
| `app/src/main/AndroidManifest.xml` | `ea92b008df4ed683cf8694e4f456b9a65fce3dce` | Permissions and component declarations; includes network and sensitive permissions, so do not copy wholesale |
| `app/build.gradle.kts` | `bec2eef92af5f096d4eef12acd98a07c4c384abd` | Android app module configuration; minSdk 31, compileSdk 36 |

## Current collection assessment

- Source code fetched and inspected in this follow-up: Jandal memory repository, episodic distillation, embedding worker, vector-store interface/JNI, alarm DAO/entity and tests; NO RADAR registry/gate/RemoteInput executor and tests; OAssist file-memory and passive notification listener/manifest/build configuration.
- Still not fully closed: Jandal Room entities/DAOs and database migrations for every memory type; vector-store native C/C++ and CMake build closure; embedding model/runtime assets and licence; all reminder receiver dependencies and manifest wiring; NO RADAR notification domain models, listener/reader dependencies, all notification action model types and complete Gradle dependency graph; OAssist MemoryStore tests and complete licence/dependency audit.
- The upstream dependency closure is not compatible as a whole with Hello's current minSdk 26. The Jandal memory module's version catalog sets minSdk 35; OAssist app minSdk is 31. Selective adaptation is required.
- Therefore the three-feature collection is **substantially advanced but not complete**. No percentage is asserted. No app integration, merge to main, APK build or release has been performed.


## Accelerated source collection — additional verified files (2026-12-16)

Fetched directly from the upstream default branches; blob SHAs are recorded for reproducibility.

### Jandal AI — memory schema, persistence and clock scheduling
| Path | Blob SHA | Role |
|---|---|---|
| `core/memory/src/main/java/com/kernel/ai/core/memory/KernelDatabase.kt` | `268f51c400a6316baf04b1dd7d4d48f4453ce3f4` | Room database registration and migration chain; imports a broad app-wide set of DAOs/entities, so only memory/clock subset is relevant. |
| `core/memory/src/main/java/com/kernel/ai/core/memory/dao/MessageDao.kt` | `0fa1846b2dbd4b199847518b2312e76836c73ade` | Conversation message persistence and retrieval for embedding/indexing. |
| `core/memory/src/main/java/com/kernel/ai/core/memory/dao/EpisodicMemoryDao.kt` | `f1f8ac62fa113269fab8e16315aa7818302f524f` | Episodic-memory CRUD, counts, access tracking and retention/pruning queries. |
| `core/memory/src/main/java/com/kernel/ai/core/memory/dao/CoreMemoryDao.kt` | `f321f8b634cd072bab4b281f3ce5d4dd7c89eacd` | Core facts CRUD, access tracking and bounded-memory pruning. |
| `core/memory/src/main/java/com/kernel/ai/core/memory/dao/MessageEmbeddingDao.kt` | `44c3d90a80656e55c1a13a9559e8844634bc3333` | Message-to-vector row mapping and indexed-conversation queries. |
| `core/memory/src/main/java/com/kernel/ai/core/memory/entity/MessageEntity.kt` | `7a3be09d6cb0f4d7d9e3a824ba4cbfeef72ae017` | Message entity schema with conversation foreign key. |
| `core/memory/src/main/java/com/kernel/ai/core/memory/entity/EpisodicMemoryEntity.kt` | `9dbedf8cdd696cfcd6634eada8530d4eee0bbca2` | Episodic memory schema, timestamps and access counters. |
| `core/memory/src/main/java/com/kernel/ai/core/memory/entity/CoreMemoryEntity.kt` | `1483eae5dfcc365c35ee8d574c22f5e743652038` | Core fact schema, categories and structured metadata fields. |
| `core/memory/src/main/java/com/kernel/ai/core/memory/entity/MessageEmbeddingEntity.kt` | `343653e486049796d2944175f5ccc45392f1184b` | Message embedding index metadata and foreign-key relation. |
| `core/memory/src/main/java/com/kernel/ai/core/memory/clock/ClockRepositoryImpl.kt` | `f1311aa31c23e55cfd3712143162053932ff88e1` | Alarm/timer repository scheduling and persistence orchestration. |
| `core/memory/src/main/java/com/kernel/ai/core/memory/clock/ClockScheduler.kt` | `e757bdb778c2f21da21617a771a03b7b76969827` | Platform scheduling interface and scheduling-result contract. |
| `core/memory/src/main/java/com/kernel/ai/core/memory/clock/ClockModels.kt` | `4ec9e946bbdc9193ce11fd8a150bae1b4e6c66d9` | Alarm/timer event, repeat-rule and scheduling model types. |
| `core/memory/src/test/java/com/kernel/ai/core/memory/clock/ClockRepositorySchedulingTest.kt` | `9204924cefbde6b9c44b516ad3c7ccdb69f0f9a9` | Scheduler/repository behavior tests, including failure and cancellation paths. |

### NO RADAR — notification service and reader
- Re-fetched `NRNotificationListener.kt` — SHA `e8c35e64b1d6d198d5c9fe935d4852f690d6907f`.
- Re-fetched `NRNotificationReader.kt` — SHA `b26b45d97fafc7e1e9e0d7538e76823efc99ab99`.
- The reader depends on domain types `NRNotificationSnapshot`, `NRNotificationReplyAction` and `NRNotificationTimestampSource`; those exact definitions and the full listener graph remain to be fetched. A guessed Gradle path returned 404 and is not counted as collected.

### OAssist — test-path check
- The guessed path `core/data/src/test/kotlin/ru/outsideproarts/oassist/core/data/memory/MemoryStoreTest.kt` returned GitHub 404. No test file is counted as fetched; locate the actual test path from the upstream tree before claiming test coverage.

### Current assessment after this batch
- Newly verified: the principal Jandal memory DAO/entity set, database registration, clock models/repository/scheduler interface and scheduling test; NO RADAR listener/reader; OAssist memory-store source re-confirmed.
- Still open: exact migration chain and full memory database schema closure; sqlite-vec native C/C++ and CMake sources; embedding engine/model dependencies and licence; alarm receiver's repository/notification/boot dependencies; NO RADAR domain data classes, listener collaborators and Gradle dependency graph; OAssist atomic-write helper and actual tests; complete licence/attribution audit.
- This remains source collection, not integration. No app code, main branch, release or APK was changed.


## Second accelerated batch — native vector and notification model closure (2026-12-16)

### Jandal AI — native vector-store files and embedding contract
| Path | Blob SHA | Role |
|---|---|---|
| `core/memory/src/main/cpp/CMakeLists.txt` | `23b6061121ba6b6947c5982f442e434cab2013a7` | Builds bundled SQLite, sqlite-vec and JNI into `libkernelvec.so`; NDK/CMake native build is mandatory. |
| `core/memory/src/main/cpp/kernel_vec_jni.cpp` | `60474bf9d11914941bbb20ea2e54d090bf0028ea` | JNI implementation for vector database open/close, SQL, upsert, delete and nearest-neighbour search. |
| `core/memory/src/main/cpp/sqlite-vec.c` | `de3176f9ca28a273c5086f1cc995ebf4e3c04c22` | Bundled sqlite-vec implementation; header pins sqlite-vec v0.1.9 / source commit e9f598abfa0c06b328d8fe5da9c3760cce74be10. |
| `core/memory/src/main/cpp/sqlite-vec.h` | `b822f170f4289c184dd007228363d4cc9df012fb` | sqlite-vec API header and version metadata. |
| `core/memory/src/main/cpp/sqlite3.h` | `b536f64a453521b79dd7928485169421b8c64931` | SQLite public API header; upstream header includes SQLite's blessing/public-domain-style notice. |
| `core/inference/src/main/java/com/kernel/ai/core/inference/EmbeddingEngine.kt` | `fe0810f38a3c3c4536f98c3370b8b744942812ac` | Embedding interface: fixed-dimensional query/document vectors and native-resource close contract. |
| `core/memory/src/main/java/com/kernel/ai/core/memory/vector/VectorStoreJni.kt` | `f79c66f6a00939b2c8eb78861824b3306f6d086e` | Kotlin JNI bridge; loads `kernelvec` native library. |

Native build closure is only partially collected: the full SQLite amalgamation and any remaining headers/configuration still need a bounded audit; sqlite-vec's own upstream licence and bundled-file provenance must be verified before reuse. A fetched large amalgamation is not automatically a licence clearance.

### NO RADAR — notification data model and app dependency versions
- `app/src/main/java/com/callesnikovdev/noradar/core/domain/NRNotificationSnapshot.kt` — SHA `d0ee62ab64399964da2aac2f9f79f1cb6de38291`. Contains `NRNotificationSnapshot`, `NRNotificationTimestampSource` and `NRNotificationReplyAction` in one source file. The snapshot carries source package, conversation, text, timestamp provenance and optional RemoteInput action.
- `app/build.gradle.kts` — SHA `4b3b917052941d56e8152a768e8d57eef15f1ddc`. Android app minSdk 24, target/compile SDK 36, Compose dependencies and LiteRT-LM 0.14.0. This does not establish compatibility of the complete NO RADAR listener graph with Hello; listener references additional app graph/background/orchestration classes and cannot be transplanted alone.
- `gradle/libs.versions.toml` — SHA `e60726c74cebd5ef506d1ac135fc8b6c74ab6202`. Version catalog fetched for dependency comparison.

### Compatibility and safety findings
- NO RADAR's notification reply model includes a PendingIntent and RemoteInput array. Hello must not copy the upstream auto-reply orchestration; only offer a user-reviewed reply and require a separate explicit confirmation before invoking any reply action.
- Jandal's native vector implementation adds NDK/CMake/SQLite/sqlite-vec build and maintenance cost. This is a major compatibility and licensing audit item, not a ready-made dependency to paste into Hello.
- The source collection report was updated and fetched back from GitHub to verify the saved content. Collection remains open: alarm receiver dependency closure/boot restore, notification listener collaborators and complete dependency graph, OAssist atomic-write helper/tests, remaining native files and complete attribution/licence review.


## Third-party source validation and requirement matching — 2026-12-16

### Licence files fetched directly
- Jandal AI `LICENSE`: Apache-2.0; blob SHA `261eeb9e9f8b2b4b0d119366dda99c6fd7d35c64`.
- NO RADAR `LICENSE`: Apache-2.0; blob SHA `261eeb9e9f8b2b4b0d119366dda99c6fd7d35c64` (the fetched licence text is Apache-2.0; confirm upstream repository's current blob independently if vendoring).
- OAssist `LICENSE`: MIT; blob SHA `9314989fa3e4fd229e923f9e9e0a016c8aba4271`.
- Jandal `NOTICE`: blob SHA `36618547ffdddf3d5a2bfd2168257fc78a7292d4`. It identifies additional components beyond Jandal's Apache-2.0 app source, including sqlite-vec (MIT), SQLite (public domain), ONNX Runtime (MIT), ExecuTorch (BSD-3-Clause), and speech components including eSpeak-ng GPL-3.0-or-later. Do not import unrelated voice/wake-word components without separate licence and asset review.
- Jandal `docs/LEGAL_AND_ATTRIBUTION.md`: blob SHA `0f9cadba2c33def7c5ce6d8c286356f858f82b6b`. Upstream documents a release attribution inventory/SBOM process; its own release sign-off does not automatically clear Hello's dependency set.

### Newly verified supporting files
- Jandal `core/memory/src/main/java/com/kernel/ai/alarm/BootCompletedReceiver.kt`: blob SHA `0cb4a093b3ead9e3caefc732d02897de336b957e`. Handles BOOT_COMPLETED and exact-alarm-permission state changes; useful for reminder restoration. Must adapt to Hello's database/repository and manifest.
- Jandal `models/README.md`: blob SHA `4f1d73349516dee34c19cd40119152ff5bbd11eb`. Documents Arctic Embed M v1.5 INT8 TFLite model (113,850,784 bytes) and vocabulary (231,508 bytes); assets are not committed in source and are fetched from a rolling public GitHub release. Upstream says the model is ungated; verify model card/licence and pin immutable asset hashes before use in Hello.
- OAssist `core/agent/src/test/kotlin/ru/outsideproarts/oassist/core/agent/MemorySkillToolsTest.kt`: blob SHA `9eb8486758a050737211f44c1acefdb8e5b91d79`. Tests memory read/write/append/replace/forget tools using a fake MemoryStore; this is not a direct FileMemoryStore persistence test.
- OAssist `app/src/androidTest/kotlin/ru/outsideproarts/oassist/notify/NotifyReplyContractInstrumentedTest.kt`: blob SHA `184431483a65f0cf6ce961284648f44ef26c58d4`. Instrumented RemoteInput contract tests cover Unicode, length bounds, blank replies and cancelled PendingIntent. This tests reply transport, not user-consent UX; Hello must add explicit review/confirmation before execution.

### Requirement fit matrix (current evidence)
| Hello requirement | Best source | Fit | Remaining Hello-specific work |
|---|---|---|---|
| Save and recall facts across sessions | OAssist MemoryStore + Jandal Room/RAG | Partial | Durable local store, user-edit/delete controls, Telugu/Tenglish embeddings, retrieval ranking, privacy/retention, minSdk 26 compatibility |
| Recall relevant past conversation semantically | Jandal RAG/embedding pipeline | Partial | Embedding runtime/model licence and immutable hashes; native sqlite-vec closure; benchmark on Hello devices; avoid Jandal module's minSdk 35 transplant |
| Create reminders/alarms | Jandal ClockRepository/Scheduler + AlarmManager receiver | Strong reference, not drop-in | Hello persistence schema, exact-alarm permission UX, notification permission/channel, timezone/repeat/snooze/cancel, reboot restore tests |
| Read incoming notifications on demand | NO RADAR listener/reader; OAssist passive listener pattern | Strong reference, not drop-in | Hello service/manifest, permission onboarding, privacy filtering, package allowlist, storage/retention and foreground/background lifecycle |
| Suggest and send replies | NO RADAR RemoteInputExecutor / OAssist reply contract | Partial | Show draft to user, explicit confirmation every send, validate target still active, never auto-send; test unsupported apps and cancellation |

### Verified compatibility and limits
- Jandal memory module build file sets minSdk from its version catalog (previously inspected as 35), requires NDK 28.2, CMake 3.22.1, C++17, Room/KSP/Hilt/WorkManager and native sqlite-vec. This is not compatible as a direct module transplant into Hello minSdk 26.
- NO RADAR app build file declares minSdk 24, compileSdk 36, Java 11 and Compose. Individual notification classes still require dependency and manifest adaptation.
- OAssist app minSdk 31 (from previously fetched app/build.gradle.kts); its MemoryStore source is simple file-backed storage and is a closer pattern than its full app, but the discovered test is for agent memory tools rather than the file store itself.
- OAssist recursive tree confirms no test named `MemoryStoreTest.kt`; the earlier guessed path was a 404. A relevant `MemorySkillToolsTest.kt` exists and is recorded above.

### Current decision
Use source selectively, not whole-repository transplant:
1. OAssist MemoryStore pattern as the minimal persistence reference; implement/test Hello's own atomic store or Room-backed store.
2. Jandal RAG architecture and scheduler/boot-restore logic as reference; do not pull its full native memory module unchanged.
3. NO RADAR notification lifecycle/registry/dedup patterns; do not import its autonomous orchestration or send replies without explicit user confirmation.

Collection remains bounded to the three selected features and named candidate repositories. It is not a claim that all GitHub repositories have been exhaustively searched. No app integration, APK build, merge, deployment or main-branch change has been made by this collection update.


## Hello integration work (2026-12-16)

Changes committed on `feature/conversation-memory-ui` only:

- Existing `ConversationMemory.kt` and `MemoryRelevance.kt` remain the active local transcript-memory implementation. Existing instrumentation tests cover English/Tenglish synonym recall and local database search. Jandal's Room/sqlite-vec/NDK stack was not transplanted because it is not a compatible drop-in for the current minSdk 26 app and would add a large dependency surface.
- Added `ReminderStore.kt`: local SQLite persistence for reminder text, due time and enabled state.
- Added `ReminderScheduler.kt`: AlarmManager exact scheduling when allowed, inexact fallback otherwise.
- Added `ReminderReceiver.kt`: local reminder notification delivery and completion.
- Added `ReminderBootReceiver.kt`: restore future reminders after device reboot.
- Added relative English command parsing in `MainActivity.kt`: `remind me in 10 minutes to ...` and `set reminder in 2 hours to ...`.
- Added `NotificationInboxService.kt`: user-enabled NotificationListenerService. It stores only the latest bounded title/text snapshot in app-private preferences; it does not send notification content to the local model and has no reply executor.
- Added commands to open Notification Access settings and read the latest captured notification on demand.
- Added manifest declarations for notification permission, boot restore receiver and notification listener service; added AndroidX Core for NotificationCompat.

## Validation and remaining acceptance work

- GitHub source files and current app integration files were fetched back after writes.
- The existing pull request is #1, targeting `main`; no new PR was created. `main` has not been changed or merged by this work.
- No GitHub Actions workflow run was returned for the latest integration commit at the time of this update. Therefore compilation and tests are NOT claimed as passed.
- Still required before calling these features complete: run Android Gradle debug/release builds and emulator instrumentation tests; add dedicated ReminderStore/scheduler tests; verify Android 13+ notification permission flow; verify Notification Access opt-in and privacy disclosure; test reboot restoration, exact-alarm permission fallback, Doze delivery and cancellation; provide a user-facing reminder list/cancel UI; add explicit user-reviewed reply flow only if the product requires replies.
- The current reminder parser supports relative English minute/hour commands only. Natural-language Telugu/Tenglish date/time parsing and recurring reminders are not implemented yet.
- Notification inbox currently retains only the latest notification snapshot, not a full searchable notification history. No automatic reply or send action is implemented.
- These are partial integration foundations, not a claim that all three feature requirements are fully complete.
