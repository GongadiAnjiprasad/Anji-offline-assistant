from anji_core.assistant import MitraAssistant


def test_desktop_memory_persists_and_can_be_recalled(tmp_path):
    path = tmp_path / "mitra" / "memory.json"
    assistant = MitraAssistant(path)
    saved = assistant.handle("remember call amma tomorrow")
    assert saved.intent == "remember"
    assert "call amma tomorrow" in saved.response

    restarted = MitraAssistant(path)
    recalled = restarted.handle("show memories")
    assert recalled.intent == "memory_list"
    assert "call amma tomorrow" in recalled.response


def test_desktop_memory_can_be_cleared(tmp_path):
    assistant = MitraAssistant(tmp_path / "memory.json")
    assistant.handle("remember private note")
    cleared = assistant.handle("clear memories")
    assert cleared.intent == "memory_clear"
    assert assistant.handle("show memories").intent == "memory_empty"


def test_desktop_empty_and_help_are_safe(tmp_path):
    assistant = MitraAssistant(tmp_path / "memory.json")
    assert assistant.handle("  ").intent == "empty"
    assert assistant.handle("help").intent == "help"
