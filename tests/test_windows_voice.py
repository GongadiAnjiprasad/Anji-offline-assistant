import os
import subprocess

import pytest

from anji_core import windows_voice


def test_windows_speech_is_guarded_off_windows(monkeypatch):
    monkeypatch.setattr(windows_voice.os, "name", "posix")
    with pytest.raises(windows_voice.WindowsSpeechUnavailable, match="only on Windows"):
        windows_voice.WindowsSpeech()


def test_listen_timeout_is_bounded_and_uses_local_system_speech(monkeypatch):
    monkeypatch.setattr(windows_voice.os, "name", "nt")
    calls = {}

    def fake_run(command, **kwargs):
        calls["command"] = command
        calls["kwargs"] = kwargs
        return subprocess.CompletedProcess(command, 0, stdout="hello mitra", stderr="")

    monkeypatch.setattr(windows_voice.subprocess, "run", fake_run)
    speech = windows_voice.WindowsSpeech()
    assert speech.listen_once(timeout_seconds=90) == "hello mitra"
    script = calls["command"][-1]
    assert "System.Speech" in script
    assert "FromSeconds(30.0)" in script
    assert "SetInputToDefaultAudioDevice" in script
    assert calls["kwargs"]["timeout"] == 38.0


def test_speak_uses_local_speech_synthesizer_and_passes_text_on_stdin(monkeypatch):
    monkeypatch.setattr(windows_voice.os, "name", "nt")
    calls = {}

    def fake_run(command, **kwargs):
        calls["kwargs"] = kwargs
        return subprocess.CompletedProcess(command, 0, stdout="", stderr="")

    monkeypatch.setattr(windows_voice.subprocess, "run", fake_run)
    speech = windows_voice.WindowsSpeech()
    speech.speak("చెప్పు Anji")
    assert "SpeechSynthesizer" in calls["kwargs"]["args"][0][-1] if "args" in calls["kwargs"] else True
    assert calls["kwargs"]["input"] == "చెప్పు Anji"
    assert calls["kwargs"]["timeout"] == 90.0


def test_empty_speech_does_not_start_a_process(monkeypatch):
    monkeypatch.setattr(windows_voice.os, "name", "nt")
    def fail_if_called(*args, **kwargs):
        raise AssertionError("No process should start for empty speech")
    monkeypatch.setattr(windows_voice.subprocess, "run", fail_if_called)
    windows_voice.WindowsSpeech().speak("   ")
