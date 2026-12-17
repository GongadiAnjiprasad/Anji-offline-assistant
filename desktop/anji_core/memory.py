"""Small JSON memory store. Data stays on this device."""
import json
from pathlib import Path
from datetime import datetime, timezone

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
        return data

    def clear(self) -> None:
        self.path.parent.mkdir(parents=True, exist_ok=True)
        self.path.write_text("[]", encoding="utf-8")
