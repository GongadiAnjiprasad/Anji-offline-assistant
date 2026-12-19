from anji_core.assistant import MitraAssistant
from anji_core.memory import LocalMemory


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


def test_desktop_memory_search_supports_telugu_transliteration_synonyms(tmp_path):
    assistant = MitraAssistant(tmp_path / "memory.json")
    assistant.handle("remember I was looking for a job in Hyderabad")
    assistant.handle("remember my wedding video editing project")
    result = assistant.handle("search memory about udyogam")
    assert result.intent == "memory_search"
    assert "job in Hyderabad" in result.response
    assert "wedding video" not in result.response


def test_desktop_memory_search_does_not_return_unrelated_notes(tmp_path):
    memory = LocalMemory(tmp_path / "memory.json")
    memory.add("phone battery status")
    memory.add("career plan and salary")
    assert [item["text"] for item in memory.search("job income")] == ["career plan and salary"]
    assert memory.search("unknown astronomy topic") == []


def test_desktop_memory_search_handles_empty_query(tmp_path):
    assistant = MitraAssistant(tmp_path / "memory.json")
    assistant.handle("remember project timeline")
    assert assistant.handle("search memory about").intent == "memory_search"


def test_desktop_empty_and_help_are_safe(tmp_path):
    assistant = MitraAssistant(tmp_path / "memory.json")
    assert assistant.handle("  ").intent == "empty"
    assert assistant.handle("help").intent == "help"


def test_desktop_conversation_uses_friendly_greeting(tmp_path):
    assistant = MitraAssistant(tmp_path / "memory.json")
    reply = assistant.handle("hello")
    assert reply.intent == "friendly_greeting"
    assert "Anji" in reply.response


def test_desktop_conversation_responds_supportively_to_explicit_distress(tmp_path):
    assistant = MitraAssistant(tmp_path / "memory.json")
    reply = assistant.handle("I'm tired")
    assert reply.intent == "supportive"
    assert "take it easy" in reply.response


def test_desktop_playful_teasing_is_explicit_and_respectful(tmp_path):
    assistant = MitraAssistant(tmp_path / "memory.json")
    playful = assistant.handle("tease me")
    assert playful.intent == "playful"
    assert "సరదా" in playful.response

    serious = assistant.handle("I'm sad 😂")
    assert serious.intent == "supportive"


def test_conversation_follow_up_preserves_playful_context(tmp_path):
    assistant = MitraAssistant(tmp_path / "memory.json")
    assert assistant.handle("tease me").intent == "playful"
    follow_up = assistant.handle("inka cheppu")
    assert follow_up.intent == "playful"
    assert "ఆపమంటే" in follow_up.response


def test_conversation_follow_up_preserves_supportive_context(tmp_path):
    assistant = MitraAssistant(tmp_path / "memory.json")
    assert assistant.handle("I'm worried").intent == "supportive"
    follow_up = assistant.handle("inka cheppu")
    assert follow_up.intent == "supportive"
    assert "నేను వింటున్నాను" in follow_up.response


def test_laughter_alone_does_not_trigger_personal_teasing(tmp_path):
    assistant = MitraAssistant(tmp_path / "memory.json")
    reply = assistant.handle("haha")
    assert reply.intent == "friendly"
    assert reply.intent != "playful"


def test_tenglish_distress_cues_take_priority_over_laughter(tmp_path):
    assistant = MitraAssistant(tmp_path / "memory.json")
    for phrase in ("naaku tension ga undi 😂", "badha ga undi", "baagoledu"):
        reply = assistant.handle(phrase)
        assert reply.intent == "supportive"


def test_tenglish_tired_and_playful_requests_are_recognized(tmp_path):
    assistant = MitraAssistant(tmp_path / "memory.json")
    assert assistant.handle("nenu alisipoya").intent == "supportive"
    assert assistant.handle("aatapattinchu").intent == "playful"


