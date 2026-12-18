import subprocess

import pytest

from anji_core.assistant import MitraAssistant
from anji_core.freefall_bridge import FreefallBridge, FreefallUnavailable


def _which(name):
    return f"C:/tools/{name}.exe"


def _env(**extra):
    return {
        "MITRA_FREEFALL_PROVIDER": "ollama:qwen2.5vl:7b",
        "MITRA_FREEFALL_ALLOW_WHOLE_SCREEN": "1",
        **extra,
    }


def test_freefall_bridge_is_disabled_off_windows():
    bridge = FreefallBridge(platform="posix", environ=_env())
    with pytest.raises(FreefallUnavailable, match="Windows-only"):
        bridge.run_task("open a note", "notepad.exe")


def test_preview_uses_documented_cli_and_local_brain():
    calls = {}

    def runner(command, **kwargs):
        calls["command"] = command
        calls["kwargs"] = kwargs
        return subprocess.CompletedProcess(command, 0, stdout="Dry run complete", stderr="")

    bridge = FreefallBridge(runner=runner, which=_which, platform="nt", environ=_env())
    report = bridge.run_task("show the Save button", "notepad.exe", "dry-run")
    assert report == "Dry run complete"
    command = calls["command"]
    assert command[:3] == ["C:/tools/freefall.exe", "run", "--dry-run"]
    assert command[command.index("--provider") + 1] == "ollama:qwen2.5vl:7b"
    assert command[command.index("--decider") + 1] == "local"
    assert command[command.index("--text") + 1] == "In the notepad.exe application: show the Save button"
    assert calls["kwargs"]["timeout"] == 130


def test_live_execution_requires_explicit_run_command(monkeypatch, tmp_path):
    assistant = MitraAssistant(tmp_path / "memory.json")
    captured = {}

    def run_task(task, app, mode):
        captured.update(task=task, app=app, mode=mode)
        return "task finished"

    monkeypatch.setattr(assistant.freefall, "run_task", run_task)
    preview = assistant.handle("computer preview notepad.exe show the current document")
    assert preview.intent == "computer_task"
    assert captured["mode"] == "dry-run"

    live = assistant.handle("computer run notepad.exe type hello into the document")
    assert live.intent == "computer_task"
    assert captured == {
        "task": "type hello into the document",
        "app": "notepad.exe",
        "mode": "live",
    }


def test_whole_screen_capture_requires_explicit_opt_in():
    bridge = FreefallBridge(
        which=_which,
        platform="nt",
        environ={"MITRA_FREEFALL_PROVIDER": "ollama:qwen2.5vl:7b"},
    )
    with pytest.raises(FreefallUnavailable, match="whole screen"):
        bridge.run_task("inspect the app", "notepad.exe")


def test_hosted_models_are_blocked():
    bridge = FreefallBridge(
        which=_which,
        platform="nt",
        environ={
            "MITRA_FREEFALL_PROVIDER": "openrouter:some-model",
            "MITRA_FREEFALL_ALLOW_WHOLE_SCREEN": "1",
        },
    )
    with pytest.raises(FreefallUnavailable, match="Hosted providers are blocked"):
        bridge.run_task("inspect the app", "notepad.exe")


def test_remote_local_model_endpoint_is_blocked():
    bridge = FreefallBridge(
        which=_which,
        platform="nt",
        environ=_env(FREEFALL_OLLAMA_BASE_URL="https://example.com/v1"),
    )
    with pytest.raises(FreefallUnavailable, match="not loopback"):
        bridge.run_task("inspect the app", "notepad.exe")


def test_invalid_target_and_mode_are_rejected_before_execution():
    bridge = FreefallBridge(which=_which, platform="nt", environ=_env())
    with pytest.raises(FreefallUnavailable, match="executable name"):
        bridge.run_task("inspect", "../notepad.exe")
    with pytest.raises(FreefallUnavailable, match="Supported modes"):
        bridge.run_task("inspect", "notepad.exe", "guide")


def test_timeout_is_bounded():
    def timeout(*args, **kwargs):
        raise subprocess.TimeoutExpired(args[0], kwargs["timeout"])

    bridge = FreefallBridge(
        runner=timeout,
        which=_which,
        platform="nt",
        environ=_env(),
    )
    with pytest.raises(FreefallUnavailable, match="130-second"):
        bridge.run_task("inspect the app", "notepad.exe")
