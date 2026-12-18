"""Least-privilege Windows app launcher for Mitra.

Only a small explicit allowlist is accepted. No shell parsing, arbitrary paths,
PowerShell commands, or model-generated command strings are executed.
"""
from __future__ import annotations

import os
import subprocess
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
    ) -> None:
        self._platform = os.name if platform is None else platform
        self._popen = popen
        self._startfile = startfile or getattr(os, "startfile", None)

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
        if command is None:
            allowed = ", ".join(sorted({"settings", *self._APPS.keys()}))
            raise WindowsActionUnavailable(f"That app is not on Mitra's safe launch list. Allowed: {allowed}.")
        try:
            self._popen(list(command), close_fds=True)
        except OSError as exc:
            raise WindowsActionUnavailable(f"Could not open {name}: {exc}") from exc
        return f"Opened {name}."