def test_help_command_ends_previous_short_conversation_thread(tmp_path):
    assistant = MitraAssistant(tmp_path / "memory.json")
    assert assistant.handle("tease me").intent == "playful"
    assert assistant.handle("help").intent == "help"
    assert assistant.handle("inka cheppu").intent != "playful"


def test_memory_command_ends_previous_short_conversation_thread(tmp_path):
    assistant = MitraAssistant(tmp_path / "memory.json")
    assistant.handle("tease me")
    assert assistant.handle("show memories").intent == "memory_empty"
    assert assistant.handle("inka cheppu").intent != "playful"


def test_memory_search_supports_telugu_script_synonyms(tmp_path):
    assistant = MitraAssistant(tmp_path / "memory.json")
    assistant.handle("remember I was searching for a job in Hyderabad")
    assistant.handle("remember our wedding video project")
    result = assistant.handle("search memory about ఉద్యోగం")
    assert result.intent == "memory_search"
    assert "job in Hyderabad" in result.response
    assert "wedding video" not in result.response



def test_desktop_modes_persist_and_silent_disables_speech(tmp_path):
    prefs = tmp_path / "prefs.json"
    assistant = MitraAssistant(tmp_path / "memory.json", preferences_path=prefs)
    changed = assistant.handle("mode silent")
    assert changed.intent == "mode"
    assert assistant.mode == "silent"
    assert assistant.speech_enabled is False
    restarted = MitraAssistant(tmp_path / "memory.json", preferences_path=prefs)
    assert restarted.mode == "silent"


def test_desktop_focus_mode_avoids_playful_reply(tmp_path):
    assistant = MitraAssistant(tmp_path / "memory.json")
    assistant.handle("mode focus")
    reply = assistant.handle("tease me")
    assert reply.intent == "focus"
    assert "stay with the task" in reply.response


def test_desktop_driving_mode_blocks_live_computer_control(tmp_path):
    assistant = MitraAssistant(tmp_path / "memory.json")
    assistant.handle("mode driving")
    reply = assistant.handle("computer run notepad.exe type hello")
    assert reply.intent == "computer_blocked"
    assert "blocks live computer control" in reply.response


def test_desktop_learning_mode_expands_help(tmp_path):
    assistant = MitraAssistant(tmp_path / "memory.json")
    assistant.handle("mode learning")
    reply = assistant.handle("help")
    assert "Learning mode:" in reply.response



def test_desktop_assistant_name_change_persists_across_restart(tmp_path):
    memory = tmp_path / "memory.json"
    preferences = tmp_path / "preferences.json"
    assistant = MitraAssistant(memory, preferences_path=preferences)

    renamed = assistant.handle("From now on your name is Alex")
    assert renamed.intent == "assistant_renamed"
    assert "call me Alex" in renamed.response
    assert MitraAssistant(memory, preferences_path=preferences).assistant_name == "Alex"


def test_desktop_assistant_name_change_supports_tenglish(tmp_path):
    assistant = MitraAssistant(tmp_path / "memory.json")
    renamed = assistant.handle("Inka nunchi nee peru Bujji")
    assert renamed.intent == "assistant_renamed"
    assert assistant.assistant_name == "Bujji"


def test_desktop_name_change_does_not_match_ordinary_inka_nunchi_phrase(tmp_path):
    assistant = MitraAssistant(tmp_path / "memory.json")
    reply = assistant.handle("Inka nunchi coffee tagudam")
    assert reply.intent != "assistant_renamed"
    assert assistant.assistant_name == "Mitra"


def test_mode_persistence_preserves_custom_assistant_name(tmp_path):
    memory = tmp_path / "memory.json"
    preferences = tmp_path / "preferences.json"
    assistant = MitraAssistant(memory, preferences_path=preferences)
    assistant.handle("your name is Alex")
    assistant.handle("mode focus")

    restarted = MitraAssistant(memory, preferences_path=preferences)
    assert restarted.assistant_name == "Alex"
    assert restarted.mode == "focus"
