from anji_core.commands import handle_text

def test_help_english():
    assert handle_text("help").intent == "help"

def test_help_telugu_transliteration():
    assert handle_text("sahayam").intent == "help"

def test_remember_english_and_telugu():
    assert handle_text("remember buy milk").action == "remember:buy milk"
    assert handle_text("gurthupettuko call amma").action == "remember:call amma"

def test_empty_and_unknown_are_safe():
    assert handle_text("   ").intent == "empty"
    assert handle_text("play a song").intent == "unknown"
