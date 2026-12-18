import json
from unittest.mock import patch

import pytest

from anji_core.embeddings import EmbeddingUnavailable, OllamaLocalEmbeddings, cosine_similarity
from anji_core.memory import LocalMemory


def test_embedding_adapter_rejects_non_loopback_endpoint():
    with pytest.raises(ValueError, match="loopback"):
        OllamaLocalEmbeddings("nomic-embed-text", "https://example.com")


def test_embedding_adapter_rejects_remote_http_endpoint():
    with pytest.raises(ValueError, match="loopback"):
        OllamaLocalEmbeddings("nomic-embed-text", "http://192.0.2.10:11434")


def test_embedding_adapter_reads_local_ollama_vector():
    class Response:
        def __enter__(self):
            return self

        def __exit__(self, *_):
            return False

        def read(self, _limit):
            return json.dumps({"embeddings": [[3.0, 4.0]]}).encode()

    adapter = OllamaLocalEmbeddings("multilingual-e5-small")
    with patch("anji_core.embeddings.urlopen", return_value=Response()):
        vector = adapter.embed("ఉద్యోగం గురించి")

    assert vector == pytest.approx([0.6, 0.8])


def test_embedding_adapter_rejects_missing_vector():
    class Response:
        def __enter__(self):
            return self

        def __exit__(self, *_):
            return False

        def read(self, _limit):
            return b'{"embeddings": []}'

    with patch("anji_core.embeddings.urlopen", return_value=Response()):
        with pytest.raises(EmbeddingUnavailable, match="no embedding"):
            OllamaLocalEmbeddings("model").embed("hello")


def test_cosine_similarity_requires_same_dimensions_and_finite_values():
    assert cosine_similarity([1.0, 0.0], [1.0, 0.0]) == pytest.approx(1.0)
    assert cosine_similarity([1.0], [1.0, 0.0]) == -1.0
    assert cosine_similarity([float("nan")], [1.0]) == -1.0
    assert cosine_similarity(["bad"], [1.0]) == -1.0


def test_memory_uses_local_dense_vectors_and_backfills_old_notes(tmp_path):
    class FakeEmbeddings:
        vectors = {
            "I am looking for work in Hyderabad": [1.0, 0.0],
            "My wedding video project": [0.0, 1.0],
            "udhyogam": [0.9, 0.1],
        }

        def embed(self, text):
            return self.vectors.get(text, [0.0, 1.0])

    path = tmp_path / "memory.json"
    memory = LocalMemory(path)
    memory.add("I am looking for work in Hyderabad")
    memory.add("My wedding video project")

    semantic = LocalMemory(path, embedding_provider=FakeEmbeddings())
    result = semantic.search("udhyogam")
    assert result[0]["text"] == "I am looking for work in Hyderabad"
    assert (tmp_path / "memory.json.vectors.json").is_file()


def test_memory_keeps_saving_when_local_embedding_runtime_is_unavailable(tmp_path):
    class BrokenEmbeddings:
        def embed(self, _text):
            raise EmbeddingUnavailable("model is not running")

    memory = LocalMemory(tmp_path / "memory.json", embedding_provider=BrokenEmbeddings())
    memory.add("keep this note")
    assert memory.all()[0]["text"] == "keep this note"
    assert memory.search("keep") == memory.all()



def test_memory_never_compares_vectors_from_different_models(tmp_path):
    class ModelEmbeddings:
        def __init__(self, model, vector):
            self.model = model
            self.vector = vector

        def embed(self, _text):
            return self.vector

    path = tmp_path / "memory.json"
    LocalMemory(path, ModelEmbeddings("model-a", [1.0, 0.0])).add("career note")
    memory_b = LocalMemory(path, ModelEmbeddings("model-b", [1.0, 0.0]))
    assert memory_b.search("career") == []
    assert len(memory_b._read_vectors()) == 1
