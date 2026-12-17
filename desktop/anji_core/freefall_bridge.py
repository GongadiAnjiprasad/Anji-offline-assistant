"""Optional, local-only bridge from Mitra on Windows to Freefall's native client.

Freefall remains an independently installed companion. Mitra never starts it
silently, never chooses a hosted model, and always scopes capture to one named app.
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
    ALLOWED_MODES = {"dry-run", "background", "guide"}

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

        # Freefall's documented default user config path. Its CLI accepts
        # --config as an argument, not FREEFALL_CONFIG; custom config paths
        # cannot be verified by this adapter and are therefore not supported.
        if self._env.get("FREEFALL_CONFIG"):
            raise FreefallUnavailable(
                "Custom Freefall config paths are not supported by Mitra. "
                "Use ~/.config/freefall/config.toml so its model endpoint can be checked."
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
                "Freefall is disabled until a local model is selected. Set "
                "MITRA_FREEFALL_PROVIDER to ollama:<installed-model>, "
                "lmstudio:<model>, or vllm:<model>. Hosted providers are blocked."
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
            raise FreefallUnavailable("Supported modes are preview (dry-run), guide, and explicit background run.")
        task = " ".join(str(text).split())
        app = str(target_app).strip()
        if not task or len(task) > 2000:
            raise FreefallUnavailable("Task text must contain 1–2000 characters.")
        if not self.APP_NAME.fullmatch(app):
            raise FreefallUnavailable("Use the target app executable name only, e.g. notepad.exe.")

        provider = self._local_provider()
        brain = self._which("freefall")
        client = self._which("freefall-windows")
        if not brain or not client:
            raise FreefallUnavailable(
                "Freefall's Windows brain and freefall-windows client must both be installed. "
                "Mitra does not download or install third-party binaries."
            )

        command = [
            client, "--brain", "ws://127.0.0.1:8765/v1/session",
            "--text", task, "--mode", mode, "--private", app, "--seconds", "120",
        ]
        try:
            result = self._runner(
                command, capture_output=True, text=True, encoding="utf-8",
                errors="replace", timeout=130, check=False,
            )
        except subprocess.TimeoutExpired as exc:
            raise FreefallUnavailable("Freefall task exceeded Mitra's 130-second safety timeout.") from exc
        except OSError as exc:
            raise FreefallUnavailable(f"Could not start Freefall Windows client: {exc}") from exc

        output = "\n".join(part.strip() for part in (result.stdout, result.stderr) if part and part.strip())
        if result.returncode != 0:
            detail = output[-2400:] if output else f"Freefall exited with code {result.returncode}."
            raise FreefallUnavailable(
                detail + f"\nStart the local brain in another terminal with: "
                f"freefall serve --host 127.0.0.1 --port 8765 --provider {provider} --decider local"
            )
        return output[-3000:] if output else "Freefall finished without a text report."
