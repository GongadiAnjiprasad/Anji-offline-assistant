# Troubleshooting

## `Post "http://127.0.0.1:24180/v1internal:loadCodeAssist": dial tcp 127.0.0.1:24180: connectex: No connection could be made because the target machine actively refused it`

This error is **not from Mitra**. Mitra (this repository) never uses port `24180`
and never calls `v1internal:loadCodeAssist`:

- Android: bundled local models (LiteRT-LM, Sherpa-ONNX ASR/TTS/KWS), no network.
- Windows desktop (`desktop/main.py`): text mode works fully offline. The only
  optional local endpoint is Ollama on `http://127.0.0.1:11434`, and only when
  you explicitly set `MITRA_AGENT_MODEL` or `MITRA_EMBEDDING_MODEL`.

Port `24180` is the local gateway used by **Google Antigravity with the
`agy-byom` plugin** ("bring your own model"). That plugin listens on
`127.0.0.1:24180` by default and redirects Antigravity's Code Assist endpoint
(`CLOUD_CODE_URL` / `GOOGLE_GEMINI_BASE_URL` / `AICODE_ENDPOINT_URL`) to the
gateway. "Actively refused" (Windows `connectex`) simply means: Antigravity
tried to connect, but **nothing is listening on 24180** — the gateway crashed,
was never started, or was killed when the installer/terminal shell that spawned
it closed (a documented Windows Job-Object/startup-race bug in agy-byom).

### Diagnose first (read-only)

Run on Windows (PowerShell or Command Prompt). **Run each line separately**
— press Enter after each one. Do not paste markdown link brackets
(`[url](url)`) into the terminal; type the plain URL:

```powershell
netstat -ano | findstr ":24180"
```

```powershell
curl.exe -v http://127.0.0.1:24180/healthz
```

```powershell
tasklist | findstr /I "agy antigravity language_server"
```

If the first command prints nothing, nothing is listening on port 24180
(that is the "actively refused" cause). If you paste both commands onto a
single line, `findstr` will complain it "Cannot open curl.exe" — that just
means the commands ran together; re-run them one at a time.

Or run the bundled read-only script (checks ports 24180 + 11434, the relevant
env vars, and health endpoints; it changes nothing):

```powershell
powershell -ExecutionPolicy Bypass -File scripts\diagnose-windows-ports.ps1
```

### Fix A — you use agy-byom / BYOM models in Antigravity

Restart the gateway, then restart Antigravity *after* the gateway is healthy
(Antigravity reads the endpoint when its language server starts, so a running
Antigravity keeps pointing at the dead port until it is fully quit):

```powershell
npx.cmd -y agy-byom@latest install
agy-byom verify
agy-byom doctor
```

If `verify`/`doctor` still report the gateway down, also try:

```powershell
agy-byom fix
curl.exe http://127.0.0.1:24180/healthz
```

Only reopen Antigravity once `curl.exe .../healthz` succeeds. Update to the
latest agy-byom release — newer builds wait for the gateway to bind the port
during install/restart and survive the spawning shell exiting. Avoid starting
the gateway from an IDE-integrated terminal that kills child processes when
the terminal closes; use a normal PowerShell/Command Prompt window or the
installed background service.

Note: a `401 Unauthorized` response from `POST /v1internal:loadCodeAssist`
with no auth token actually means the gateway route *is* working and reached
upstream — it is not this connection-refused error.

### Fix B — you do NOT use agy-byom (go back to Antigravity defaults, permanently)

If Antigravity should never ask the localhost gateway again, remove the
gateway itself — deleting only the env vars is not enough while its
Windows autostart entry (`agy-byom serve --supervise` under the user Run
key) is still present, because a running gateway rewrites those vars:

1. Uninstall the gateway/service and its settings (this also removes the
   user env vars it wrote):

```powershell
agy-byom uninstall
```

   If PowerShell says `agy-byom` is not recognized, it is not installed
   (or not on PATH) — skip to step 2, the manual cleanup is enough.
   Do not use `--purge` unless you also want its vault/config deleted.

