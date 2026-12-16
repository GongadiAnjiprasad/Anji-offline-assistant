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
