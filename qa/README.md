# Mitra QA Console

A dependency-free browser dashboard for recording **manual Android device tests**. It is deliberately not an Android emulator or a simulated speech pipeline.

## Run locally

From the repository root:

```sh
python3 -m http.server 8000 --bind 0.0.0.0 --directory qa
```

Open the preview URL shown by the server. The page uses only local HTML, CSS and JavaScript; it does not need a build step or a backend.

## What it does

- Provides installation, permission, offline speech, local AI, local feature, opt-in online and release-safety checklists.
- Saves device details, status and notes in this browser's `localStorage`.
- Exports/imports a JSON report and provides a print/PDF view.
- Links to the verified GitHub Actions run containing the signed release, reduced sideload and Play AAB artifacts.

The page cannot install an APK, access Android permissions, capture microphone audio, or run Sherpa/LiteRT models. Mark a check passed only after observing it on the physical device. CI evidence is separate from manual device evidence.

## Checks

```sh
node --check qa/app.js
node --test tests/qa_ui.test.js
python -m pytest -q tests/test_qa_ui.py
```
