"""Local-only dense embeddings through an explicitly installed Ollama model.

The endpoint is restricted to loopback addresses. Mitra never downloads a model
or silently falls back to a hosted embedding API.
"""
from __future__ import annotations

import ipaddress
import json
import math
import os
from urllib.error import URLError
from urllib.parse import urlsplit
from urllib.request import Request, urlopen


class EmbeddingUnavailable(RuntimeError):
    """A local embedding model is not available."""


class OllamaLocalEmbeddings:
    def __init__(self, model: str, base_url: str = "http://127.0.0.1:11434", timeout: float = 12.0):
        self.model = model.strip()
        self.base_url = base_url.rstrip("/")
        self.timeout = min(max(float(timeout), 1.0), 30.0)
        if not self.model or len(self.model) > 120:
            raise ValueError("Set a valid locally installed embedding model name.")
        parsed = urlsplit(self.base_url)
        host = (parsed.hostname or "").lower()
        loopback = host == "localhost" or host.endswith(".localhost")
        try:
            loopback = loopback or ipaddress.ip_address(host).is_loopback
        except ValueError:
            pass
        if parsed.scheme != "http" or not loopback or parsed.username or parsed.password:
            raise ValueError("Mitra only accepts an unauthenticated HTTP loopback Ollama endpoint.")

    @classmethod
    def from_environment(cls):
        model = os.environ.get("MITRA_EMBEDDING_MODEL", "").strip()
        if not model:
            return None
        return cls(model, os.environ.get("MITRA_OLLAMA_BASE_URL", "http://127.0.0.1:11434"))

    def embed(self, text: str) -> list[float]:
        value = " ".join(str(text).split())[:4000]
        if not value:
            raise ValueError("Embedding text cannot be empty.")
        body = json.dumps({"model": self.model, "input": value}, ensure_ascii=False).encode("utf-8")
        request = Request(
            self.base_url + "/api/embed",
            data=body,
            headers={"Content-Type": "application/json"},
            method="POST",
        )
        try:
            with urlopen(request, timeout=self.timeout) as response:
                payload = json.loads(response.read(2_000_000).decode("utf-8"))
        except (OSError, URLError, TimeoutError, json.JSONDecodeError) as exc:
            raise EmbeddingUnavailable(f"Local Ollama embedding request failed: {exc}") from exc
        vectors = payload.get("embeddings") if isinstance(payload, dict) else None
        if not isinstance(vectors, list) or not vectors or not isinstance(vectors[0], list):
            raise EmbeddingUnavailable("The local model returned no embedding vector.")
        vector = [float(item) for item in vectors[0]]
        if not vector or len(vector) > 16384 or not all(math.isfinite(item) for item in vector):
            raise EmbeddingUnavailable("The local model returned an invalid embedding vector.")
        norm = math.sqrt(sum(item * item for item in vector))
        if norm <= 1e-12:
            raise EmbeddingUnavailable("The local model returned a zero-length embedding.")
        return [item / norm for item in vector]


def cosine_similarity(left: list[float], right: list[float]) -> float:
    if not left or len(left) != len(right):
        return -1.0
    try:
        if not all(math.isfinite(float(value)) for value in (*left, *right)):
            return -1.0
        return sum(float(a) * float(b) for a, b in zip(left, right))
    except (TypeError, ValueError):
        return -1.0