2. Remove any stale user env vars that point Antigravity at the dead local
   gateway (`GEMINI_API_KEY=agy-byom-local` is the installer's placeholder
   when no real key was set; remove it too if it has exactly that value,
   and remove `SSL_CERT_FILE` only if it points at an agy-byom
   `ca-bundle.pem`), then **fully close and reopen** your terminal and
   Antigravity — Antigravity reads `HKCU\Environment` only when it starts.
   If it still tries `127.0.0.1:24180` once, restart Windows once so every
   app drops the old environment, then reopen Antigravity:

```powershell
[Environment]::GetEnvironmentVariable("CLOUD_CODE_URL", "User")
[Environment]::GetEnvironmentVariable("GOOGLE_GEMINI_BASE_URL", "User")
[Environment]::GetEnvironmentVariable("AICODE_ENDPOINT_URL", "User")

[Environment]::SetEnvironmentVariable("CLOUD_CODE_URL", $null, "User")
[Environment]::SetEnvironmentVariable("GOOGLE_GEMINI_BASE_URL", $null, "User")
[Environment]::SetEnvironmentVariable("AICODE_ENDPOINT_URL", $null, "User")
```

`GEMINI_API_KEY` may be left behind by a half-finished install; if you are not
using BYOM, remove it the same way. Do **not** use Fix B if you want BYOM
models in Antigravity — use Fix A instead.

### Don't confuse it with Mitra/Ollama (port 11434)

If Mitra itself prints `Local Ollama agent request failed` or
`Local Ollama embedding request failed`, that is the separate Ollama port
(`11434`), never `24180`. Fix: start the Ollama app (Windows system tray icon,
or `ollama serve`), confirm `curl.exe http://127.0.0.1:11434/api/tags`, pull/set
`MITRA_AGENT_MODEL` / `MITRA_EMBEDDING_MODEL`, and retry. With those variables
unset, Mitra desktop runs in plain offline text mode and needs no server at all.

Uninstalling Ollama does **not** fix or start the `24180` gateway — they are
independent local services. Without Ollama, Mitra desktop still works in
plain offline text mode; only its optional Ollama agent/embeddings are
unavailable, because the current desktop agent uses Ollama's `/api/chat` and
`/api/embed` formats.

### "Ollama uninstalled, only FreeLLMAPI is present"

FreeLLMAPI is a separate local OpenAI-compatible router. It does not replace
the agy-byom gateway. If you want FreeLLMAPI models inside Antigravity, the
chain is:

```
Antigravity -> agy-byom gateway (127.0.0.1:24180) -> FreeLLMAPI -> providers
```

A `Connection refused` from `curl.exe http://127.0.0.1:24180/healthz`
(confirmed symptom: `curl: (7) Failed to connect to 127.0.0.1:24180`)
means the middle link — the gateway — is down, regardless of Ollama or
FreeLLMAPI.

FreeLLMAPI endpoints (pick the one your install actually listens on):

- Windows desktop app: `http://127.0.0.1:31415/v1` (dashboard at
  `http://127.0.0.1:31415`).
- Self-hosted server: `http://localhost:3001/v1` (dashboard at
  `http://localhost:3001`).

Check which one is listening (one command at a time):

```powershell
netstat -ano | findstr ":31415"
```

```powershell
netstat -ano | findstr ":3001"
```

Then choose:

- **Normal Antigravity only** (no BYOM models): use Fix B above — remove
  `CLOUD_CODE_URL` / `GOOGLE_GEMINI_BASE_URL` / `AICODE_ENDPOINT_URL`, fully
  close and reopen Antigravity. FreeLLMAPI keeps working separately for
  OpenAI-compatible tools.
- **FreeLLMAPI models in Antigravity**: use Fix A — install/start agy-byom,
  confirm `http://127.0.0.1:24180/healthz` responds, add FreeLLMAPI in the
  BYOM Studio as an OpenAI-compatible provider with the base URL above and
  your FreeLLMAPI unified key (from its dashboard Keys page / tray popover —
  never paste that key into chat or logs), then fully quit and reopen
  Antigravity.

Note: FreeLLMAPI (`/v1/chat/completions`, `/v1/embeddings`) is **not** a
drop-in replacement for the current Mitra desktop Ollama agent
(`/api/chat`, `/api/embed`). Mitra text mode needs no server either way.
