# Anji Offline Assistant

Offline-first personal voice assistant for Windows and Android.

## Goals
- Telugu and English voice interaction.
- Local wake-word detection; wake phrase will be selected by the user.
- Offline speech recognition, text-to-speech, and local commands.
- Independent operation on both platforms, with optional local sync.
- Prefer mature open-source components; no paid APIs or metered cloud services.

## Engineering constraints
- Core functions must work without an internet connection after installation and model setup.
- Verify licenses before bundling third-party code or model weights.
- Document RAM, storage, and device requirements.
- Do not claim offline support until tested on target devices.

## Status
Repository bootstrap. Windows and Android implementation and offline verification are pending.
