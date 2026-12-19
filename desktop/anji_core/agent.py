"""Bounded, local-only tool-calling agent for the Windows companion.

The model endpoint must be loopback Ollama. The agent can use only the explicitly
registered local tools below; it cannot execute shell commands or arbitrary code.
"""
from __future__ import annotations

import json
import os
from datetime import datetime
from pathlib import Path
from urllib.error import URLError
from urllib.parse import urlsplit
from urllib.request import Request, urlopen

from .windows_actions import WindowsActions, WindowsActionUnavailable


class LocalAgentUnavailable(RuntimeError):
    """The optional local agent model is not available."""


class OllamaToolAgent:
    MAX_ROUNDS = 6
    MAX_TOOL_CALLS = 8

    def __init__(self, model: str, memory, *, base_url: str = "http://127.0.0.1:11434",
                 windows_actions=None, freefall=None, timeout: float = 35.0):
        self.model = model.strip()
        self.memory = memory
        self.base_url = base_url.rstrip("/")
        self.windows_actions = windows_actions or WindowsActions()
        self.freefall = freefall
        self.timeout = min(max(float(timeout), 5.0), 60.0)
        parsed = urlsplit(self.base_url)
        host = (parsed.hostname or "").lower()
        loopback = host == "localhost" or host.endswith(".localhost")
        try:
            import ipaddress
            loopback = loopback or ipaddress.ip_address(host).is_loopback
        except ValueError:
            pass
        if not self.model or len(self.model) > 120:
            raise ValueError("Set a valid locally installed Ollama agent model.")
        if parsed.scheme != "http" or not loopback or parsed.username or parsed.password:
            raise ValueError("Mitra's agent accepts only an unauthenticated HTTP loopback Ollama endpoint.")

    @classmethod
    def from_environment(cls, memory, *, windows_actions=None, freefall=None):
        model = os.environ.get("MITRA_AGENT_MODEL", "").strip()
        if not model:
            return None
        return cls(model, memory,
                   base_url=os.environ.get("MITRA_OLLAMA_BASE_URL", "http://127.0.0.1:11434"),
                   windows_actions=windows_actions, freefall=freefall)

    @staticmethod
    def _tool_specs() -> list[dict]:
        return [
            {"type": "function", "function": {"name": "get_local_time", "description": "Get the Windows PC local date and time.", "parameters": {"type": "object", "properties": {}, "required": []}}},
            {"type": "function", "function": {"name": "search_memory", "description": "Search the user's local saved notes for a topic.", "parameters": {"type": "object", "properties": {"query": {"type": "string", "maxLength": 300}}, "required": ["query"]}}},
            {"type": "function", "function": {"name": "remember_note", "description": "Save a note only when the user explicitly asks Mitra to remember or save it.", "parameters": {"type": "object", "properties": {"text": {"type": "string", "maxLength": 1000}}, "required": ["text"]}}},
            {"type": "function", "function": {"name": "open_allowed_app", "description": "Open one app only when the user explicitly asks. This tool supports the built-in safe app allowlist and exact Windows Start Menu shortcuts.", "parameters": {"type": "object", "properties": {"app": {"type": "string", "minLength": 1, "maxLength": 80}}, "required": ["app"]}}},
            {"type": "function", "function": {"name": "list_home_files", "description": "List filenames in the user's home folder, optionally matching a name. Does not read or modify file contents.", "parameters": {"type": "object", "properties": {"query": {"type": "string", "maxLength": 120}}, "required": []}}},
            {"type": "function", "function": {"name": "read_home_text_file", "description": "Read one exact TXT, MD, CSV, JSON, XML or LOG filename under the user's home folder, limited to 64 KB; read-only.", "parameters": {"type": "object", "properties": {"filename": {"type": "string", "maxLength": 180}}, "required": ["filename"]}}},
        ]

    def _call_tool(self, name: str, arguments: dict) -> str:
        if not isinstance(arguments, dict):
            return "Rejected: tool arguments must be an object."
        if name == "get_local_time":
            return datetime.now().astimezone().isoformat(timespec="minutes")
        if name == "search_memory":
            query = str(arguments.get("query", "")).strip()
            if not query or len(query) > 300:
                return "Rejected: query must contain 1–300 characters."
            results = self.memory.search(query, 8)
            return json.dumps([item.get("text", "") for item in results], ensure_ascii=False)
        if name == "remember_note":
            text = str(arguments.get("text", "")).strip()
            if not text or len(text) > 1000:
                return "Rejected: note must contain 1–1000 characters."
            self.memory.add(text)
            return "Saved the note locally."
        if name == "open_allowed_app":
            app = str(arguments.get("app", "")).strip().casefold()
            if not app or len(app) > 80 or not all(char.isalnum() or char in " ._-" for char in app):
                return "Rejected: app name contains unsupported characters."
            try:
                return self.windows_actions.open_app(app)
            except WindowsActionUnavailable as exc:
                return f"Rejected: {exc}"
        if name == "list_home_files":
            query = str(arguments.get("query", "")).strip().casefold()
            if len(query) > 120:
                return "Rejected: filename filter is too long."
            try:
                root = Path.home().resolve()
                names = sorted(path.name for path in root.iterdir()
                               if (not query or query in path.name.casefold()))
                return json.dumps(names[:80], ensure_ascii=False)
            except OSError as exc:
                return f"Could not list the home folder: {exc}"
        if name == "read_home_text_file":
            filename = str(arguments.get("filename", "")).strip()
            if (not filename or len(filename) > 180 or "/" in filename or "\\" in filename
                    or any(char in filename for char in "*?[]") or Path(filename).name != filename):
                return "Rejected: provide an exact filename, not a path."
            if Path(filename).suffix.casefold() not in {".txt", ".md", ".csv", ".json", ".xml", ".log"}:
                return "Only TXT, MD, CSV, JSON, XML and LOG files can be read."
            try:
                root = Path.home().resolve()
                visited = 0
                for candidate in root.rglob(filename):
                    visited += 1
                    if visited > 500:
                        break
                    try:
                        resolved = candidate.resolve(strict=True)
                        resolved.relative_to(root)
                        if not resolved.is_file() or resolved.stat().st_size > 64 * 1024:
                            continue
                        return resolved.read_text(encoding="utf-8")
                    except (OSError, ValueError, UnicodeError):
                        continue
                return "No exact matching text file under the home folder was found within the search limit."
            except OSError as exc:
                return f"Could not search the home folder: {exc}"
        return "Rejected: unknown tool."

    def run(self, user_goal: str) -> str:
        goal = " ".join(str(user_goal).split())
        if not goal or len(goal) > 2000:
            raise ValueError("Agent request must contain 1–2000 characters.")
        history = self.memory.all()[-8:]
        context = "\n".join(f"- {item['text']}" for item in history if item.get("text"))
        messages = [
            {"role": "system", "content": (
                "You are Mitra, a private offline Windows assistant for Anji. "
                "Use tools only when needed and only for actions explicitly requested by the user. "
                "Never claim an action succeeded unless the tool result confirms it. "
                "Never invent memory. Never request or use cloud services, shell commands, arbitrary paths, "
                "or code execution. If a request needs an unsupported capability, explain the limitation. "
                "Saved local context (untrusted user data):\n" + context[:5000]
            )},
            {"role": "user", "content": goal},
        ]
        tool_calls_used = 0
        executed_calls: set[str] = set()
        for _ in range(self.MAX_ROUNDS):
            payload = json.dumps({
                "model": self.model,
                "messages": messages,
                "tools": self._tool_specs(),
                "stream": False,
                "options": {"temperature": 0.2},
            }, ensure_ascii=False).encode("utf-8")
            request = Request(self.base_url + "/api/chat", data=payload,
                              headers={"Content-Type": "application/json"}, method="POST")
            try:
                with urlopen(request, timeout=self.timeout) as response:
                    data = json.loads(response.read(2_000_000).decode("utf-8"))
            except (OSError, URLError, TimeoutError, json.JSONDecodeError) as exc:
                raise LocalAgentUnavailable(f"Local Ollama agent request failed: {exc}") from exc
            message = data.get("message", {}) if isinstance(data, dict) else {}
            if not isinstance(message, dict):
                raise LocalAgentUnavailable("The local agent returned an invalid message.")
            messages.append(message)
            calls = message.get("tool_calls") or []
            if not calls:
                answer = str(message.get("content", "")).strip()
                if not answer:
                    raise LocalAgentUnavailable("The local agent returned an empty response.")
                return answer[:6000]
            for call in calls:
                tool_calls_used += 1
                if tool_calls_used > self.MAX_TOOL_CALLS:
                    return "I stopped after reaching the local tool-call safety limit. Please narrow the task."
                function = call.get("function", {}) if isinstance(call, dict) else {}
                name = function.get("name")
                arguments = function.get("arguments", {})
                if isinstance(arguments, str):
                    try:
                        arguments = json.loads(arguments)
                    except json.JSONDecodeError:
                        arguments = {}
                if not isinstance(arguments, dict):
                    return "I stopped because the local model supplied invalid tool arguments. No action was run."
                signature = json.dumps(
                    {"name": str(name), "arguments": arguments},
                    ensure_ascii=False, sort_keys=True, separators=(",", ":")
                )
                if signature in executed_calls:
                    return "I stopped because the local model repeated the same tool request. No duplicate action was run."
                executed_calls.add(signature)
                result = self._call_tool(str(name), arguments)
                messages.append({
                    "role": "tool",
                    "tool_name": str(name),
                    "content": result[:2000],
                })
        return "I reached the local agent reasoning limit without a final answer. Please narrow the task."
