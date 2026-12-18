import subprocess

import pytest

from anji_core.windows_actions import WindowsActions, WindowsActionUnavailable
from anji_core.assistant import MitraAssistant


def test_windows_app_launcher_uses_allowlisted_executable_without_shell():
    calls = []
    actions = WindowsActions(platform="nt", popen=lambda command, **kwargs: calls.append((command, kwargs)))
    assert actions.open_app("Calculator") == "Opened calculator."
    assert calls == [(["calc.exe"], {"close_fds": True})]


def test_windows_settings_uses_windows_settings_uri():
    opened = []
    actions = WindowsActions(platform="nt", startfile=opened.append)
    assert actions.open_app("settings") == "Opened Windows Settings."
    assert opened == ["ms-settings:"]


def test_windows_app_launcher_rejects_arbitrary_commands_and_paths():
    actions = WindowsActions(platform="nt", popen=lambda *args, **kwargs: pytest.fail("must not launch"))
    with pytest.raises(WindowsActionUnavailable, match="safe launch list"):
        actions.open_app("powershell.exe -Command whoami")
    with pytest.raises(WindowsActionUnavailable, match="safe launch list"):
        actions.open_app("C:\\Users\\Anji\\anything.exe")


def test_windows_app_launcher_refuses_non_windows_platform():
    actions = WindowsActions(platform="posix")
    with pytest.raises(WindowsActionUnavailable, match="only on Windows"):
        actions.open_app("notepad")


def test_desktop_assistant_routes_allowlisted_app_launches(tmp_path):
    class FakeActions:
        def open_app(self, name):
            return f"FAKE OPEN: {name}"

    assistant = MitraAssistant(tmp_path / "memory.json")
    assistant.windows_actions = FakeActions()
    reply = assistant.handle("open notepad")
    assert reply.intent == "open_app"
    assert reply.response == "FAKE OPEN: notepad"


def test_desktop_assistant_reports_unsupported_windows_app_action(tmp_path):
    class FakeActions:
        def open_app(self, name):
            raise WindowsActionUnavailable("not available")

    assistant = MitraAssistant(tmp_path / "memory.json")
    assistant.windows_actions = FakeActions()
    reply = assistant.handle("open settings")
    assert reply.intent == "open_app_unavailable"
    assert reply.response == "not available"
