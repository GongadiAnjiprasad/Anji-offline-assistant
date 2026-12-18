"""Windows-only, local speech adapter backed by the installed System.Speech stack.

No Python speech package, cloud API, model download, or network service is used.
The recognizer/voice language and availability depend on Windows speech components
installed on the user's PC.
"""
from __future__ import annotations

import os
import subprocess


class WindowsSpeechUnavailable(RuntimeError):
    """Raised when Windows local speech components are unavailable."""


class WindowsSpeech:
    def __init__(self, powershell: str = "powershell.exe") -> None:
        if os.name != "nt":
            raise WindowsSpeechUnavailable("Windows local speech is available only on Windows.")
        self.powershell = powershell

    def _run(self, script: str, *, stdin: str = "", timeout: float = 15.0) -> str:
        try:
            result = subprocess.run(
                [self.powershell, "-NoLogo", "-NoProfile", "-NonInteractive", "-Command", script],
                input=stdin,
                capture_output=True,
                text=True,
                encoding="utf-8",
                errors="replace",
                timeout=timeout,
                check=False,
                creationflags=getattr(subprocess, "CREATE_NO_WINDOW", 0),
            )
        except (OSError, subprocess.TimeoutExpired) as exc:
            raise WindowsSpeechUnavailable(f"Windows speech process failed: {exc}") from exc
        if result.returncode != 0:
            detail = result.stderr.strip() or result.stdout.strip() or "System.Speech failed"
            raise WindowsSpeechUnavailable(detail[-800:])
        return result.stdout.strip()

    def wait_for_wake_word(self, timeout_seconds: float = 3.0) -> bool:
        """Listen for the exact Hey Mitra phrase using a constrained local grammar."""
        timeout_seconds = min(max(float(timeout_seconds), 1.0), 15.0)
        script = r"""
Add-Type -AssemblyName System.Speech
$recognizer = New-Object System.Speech.Recognition.SpeechRecognitionEngine
try {
    $recognizer.SetInputToDefaultAudioDevice()
    $choices = New-Object System.Speech.Recognition.Choices
    $choices.Add("Hey Mitra")
    $builder = New-Object System.Speech.Recognition.GrammarBuilder
    $builder.Append($choices)
    $grammar = New-Object System.Speech.Recognition.Grammar($builder)
    $grammar.Name = "MitraWakePhrase"
    $recognizer.LoadGrammar($grammar)
    $result = $recognizer.Recognize([TimeSpan]::FromSeconds(__TIMEOUT__))
    if ($null -ne $result -and $result.Confidence -ge 0.55) {
        [Console]::Out.Write("WAKE")
    }
} finally {
    $recognizer.Dispose()
}
""".replace("__TIMEOUT__", str(timeout_seconds))
        return self._run(script, timeout=timeout_seconds + 8.0) == "WAKE"

    def listen_once(self, timeout_seconds: float = 8.0) -> str:
        """Listen once using the installed offline Windows recognizer."""
        timeout_seconds = min(max(float(timeout_seconds), 1.0), 30.0)
        script = r"""
Add-Type -AssemblyName System.Speech
$recognizer = New-Object System.Speech.Recognition.SpeechRecognitionEngine
try {
    $recognizer.SetInputToDefaultAudioDevice()
    $recognizer.LoadGrammar((New-Object System.Speech.Recognition.DictationGrammar))
    $result = $recognizer.Recognize([TimeSpan]::FromSeconds(__TIMEOUT__))
    if ($null -ne $result) { [Console]::Out.Write($result.Text) }
} finally {
    $recognizer.Dispose()
}
""".replace("__TIMEOUT__", str(timeout_seconds))
        return self._run(script, timeout=timeout_seconds + 8.0)

    def speak(self, text: str) -> None:
        """Speak with a locally installed Windows voice."""
        value = text.strip()
        if not value:
            return
        script = r"""
Add-Type -AssemblyName System.Speech
$synth = New-Object System.Speech.Synthesis.SpeechSynthesizer
try {
    $synth.SetOutputToDefaultAudioDevice()
    $text = [Console]::In.ReadToEnd()
    $synth.Speak($text)
} finally {
    $synth.Dispose()
}
"""
        self._run(script, stdin=value, timeout=90.0)
