"""Deterministic offline command routing; no network or cloud calls."""
from dataclasses import dataclass
import re

@dataclass(frozen=True)
class CommandResult:
    intent: str
    response: str
    action: str | None = None

_PATTERNS = [
    ("time", re.compile(r"\\b(time|what time|samayam|time entha)\\b", re.I), "I can show the device time once the platform adapter is connected."),
    ("help", re.compile(r"\\b(help|commands|sahayam|em cheyagalavu)\\b", re.I), "I can handle local commands. Try: help, open settings, or remember <text>."),
    ("settings", re.compile(r"\\b(open settings|settings open|settings)\\b", re.I), "Opening device settings is available through the platform adapter.", "open_settings"),
]

def handle_text(text: str) -> CommandResult:
    value = " ".join(text.strip().split())
    if not value:
        return CommandResult("empty", "Please say or type a command.")
    remember = re.match(r"^(?:remember|gurthupettuko)\\s+(.+)$", value, re.I)
    if remember:
        return CommandResult("remember", "I can save that locally when the memory store is enabled.", f"remember:{remember.group(1)}")
    for intent, pattern, response, *action in _PATTERNS:
        if pattern.search(value):
            return CommandResult(intent, response, action[0] if action else None)
    return CommandResult("unknown", "I don't have an offline command for that yet. Try 'help'.")
