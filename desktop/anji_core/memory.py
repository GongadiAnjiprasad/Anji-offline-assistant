""""Small JSON memory store. Data stays on this device."""
import json
import re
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
    words = re.findall(r"[\\w\\u0C00-\\u0C7F]+", text.casefold(), flags=re.UNICODE)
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
    def __init__(self, path: str | Path):
        self.path = Path(path)

    def add(self, text: str) -> None:
        item = text.strip()
        if not item:
            raise ValueError("Memory cannot be empty")
        self.path.parent.mkdir(parents=True, exist_ok=True)
        items = self.all()
        items.append({"text": item, "created_at": datetime.now(timezone.utc).isoformat()})
        self.path.write_text(json.dumps(items, ensure_ascii=False, indent=2), encoding="utf-8")

    def all(self) -> list[dict]:
        if not self.path.exists():
            return []
        data = json.loads(self.path.read_text(encoding="utf-8"))
        if not isinstance(data, list):
            raise ValueError("Memory file must contain a JSON list")
        return [item for item in data if isinstance(item, dict) and isinstance(item.get("text"), str)]

    def search(self, query: str, limit: int = 8) -> list[dict]:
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
        self.path.write_text("[]", encoding="utf-8")
"