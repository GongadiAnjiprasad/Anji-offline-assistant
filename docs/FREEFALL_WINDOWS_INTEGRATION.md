# Freefall computer-use integration for Mitra (Windows)

Mitra now has an optional adapter for the native Freefall Windows client. This
is an integration, not a vendored copy: Freefall remains separately installed
and retains its own screen capture, UI Automation, command executor and safety
gate. Upstream project: https://github.com/walidboulanouar/freefall (MIT).

## Safety and privacy

- Mitra does not install or start Freefall automatically.
- Capture is always scoped to one executable selected in the command
  (Freefall `--private APP`); Mitra never requests whole-screen capture.
- The default command is a dry run. It plans and reports but does not inject
  keyboard or mouse input.
- Actual input requires the explicit `computer run APP.exe ...` command and
  uses Freefall's `background` mode. Freefall's own safety gate and
  confirmation rules remain in force.
- Drive mode is deliberately not exposed. Freefall's Windows client documents
  it as unavailable pending a consent UI.
- Mitra accepts only local Ollama, LM Studio or vLLM provider specs and checks
  that the configured model endpoint is loopback. Hosted providers and remote
  endpoints are rejected. No API keys are requested or stored by this adapter.
- The brain must be started manually so screen/model processing is never
  silently activated by Mitra.

## Setup

1. Install Freefall's Windows brain and `freefall-windows` client from its
   official project/release instructions. The Windows client is a preview.
2. Install and start a local model server (Ollama, LM Studio or vLLM) and make
   sure the selected model is already available locally.
3. Choose a model that is already installed locally. In a PowerShell window,
   set a variable for the brain and start it:

   ```powershell
   $provider = "ollama:YOUR_VISION_TOOL_MODEL"
   freefall serve --host 127.0.0.1 --port 8765 --provider $provider --decider local
   ```

   Replace the placeholder with the exact model ID that is installed locally and supports both vision and tool use in Freefall. If
   Freefall's user config or `FREEFALL_OLLAMA_BASE_URL` points to a non-loopback
   host, Mitra refuses to connect. Use Freefall's default user config path
   (`~/.config/freefall/config.toml`); custom `--config` paths are not
   supported by the Mitra adapter because it cannot verify their endpoint.
4. In a separate PowerShell window, set the same provider for Mitra and start
   the desktop assistant:

   ```powershell
   $env:MITRA_FREEFALL_PROVIDER = "ollama:YOUR_VISION_TOOL_MODEL"
   python desktop/main.py
   ```

   Environment variables are per process tree, so set this variable in the
   terminal where Mitra itself is launched.

## Mitra commands

- `computer help` — show usage.
- `computer preview notepad.exe find the Save button` — dry-run, no input.
- `computer guide notepad.exe point out the title bar` — guide mode, no input.
- `computer run notepad.exe type a short note into the document` — explicit
  background action in that app; Freefall may still request confirmation.

The app argument must be the executable name (for example `notepad.exe`),
not a window title or a path. The brain listens only on loopback port 8765.
Each task is capped at 120 seconds (130-second process timeout).

## Limits

- This adapter is Windows-only and requires Freefall's separate native client
  and brain to be installed. It does not make Mitra's Android app control a PC.
- The local model must support vision and tool use as required by Freefall.
  Mitra cannot confirm the model's capabilities before a task is attempted.
- The Freefall Windows client and its background automation remain preview
  software. Real Windows desktop testing is still required.
- No screen capture, task transcript or model output is persisted by Mitra.
