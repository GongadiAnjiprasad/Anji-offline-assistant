"""Least-privilege Windows app launcher for Mitra.

Built-in launches use a fixed allowlist; additional apps require an exact-name Start Menu
shortcut match. No shell parsing, arbitrary paths, PowerShell or model-generated commands.
"""
from __future__ import annotations

import os
import subprocess
from pathlib import Path
from collections.abc import Callable


class WindowsActionUnavailable(RuntimeError):
    """Raised when a requested local Windows action cannot be performed."""


class WindowsActions:
    _APPS = {
        "calculator": ("calc.exe",),
        "calc": ("calc.exe",),
        "notepad": ("notepad.exe",),
        "text editor": ("notepad.exe",),
        "file explorer": ("explorer.exe",),
        "explorer": ("explorer.exe",),
        "task manager": ("taskmgr.exe",),
    }

    def __init__(
        self,
        *,
        platform: str | None = None,
        popen: Callable = subprocess.Popen,
        startfile: Callable | None = None,
        start_menu_dirs: tuple[Path, ...] | None = None,
    ) -> None:
        self._platform = os.name if platform is None else platform
        self._popen = popen
        self._startfile = startfile or getattr(os, "startfile", None)
        if start_menu_dirs is None:
            appdata = os.environ.get("APPDATA")
            programdata = os.environ.get("PROGRAMDATA")
            candidates = []
            if appdata:
                candidates.append(Path(appdata) / "Microsoft" / "Windows" / "Start Menu" / "Programs")
            if programdata:
                candidates.append(Path(programdata) / "Microsoft" / "Windows" / "Start Menu" / "Programs")
            self._start_menu_dirs = tuple(candidates)
        else:
            self._start_menu_dirs = tuple(Path(path) for path in start_menu_dirs)

    def open_app(self, requested: str) -> str:
        name = " ".join(requested.casefold().split())
        if self._platform != "nt":
            raise WindowsActionUnavailable("Local app launching is available only on Windows.")
        if name == "settings":
            if self._startfile is None:
                raise WindowsActionUnavailable("Windows Settings launcher is unavailable.")
            self._startfile("ms-settings:")
            return "Opened Windows Settings."
        command = self._APPS.get(name)
        if command is not None:
            try:
                self._popen(list(command), close_fds=True)
            except OSError as exc:
                raise WindowsActionUnavailable(f"Could not open {name}: {exc}") from exc
            return f"Opened {name}."

        # Exact-name Start Menu shortcut matching extends app coverage without
        # accepting user-supplied executable paths, shell fragments or URLs.
        shortcut = self._find_start_menu_shortcut(name)
        if shortcut is not None and self._startfile is not None:
            try:
                self._startfile(str(shortcut))
            except OSError as exc:
                raise WindowsActionUnavailable(f"Could not open {name}: {exc}") from exc
            return f"Opened {name} from the Windows Start Menu."

        allowed = ", ".join(sorted({"settings", *self._APPS.keys()}))
        raise WindowsActionUnavailable(
            f"That app is not on Mitra's safe launch list or an exact Start Menu shortcut. Built-in apps: {allowed}."
        )

    def _find_start_menu_shortcut(self, requested: str) -> Path | None:
        matches: list[Path] = []
        for root in self._start_menu_dirs:
            try:
                if not root.is_dir():
                    continue
                resolved_root = root.resolve()
                for index, candidate in enumerate(root.rglob("*.lnk")):
                    if index >= 2000:
                        break
                    try:
                        resolved = candidate.resolve(strict=True)
                        resolved.relative_to(resolved_root)
                    except (OSError, ValueError):
                        continue
                    if candidate.stem.casefold() == requested:
                        matches.append(resolved)
            except OSError:
                continue
        return sorted(matches, key=lambda path: str(path).casefold())[0] if matches else None
