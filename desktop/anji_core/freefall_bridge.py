"""Optional local-only adapter to Freefall documented Python CLI.

Freefall Windows is preview software. The CLI defaults to dry-run;
Mitra requires explicit whole-screen consent because the CLI does not expose
the app Private-mode capture control.
"""
from __future__ import annotations

import ipaddress
import os
import re
import shutil
import subprocess
import tomllib
from pathlib import Path
from urllib.parse import urlsplit


class FreefallUnavailable(RuntimeError):
    """Freefall or its explicitly configured local brain is unavailable."""


class FreefallBridge:
    DEFAULT_BASE_URLS = {
        "ollama": "http://localhost:11434/v1",
        "lmstudio": "http://localhost:1234/v1",
        "vllm": "http://localhost:8000/v1",
    }
    APP_NAME = re.compile(r"^[A-Za-z0-9_.-]{1,80}$")
    MODEL_NAME = re.compile(r"^[A-Za-z0-9._:/+-]{1,120}$")
    ALLOWED_MODES = {"dry-run", "live"}

    def __init__(self, runner=None, which=None, environ=None, platform=None):
        self._runner = runner or subprocess.run
        self._which = which or shutil.which
        self._env = os.environ if environ is None else environ
        self._platform = os.name if platform is None else platform

    @staticmethod
    def _loopback(url: str) -> bool:
        try:
            parsed = urlsplit(url)
            host = (parsed.hostname or "").lower()
            if parsed.scheme not in {"http", "https"} or not host:
                return False
            if host == "localhost" or host.endswith(".localhost"):
                return True
            return ipaddress.ip_address(host).is_loopback
        except (ValueError, TypeError):
            return False

    def _configured_base_url(self, vendor: str) -> str:
        env_name = f"FREEFALL_{vendor.upper()}_BASE_URL"
        if self._env.get(env_name):
            return str(self._env[env_name]).strip().rstrip("/")
        if self._env.get("FREEFALL_CONFIG"):
            raise FreefallUnavailable(
                "Custom Freefall config paths cannot be verified by Mitra. Use "
                "~/.config/freefall/config.toml or an explicit FREEFALL_<VENDOR>_BASE_URL."
            )
        path = Path.home() / ".config" / "freefall" / "config.toml"
        if path.exists():
            try:
                config = tomllib.loads(path.read_text(encoding="utf-8"))
            except (OSError, tomllib.TOMLDecodeError) as exc:
                raise FreefallUnavailable(f"Cannot safely read Freefall config: {exc}") from exc
            base_urls = config.get("base_urls", {})
            if not isinstance(base_urls, dict):
                raise FreefallUnavailable("Freefall base_urls configuration is invalid.")
            configured = base_urls.get(vendor)
            if configured is not None:
                if not isinstance(configured, str):
                    raise FreefallUnavailable("Freefall model endpoint must be a URL string.")
                return configured.strip().rstrip("/")
        return self.DEFAULT_BASE_URLS[vendor]

    def _local_provider(self) -> str:
        spec = str(self._env.get("MITRA_FREEFALL_PROVIDER", "")).strip()
        vendor, separator, model = spec.partition(":")
        if not separator or vendor not in self.DEFAULT_BASE_URLS or not self.MODEL_NAME.fullmatch(model):
            raise FreefallUnavailable(
                "Freefall is disabled until a local model is selected. Set MITRA_FREEFALL_PROVIDER to "
                "ollama:<installed-model>, lmstudio:<model>, or vllm:<model>. Hosted providers are blocked."
            )
        endpoint = self._configured_base_url(vendor)
        if not self._loopback(endpoint):
            raise FreefallUnavailable(
                f"Freefall {vendor} endpoint is not loopback ({endpoint}). "
                "Mitra blocks remote model endpoints to avoid cloud use or charges."
            )
        return spec

    def run_task(self, text: str, target_app: str, mode: str = "dry-run") -> str:
        if self._platform != "nt":
            raise FreefallUnavailable("Freefall computer-use integration is currently Windows-only.")
        if mode not in self.ALLOWED_MODES:
            raise FreefallUnavailable("Supported modes are preview (dry-run) and explicit live run.")
        task = " ".join(str(text).split())
        app = str(target_app).strip()
        if not task or len(task) > 2000:
            raise FreefallUnavailable("Task text must contain 1–2000 characters.")
        if not self.APP_NAME.fullmatch(app):
            raise FreefallUnavailable("Use the target app executable name only, e.g. notepad.exe.")
        if self._env.get("MITRA_FREEFALL_ALLOW_WHOLE_SCREEN") != "1":
            raise FreefallUnavailable(
                "Freefall CLI captures the whole screen by default; it does not expose Private-mode capture "
                "in this CLI workflow. Review that privacy choice, then set "
                "MITRA_FREEFALL_ALLOW_WHOLE_SCREEN=1 to opt in."
            )
        provider = self._local_provider()
        executable = self._which("freefall")
        if not executable:
            raise FreefallUnavailable("Freefall CLI was not found. Install the official Freefall Windows preview first.")
        scoped_task = f"In the {app} application: {task}"
        command = [
            executable, "run",
            "--dry-run" if mode == "dry-run" else "--live",
            "--text", scoped_task, "--provider", provider, "--decider", "local",
        ]
        try:
            # Inherit the console: Freefall's consent and safety confirmations
            # must remain visible and interactive. Capturing stdout would hide
            # prompts and could leave a live action waiting invisibly.
            result = self._runner(command, timeout=130, check=False)
        except subprocess.TimeoutExpired as exc:
            raise FreefallUnavailable("Freefall task exceeded Mitra 130-second safety timeout.") from exc
        except OSError as exc:
            raise FreefallUnavailable(f"Could not start Freefall CLI: {exc}") from exc
        output = "\n".join(part.strip() for part in (result.stdout, result.stderr) if part and part.strip())
        if result.returncode != 0:
            detail = output[-2400:] if output else f"Freefall exited with code {result.returncode}."
            raise FreefallUnavailable(detail)
        return output[-3000:] if output else "Freefall finished. Review the Freefall console output for its task report."
