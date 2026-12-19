import json
from unittest.mock import patch

import pytest

from anji_core.agent import LocalAgentUnavailable, OllamaToolAgent
from anji_core.assistant import MitraAssistant
from anji_core.memory import LocalMemory
from anji_core.windows_actions import WindowsActions


def test_agent_rejects_remote_endpoint(tmp_path):
    with pytest.raises(ValueError, match="loopback"):
        OllamaToolAgent("local-model", LocalMemory(tmp_path / "memory.json"),
                        base_url="https://example.com")


def test_agent_tools_are_allowlisted_and_memory_is_local(tmp_path):
    memory = LocalMemory(tmp_path / "memory.json")
    actions = WindowsActions(platform="nt", popen=lambda *_args, **_kwargs: None)
    agent = OllamaToolAgent("local-model", memory, windows_actions=actions)

    assert "Saved" in agent._call_tool("remember_note", {"text": "career plan"})
    assert "career plan" in agent._call_tool("search_memory", {"query": "career"})
    assert "Opened calculator" in agent._call_tool("open_allowed_app", {"app": "calculator"})
    assert "Rejected" in agent._call_tool("open_allowed_app", {"app": "powershell"})
    assert "unknown tool" in agent._call_tool("run_shell", {"command": "whoami"})


def test_agent_tool_loop_stays_on_loopback_and_finishes_after_tool_result(tmp_path):
    memory = LocalMemory(tmp_path / "memory.json")
    memory.add("I am looking for a job in Hyderabad")
    agent = OllamaToolAgent("local-model", memory)

    responses = [
        {"message": {"role": "assistant", "content": "", "tool_calls": [
            {"function": {"name": "search_memory", "arguments": {"query": "job"}}}
        ]}},
        {"message": {"role": "assistant", "content": "You saved a note about looking for a job in Hyderabad."}},
    ]

    class Response:
        def __init__(self, value):
            self.value = value

        def __enter__(self):
            return self

        def __exit__(self, *_):
            return False

        def read(self, _limit):
            return json.dumps(self.value).encode("utf-8")

    with patch("anji_core.agent.urlopen", side_effect=[Response(value) for value in responses]) as request:
        answer = agent.run("What did I save about my career?")
    assert "Hyderabad" in answer
    assert request.call_count == 2
    assert all(call.args[0].full_url.startswith("http://127.0.0.1:11434/") for call in request.call_args_list)


def test_agent_stops_at_tool_call_limit(tmp_path):
    memory = LocalMemory(tmp_path / "memory.json")
    agent = OllamaToolAgent("local-model", memory)

    class Response:
        def __init__(self):
            self.round = 0

        def __enter__(self):
            return self

        def __exit__(self, *_):
            return False

        def read(self, _limit):
            self.round += 1
            calls = [
                {"function": {"name": "get_local_time", "arguments": {"round": self.round, "slot": slot}}}
                for slot in range(2)
            ]
            return json.dumps({"message": {"role": "assistant", "content": "", "tool_calls": calls}}).encode("utf-8")

    with patch("anji_core.agent.urlopen", return_value=Response()):
        answer = agent.run("Do many local tool steps")
    assert "safety limit" in answer


def test_desktop_assistant_routes_unknown_requests_to_configured_local_agent(tmp_path):
    assistant = MitraAssistant(tmp_path / "memory.json")
    class FakeAgent:
        model = "local-test-model"

        def run(self, goal):
            return "Local agent handled: " + goal

    assistant.agent = FakeAgent()
    result = assistant.handle("Explain my project plan")
    assert result.intent == "agent"
    assert "project plan" in result.response


def test_desktop_assistant_reports_agent_configuration_state(tmp_path):
    assistant = MitraAssistant(tmp_path / "memory.json")
    assistant.agent = None
    result = assistant.handle("agent status")
    assert result.intent == "agent_status"
    assert "not configured" in result.response


def test_windows_agent_does_not_repeat_a_mutating_tool_call(tmp_path):
    memory = LocalMemory(tmp_path / "memory.json")
    agent = OllamaToolAgent("local-model", memory)
    repeated = {"message": {"role": "assistant", "content": "", "tool_calls": [
        {"function": {"name": "remember_note", "arguments": {"text": "one saved note"}}}
    ]}}

    class Response:
        def __enter__(self):
            return self

        def __exit__(self, *_):
            return False

        def read(self, _limit):
            return json.dumps(repeated).encode("utf-8")

    with patch("anji_core.agent.urlopen", return_value=Response()):
        answer = agent.run("Remember one saved note")
    assert "repeated the same tool request" in answer
    assert [item["text"] for item in memory.all()] == ["one saved note"]


def test_windows_agent_rejects_non_object_tool_arguments(tmp_path):
    memory = LocalMemory(tmp_path / "memory.json")
    agent = OllamaToolAgent("local-model", memory)
    malformed = {"message": {"role": "assistant", "content": "", "tool_calls": [
        {"function": {"name": "remember_note", "arguments": ["not", "an", "object"]}}
    ]}}

    class Response:
        def __enter__(self):
            return self

        def __exit__(self, *_):
            return False

        def read(self, _limit):
            return json.dumps(malformed).encode("utf-8")

    with patch("anji_core.agent.urlopen", return_value=Response()):
        answer = agent.run("Remember a note")
    assert "invalid tool arguments" in answer
    assert memory.all() == []


def test_windows_agent_reads_only_bounded_exact_text_files_under_home(tmp_path):
    memory = LocalMemory(tmp_path / "memory.json")
    agent = OllamaToolAgent("local-model", memory)
    (tmp_path / "notes").mkdir()
    (tmp_path / "notes" / "plan.md").write_text("offline plan", encoding="utf-8")
    with patch("anji_core.agent.Path.home", return_value=tmp_path):
        assert agent._call_tool("read_home_text_file", {"filename": "plan.md"}) == "offline plan"
        assert "not a path" in agent._call_tool("read_home_text_file", {"filename": "../outside.txt"})
        assert "not a path" in agent._call_tool("read_home_text_file", {"filename": "*.txt"})
        assert "Only TXT" in agent._call_tool("read_home_text_file", {"filename": "video.mp4"})
        (tmp_path / "huge.txt").write_text("x" * (64 * 1024 + 1), encoding="utf-8")
        assert "No exact matching" in agent._call_tool("read_home_text_file", {"filename": "huge.txt"})
