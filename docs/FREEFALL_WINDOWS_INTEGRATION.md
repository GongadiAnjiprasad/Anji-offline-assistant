# Freefall integration for Mitra (Windows)

Mitra uses Freefall's documented Python CLI. Freefall is a separately installed
MIT-licensed project; no upstream source or binaries are bundled here:
https://github.com/walidboulanouar/freefall

## Important Windows and privacy limits

- Freefall describes Windows as a preview and says it still needs testing on
  real machines. Its Windows MSI is currently unsigned.
- This adapter uses the documented `freefall run --dry-run` / `--live`
  CLI, not an invented Windows client command.
- The CLI captures the whole screen by default. It does not expose the
  app's Private-mode capture switch in this workflow. The executable name in
  a Mitra command is task context only; it does not restrict screen capture.
- Mitra refuses to start Freefall until the user explicitly sets
  `MITRA_FREEFALL_ALLOW_WHOLE_SCREEN=1`.
- Mitra permits only local Ollama, LM Studio or vLLM provider strings and
  verifies that the configured model endpoint is loopback. Hosted providers
  and remote endpoints are rejected.
- Dry-run is the default. Actual input requires the explicit `computer run`
  command and Freefall's own safety/consent prompts. Mitra never passes
  Freefall's `--yes` option.
- Do not use this integration if whole-screen capture is not acceptable.

## Setup

1. Install the official Freefall Windows preview from its releases page:
   https://github.com/walidboulanouar/freefall/releases
2. Install a local model server (Ollama, LM Studio or vLLM) and download a
   model that supports both vision and tool use. The model is not bundled.
3. Verify the Freefall CLI is on PATH:

   ```powershell
   freefall --help
   ```

4. In the PowerShell window used to launch Mitra, configure the local model
   and explicitly accept whole-screen capture:

   ```powershell
   $env:MITRA_FREEFALL_PROVIDER = "ollama:YOUR_INSTALLED_VISION_TOOL_MODEL"
   $env:MITRA_FREEFALL_ALLOW_WHOLE_SCREEN = "1"
   python desktop/main.py
   ```

   Replace the placeholder with the exact model identifier already installed
   locally. Freefall's CLI must be able to reach the corresponding local
   endpoint. Mitra checks the default loopback endpoint or an explicitly
   configured `FREEFALL_OLLAMA_BASE_URL`,
   `FREEFALL_LMSTUDIO_BASE_URL`, or `FREEFALL_VLLM_BASE_URL`.

## Mitra commands

- `computer help` — show usage and privacy requirements.
- `computer preview notepad.exe find the Save button` — dry-run; posts no
  keyboard or mouse input.
- `computer run notepad.exe type a short note into the document` — explicit
  live execution; Freefall's own safety gate may ask for confirmation.

The app name is included as context in the task prompt; it is not an enforced
capture boundary. Freefall may still ask for consent before sending screen
frames to the selected provider. The adapter never auto-accepts that prompt.

## Limits

- The adapter is Windows-only. macOS/Linux support is not claimed.
- Real Windows integration cannot be verified in GitHub's Linux CI runner;
  testing on a Windows machine with the official preview and a local vision
  model remains necessary.
- Freefall's Windows preview may change CLI behavior. If its CLI differs from
  the documented README commands, Mitra fails with the CLI error rather than
  silently switching to another execution path.
- No screen frames, task transcripts or model outputs are persisted by Mitra.
