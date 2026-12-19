""""Small JSON memory store. Data stays on this device."""
import json
import os
import re
import tempfile
from .embeddings import EmbeddingUnavailable, cosine_similarity
from pathlib import Path
from datetime import datetime, timezone

_STOP_WORDS = {
    "a", "an", "the", "is", "are", "was", "were", "do", "did", "what",
    "when", "where", "which", "who", "how", "to", "of", "for", "in",
    "on", "and", "or", "it", "that", "this", "about", "with", "from",
    "my", "me", "i", "you", "your", "we", "manam", "nenu", "na",
    "naaku", "nee", "ni", "cheppu", "gurthu", "gurthunda", "appudu",
    "matladam", "em", "enti", "undhi", "undi", "unna", "chesam",
}
_SYNONYM_GROUPS = (
    "pelli wedding marriage vivaham kalyanam పెళ్లి వివాహం కళ్యాణం",
    "job work employment career udhyogam udyogam pani ఉద్యోగం వృత్తి పని",
    "family kutumbam intivallu parents amma nanna కుటుంబం తల్లిదండ్రులు అమ్మ నాన్న",
    "home house illu intlo residence ఇల్లు ఇంట్లో",
    "money dabbu salary income earnings డబ్బు జీతం ఆదాయం",
    "friend snehithudu snehithuralu dosth స్నేహితుడు స్నేహితురాలు",
    "phone mobile cellphone device ఫోన్ మొబైల్",
    "food tindi bhojanam meal ఆహారం భోజనం తిండి",
    "travel trip journey yatra prayanam ప్రయాణం యాత్ర",
    "study education chaduvu learning చదువు విద్య",
    "business company vyaparam వ్యాపారం కంపెనీ",
    "video editing edit premiere montage వీడియో ఎడిటింగ్",
    "website site web app application",
    "memory gurthupettuko gurthunchuko remember జ్ఞాపకం జ్ఞాపకాలు గుర్తు",
)
_CONCEPT_BY_WORD = {
    word: f"concept{index}"
    for index, group in enumerate(_SYNONYM_GROUPS)
    for word in group.split()
}


def _tokens(text: str) -> set[str]:
    # Python's Unicode \w excludes combining marks used by Telugu vowel signs.
    # Include the Telugu block explicitly so a word such as "ఉద్యోగం" remains
    # one token and can match its synonym concept.
    words = re.findall(r"[\w\u0C00-\u0C7F]+", text.casefold(), flags=re.UNICODE)
    result: set[str] = set()
    for word in words:
        if len(word) <= 1 or word in _STOP_WORDS:
            continue
        result.add(word)
        concept = _CONCEPT_BY_WORD.get(word)
        if concept:
            result.add(concept)
    return result


class LocalMemory:
    def __init__(self, path: str | Path, embedding_provider=None):
        self.path = Path(path)
        self.vector_path = self.path.with_suffix(self.path.suffix + ".vectors.json")
        self.embedding_provider = embedding_provider

    def _read_vectors(self) -> list[dict]:
        try:
            value = json.loads(self.vector_path.read_text(encoding="utf-8"))
        except (OSError, ValueError):
            return []
        return [item for item in value if isinstance(item, dict)
                and isinstance(item.get("text"), str)
                and isinstance(item.get("vector"), list)] if isinstance(value, list) else []

    @staticmethod
    def _write_atomic(path: Path, value: object) -> None:
        path.parent.mkdir(parents=True, exist_ok=True)
        fd, temporary = tempfile.mkstemp(prefix=path.name + ".", dir=path.parent)
        try:
            with os.fdopen(fd, "w", encoding="utf-8") as stream:
                json.dump(value, stream, ensure_ascii=False, indent=2)
                stream.flush()
                os.fsync(stream.fileno())
            os.replace(temporary, path)
        finally:
            try:
                os.unlink(temporary)
            except FileNotFoundError:
                pass

    def add(self, text: str) -> None:
        item = text.strip()
        if not item:
            raise ValueError("Memory cannot be empty")
        self.path.parent.mkdir(parents=True, exist_ok=True)
        items = self.all()
        items.append({"text": item, "created_at": datetime.now(timezone.utc).isoformat()})
        self._write_atomic(self.path, items)
        if self.embedding_provider is not None:
            try:
                vector = self.embedding_provider.embed(item)
                vectors = self._read_vectors()
                vectors.append({"text": item, "created_at": items[-1]["created_at"], "model": getattr(self.embedding_provider, "model", "default"), "vector": vector})
                self._write_atomic(self.vector_path, vectors)
            except (EmbeddingUnavailable, OSError, ValueError):
                # A local model being offline never prevents a note from being saved.
                pass

    def all(self) -> list[dict]:
        if not self.path.exists():
            return []
        data = json.loads(self.path.read_text(encoding="utf-8"))
        if not isinstance(data, list):
            raise ValueError("Memory file must contain a JSON list")
        return [item for item in data if isinstance(item, dict) and isinstance(item.get("text"), str)]

    def search(self, query: str, limit: int = 8) -> list[dict]:
        if self.embedding_provider is not None:
            try:
                query_vector = self.embedding_provider.embed(query)
                model_id = getattr(self.embedding_provider, "model", "default")
                vectors = [item for item in self._read_vectors() if item.get("model", "default") == model_id]
                initial_count = len(vectors)
                indexed_texts = {item["text"] for item in vectors}
                # Backfill legacy notes once a local embedding model is configured.
                missing = [item for item in self.all() if item["text"] not in indexed_texts][:2000]
                for item in missing:
                    vector = self.embedding_provider.embed(item["text"])
                    vectors.append({"text": item["text"], "created_at": item.get("created_at", ""), "model": model_id, "vector": vector})
                if len(vectors) > initial_count:
                    self._write_atomic(self.vector_path, vectors)
                ranked_vectors = []
                for index, item in enumerate(vectors):
                    score = cosine_similarity(query_vector, item["vector"])
                    if score >= 0.20:
                        ranked_vectors.append((score, index, item))
                ranked_vectors.sort(key=lambda row: (row[0], row[1]), reverse=True)
                if ranked_vectors:
                    return [{"text": item["text"], "created_at": item.get("created_at", "")}
                            for _, _, item in ranked_vectors[:max(1, min(limit, 30))]]
            except (EmbeddingUnavailable, OSError, ValueError):
                pass
        query_tokens = _tokens(query)
        if not query_tokens:
            return []
        ranked = []
        for index, item in enumerate(self.all()):
            overlap = query_tokens.intersection(_tokens(item["text"]))
            score = sum(2 if token.startswith("concept") else 5 for token in overlap)
            if score:
                ranked.append((score, index, item))
        ranked.sort(key=lambda row: (row[0], row[1]), reverse=True)
        return [item for _, _, item in ranked[:max(1, min(limit, 30))]]

    def clear(self) -> None:
        self.path.parent.mkdir(parents=True, exist_ok=True)
        self._write_atomic(self.path, [])
        self._write_atomic(self.vector_path, [])
