"""Mitra desktop text assistant with persistent, local-only memory.

This is a Windows-friendly text shell foundation, not a voice or LLM implementation.
"""
from dataclasses import dataclass
from datetime import datetime
from pathlib import Path
import re

from .commands import CommandResult, handle_text
from .conversation import conversational_reply
from .freefall_bridge import FreefallBridge, FreefallUnavailable
from .memory import LocalMemory


@dataclass(frozen=True)
class AssistantReply:
    intent: str
    response: str


class MitraAssistant:
    def __init__(self, memory_path: str | Path | None = None, user_name: str = "Anji"):
        default_path = Path.home() / ".mitra-assistant" / "memory.json"
        self.memory = LocalMemory(memory_path or default_path)
        self.user_name = user_name
        self.freefall = FreefallBridge()
        self._previous_conversation_intent: str | None = None

    def handle(self, text: str) -> AssistantReply:
        value = " ".join(text.strip().split())
        if not value:
            return AssistantReply("empty", "Cheppu Anji, em help kavali?")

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

        computer_task = re.fullmatch(
            r"computer\s+(preview|run)\s+([A-Za-z0-9_.-]{1,80})\s+(.+)",
            value,
            re.IGNORECASE,
        )
        if computer_task:
            self._previous_conversation_intent = None
            action, target_app, task = computer_task.groups()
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
            return AssistantReply("help", "I'm Mitra. Try: time, remember <note>, show memories, search memory about <topic>, clear memories, computer help, or help.")

        conversation = conversational_reply(value, self.user_name, self._previous_conversation_intent)
        if conversation:
            intent, response = conversation
            self._previous_conversation_intent = intent
            return AssistantReply(intent, response)

        self._previous_conversation_intent = None
        return AssistantReply(result.intent, result.response)
