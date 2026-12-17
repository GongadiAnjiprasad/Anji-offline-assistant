import subprocess

import pytest

from anji_core.assistant import MitraAssistant
from anji_core.freefall_bridge import FreefallBridge, FreefallUnavailable


def _which(name):
    return f"C:/tools/{name}.exe"


def test_freefall_bridge_is_disabled_off_windows():
    bridge = FreefallBridge(platform="posix", environ={"MITRA_FREEFALL_PROVIDER": "ollama:qwen2.5:7b"})
    with pytest.raises(FreefallUnavailable, match="Windows-only"):
        bridge.run_task("open a note", "notepad.exe")


def test_preview_is_private_dry_run_and_uses_local_brain():
    calls = {}
    def runner(command, **kwargs):
        calls["command"] = command
        calls["kwargs"] = kwargs
        return subprocess.CompletedProcess(command, 0, stdout="Dry run complete", stderr="")

    bridge = FreefallBridge(
        runner=runner, which=_which, platform="nt",
        environ={"MITRA_FREEFALL_PROVIDER": "ollama:qwen2.5:7b"},
    )
    report = bridge.run_task("show the Save button", "notepad.exe", "dry-run")
    assert report == "Dry run complete"
    command = calls["command"]
    assert command[command.index("--mode") + 1] == "dry-run"
    assert command[command.index("--private") + 1] == "notepad.exe"
    assert command[command.index("--brain") + 1] == "ws://127.0.0.1:8765/v1/session"
    assert calls["kwargs"]["timeout"] == 130


def test_background_execution_is_only_selected_by_explicit_run_command(monkeypatch, tmp_path):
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
        "mode": "background",
    }


def test_hosted_models_are_blocked():
    bridge = FreefallBridge(
        which=_which, platform="nt",
        environ={"MITRA_FREEFALL_PROVIDER": "openrouter:some-model"},
    )
    with pytest.raises(FreefallUnavailable, match="Hosted providers are blocked"):
        bridge.run_task("inspect the app", "notepad.exe")


def test_remote_local_model_endpoint_is_blocked():
    bridge = FreefallBridge(
        which=_which, platform="nt",
        environ={
            "MITRA_FREEFALL_PROVIDER": "ollama:qwen2.5:7b",
            "FREEFALL_OLLAMA_BASE_URL": "https://example.com/v1",
        },
    )
    with pytest.raises(FreefallUnavailable, match="not loopback"):
        bridge.run_task("inspect the app", "notepad.exe")


def test_invalid_target_and_mode_are_rejected_before_execution():
    bridge = FreefallBridge(
        which=_which, platform="nt",
        environ={"MITRA_FREEFALL_PROVIDER": "ollama:qwen2.5:7b"},
    )
    with pytest.raises(FreefallUnavailable, match="executable name"):
        bridge.run_task("inspect", "../notepad.exe")
    with pytest.raises(FreefallUnavailable, match="Supported modes"):
        bridge.run_task("inspect", "notepad.exe", "drive")


def test_timeout_is_bounded():
    def timeout(*args, **kwargs):
        raise subprocess.TimeoutExpired(args[0], kwargs["timeout"])
    bridge = FreefallBridge(
        runner=timeout, which=_which, platform="nt",
        environ={"MITRA_FREEFALL_PROVIDER": "ollama:qwen2.5:7b"},
    )
    with pytest.raises(FreefallUnavailable, match="130-second"):
        bridge.run_task("inspect the app", "notepad.exe")
