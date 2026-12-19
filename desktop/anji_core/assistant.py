"""Mitra desktop text assistant with persistent, local-only memory.

The Windows companion can optionally use a loopback-only local Ollama model for tool-calling.
"""
from dataclasses import dataclass
from datetime import datetime
import json
from pathlib import Path
import re

from .commands import CommandResult, handle_text
from .conversation import conversational_reply
from .freefall_bridge import FreefallBridge, FreefallUnavailable
from .memory import LocalMemory
from .embeddings import OllamaLocalEmbeddings
from .agent import LocalAgentUnavailable, OllamaToolAgent
from .windows_actions import WindowsActions, WindowsActionUnavailable


@dataclass(frozen=True)
class AssistantReply:
    intent: str
    response: str


class MitraAssistant:
    MODES = {"normal", "fast", "focus", "driving", "learning", "silent"}

    def __init__(self, memory_path: str | Path | None = None, user_name: str = "Anji", preferences_path: str | Path | None = None):
        default_path = Path.home() / ".mitra-assistant" / "memory.json"
        self.memory = LocalMemory(memory_path or default_path, embedding_provider=OllamaLocalEmbeddings.from_environment())
        self.user_name = user_name
        self.freefall = FreefallBridge()
        self.windows_actions = WindowsActions()
        self.agent = OllamaToolAgent.from_environment(self.memory, windows_actions=self.windows_actions, freefall=self.freefall)
        self._previous_conversation_intent: str | None = None
        self.preferences_path = Path(preferences_path) if preferences_path else (Path(memory_path).parent / "preferences.json" if memory_path else default_path.parent / "preferences.json")
        self.mode = self._load_mode()
        self.assistant_name = self._load_assistant_name()

    @property
    def speech_enabled(self) -> bool:
        return self.mode != "silent"

    def _load_mode(self) -> str:
        try:
            saved = json.loads(self.preferences_path.read_text(encoding="utf-8")).get("mode", "normal")
        except (OSError, ValueError, AttributeError):
            saved = "normal"
        return saved if isinstance(saved, str) and saved in self.MODES else "normal"

    def _load_assistant_name(self) -> str:
        try:
            saved = json.loads(self.preferences_path.read_text(encoding="utf-8")).get("assistant_name", "Mitra")
        except (OSError, ValueError, AttributeError):
            saved = "Mitra"
        if not isinstance(saved, str) or not re.fullmatch(r"[A-Za-z][A-Za-z0-9_-]{0,23}", saved):
            return "Mitra"
        return saved

    def _save_preferences(self) -> None:
        try:
            values = json.loads(self.preferences_path.read_text(encoding="utf-8"))
            if not isinstance(values, dict):
                values = {}
        except (OSError, ValueError):
            values = {}
        values.update({"mode": self.mode, "assistant_name": self.assistant_name})
        self.preferences_path.parent.mkdir(parents=True, exist_ok=True)
        self.preferences_path.write_text(json.dumps(values, ensure_ascii=False), encoding="utf-8")

    def _save_mode(self) -> None:
        self._save_preferences()

    def _rename_assistant(self, value: str) -> AssistantReply | None:
        patterns = (
            r"^(?:from now on )?(?:your name is|call yourself|i(?:'m| am) calling you|i will call you)\s+([A-Za-z][A-Za-z0-9_-]{0,23})$",
            r"^inka nunchi nee peru\s+([A-Za-z][A-Za-z0-9_-]{0,23})$",
            r"^nee peru\s+([A-Za-z][A-Za-z0-9_-]{0,23})$",
        )
        for pattern in patterns:
            match = re.fullmatch(pattern, value, re.IGNORECASE)
            if match:
                self.assistant_name = match.group(1)
                self._save_preferences()
                self._previous_conversation_intent = None
                return AssistantReply("assistant_renamed", f"Okay! From now on, call me {self.assistant_name}. The friendship stays the same! 😎")
        return None

    def handle(self, text: str) -> AssistantReply:
        return self._apply_mode(self._handle(text))

    def _apply_mode(self, reply: AssistantReply) -> AssistantReply:
        if self.mode == "focus" and reply.intent == "playful":
            return AssistantReply("focus", "Focus mode is on, Anji. Let's stay with the task.")
        if self.mode == "fast" and len(reply.response) > 180:
            return AssistantReply(reply.intent, reply.response[:177].rsplit(" ", 1)[0] + "...")
        if self.mode == "driving" and len(reply.response) > 220:
            return AssistantReply(reply.intent, reply.response[:217].rsplit(" ", 1)[0] + "...")
        if self.mode == "learning" and reply.intent == "help":
            return AssistantReply(reply.intent, reply.response + "\nLearning mode: ask 'help' for commands, 'remember <note>' to save a note, or 'search memory about <topic>' to recall one.")
        return reply

    def _handle(self, text: str) -> AssistantReply:
        value = " ".join(text.strip().split())
        if not value:
            return AssistantReply("empty", "Cheppu Anji, em help kavali?")

        renamed = self._rename_assistant(value)
        if renamed is not None:
            return renamed

        mode_match = re.fullmatch(r"(?:(?:mode|assistant mode)\s+|(?:switch to |set )?)(normal|fast|focus|driving|learning|silent)(?:\s+mode)?", value, re.I)
        if mode_match:
            self.mode = mode_match.group(1).lower()
            self._save_mode()
            self._previous_conversation_intent = None
            return AssistantReply("mode", f"{self.assistant_name} mode set to {self.mode.title()}.")
        if value.casefold() in {"agent status", "local agent status"}:
            if self.agent is None:
                return AssistantReply("agent_status", "Local agent is not configured. Install Ollama and a local tool-capable model, then set MITRA_AGENT_MODEL. No cloud endpoint is supported.")
            return AssistantReply("agent_status", f"Local tool-calling agent is enabled with model {self.agent.model}. Tool calls are limited to Mitra's local allowlist.")

        if value.casefold() in {"show mode", "current mode", "mode"}:
            return AssistantReply("mode", f"Current {self.assistant_name} mode: {self.mode.title()}. Available: normal, fast, focus, driving, learning, silent.")

        if value.casefold() in {"computer help", "freefall help"}:
            self._previous_conversation_intent = None
            return AssistantReply(
                "computer_help",
                "Freefall computer use (Windows):\n"
                "• computer preview <app.exe> <task> — dry-run only, no input is sent\n"
                "• computer run <app.exe> <task> — explicit live execution\n"
                "Freefall CLI captures the whole screen (not just the named app). Set "
                "MITRA_FREEFALL_ALLOW_WHOLE_SCREEN=1 only after accepting that privacy choice. "
                "Install Freefall and set MITRA_FREEFALL_PROVIDER to a local Ollama, LM Studio, or vLLM model. "
                "Hosted providers and remote model endpoints are blocked.",
            )

        open_app = re.fullmatch(
            r"(?:open|launch|start)\s+([A-Za-z0-9][A-Za-z0-9 ._-]{0,79})",
            value,
            re.IGNORECASE,
        )
        if open_app:
            self._previous_conversation_intent = None
            try:
                return AssistantReply("open_app", self.windows_actions.open_app(open_app.group(1)))
            except WindowsActionUnavailable as exc:
                return AssistantReply("open_app_unavailable", str(exc))

        computer_task = re.fullmatch(
            r"computer\s+(preview|run)\s+([A-Za-z0-9_.-]{1,80})\s+(.+)",
            value,
            re.IGNORECASE,
        )
        if computer_task:
            self._previous_conversation_intent = None
            action, target_app, task = computer_task.groups()
            if self.mode == "driving" and action.lower() == "run":
                return AssistantReply("computer_blocked", "Driving mode blocks live computer control. Stop safely and switch to Normal or Focus mode first.")
            mode = {"preview": "dry-run", "run": "live"}[action.lower()]
            try:
                report = self.freefall.run_task(task, target_app, mode)
                return AssistantReply("computer_task", report)
            except FreefallUnavailable as exc:
                return AssistantReply("computer_unavailable", str(exc))

        if re.search(r"^(show|list|recall) memories$|^what do you remember\??$|^gurthunna vishayalu$", value, re.I):
            self._previous_conversation_intent = None
            items = self.memory.all()
            if not items:
                return AssistantReply("memory_empty", "I don't have any saved notes on this PC yet.")
            notes = [str(item.get("text", "")) for item in items[-10:] if item.get("text")]
            return AssistantReply("memory_list", "Saved on this PC:\n" + "\n".join(f"• {note}" for note in notes))

        recall = re.match(
            r"^(?:search memory(?: about)?|what did we discuss(?: about)?|what we discussed(?: about)?|"
            r"remember when|previous discussion(?: about)?|manam appudu|manam em matladam|"
            r"appudu discuss|gurthunda|gurthu unda|మనం ఏం మాట్లాడాం|అప్పుడు మాట్లాడిన|గుర్తుందా|పాత సంభాషణ)\s*(.*)$",
            value,
            re.I,
        )
        if recall:
            self._previous_conversation_intent = None
            query = recall.group(1).strip(" ?.,!")
            matches = self.memory.search(query, 8) if query else self.memory.all()[-8:][::-1]
            if not matches:
                return AssistantReply("memory_not_found", "I couldn't find a matching saved note on this PC. Try another topic word.")
            lines = [str(item.get("text", "")) for item in matches if item.get("text")]
            return AssistantReply("memory_search", "I found these saved notes on this PC:\n" + "\n".join(f"• {line}" for line in lines))

        if re.search(r"^(forget|clear|delete) memories$|^memory clear$", value, re.I):
            self._previous_conversation_intent = None
            self.memory.clear()
            return AssistantReply("memory_clear", "Local memories cleared from this PC.")

        result: CommandResult = handle_text(value)
        if result.intent not in {"unknown", "conversation"}:
            self._previous_conversation_intent = None
        if result.intent == "remember" and result.action and result.action.startswith("remember:"):
            note = result.action.partition(":")[2]
            self.memory.add(note)
            return AssistantReply("remember", f"I saved this locally, Anji: {note}")

        if result.intent == "time":
            now = datetime.now().astimezone().strftime("%I:%M %p")
            return AssistantReply("time", f"Anji, the local PC time is {now}.")

        if result.intent == "help":
            return AssistantReply("help", f"I'm {self.assistant_name}. Try: time, remember <note>, show memories, search memory about <topic>, clear memories, mode normal|fast|focus|driving|learning|silent, computer help, agent status, or help. Optional local agent: set MITRA_AGENT_MODEL after installing a tool-capable model in Ollama. Optional semantic recall: install Ollama locally, pull a multilingual embedding model, then set MITRA_EMBEDDING_MODEL.")

        conversation = conversational_reply(value, self.user_name, self._previous_conversation_intent)
        if conversation:
            intent, response = conversation
            self._previous_conversation_intent = intent
            return AssistantReply(intent, response)

        if self.agent is not None and result.intent in {"unknown", "conversation"}:
            self._previous_conversation_intent = None
            try:
                return AssistantReply("agent", self.agent.run(value))
            except LocalAgentUnavailable as exc:
                return AssistantReply("agent_unavailable", f"Local agent unavailable: {exc}")

        self._previous_conversation_intent = None
        return AssistantReply(result.intent, result.response)
