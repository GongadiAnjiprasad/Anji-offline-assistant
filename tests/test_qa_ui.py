from html.parser import HTMLParser
from pathlib import Path


ROOT = Path(__file__).resolve().parents[1]


class AssetParser(HTMLParser):
    def __init__(self):
        super().__init__()
        self.scripts = []
        self.stylesheets = []

    def handle_starttag(self, tag, attrs):
        attributes = dict(attrs)
        if tag == "script" and attributes.get("src"):
            self.scripts.append(attributes["src"])
        if tag == "link" and attributes.get("rel") == "stylesheet":
            self.stylesheets.append(attributes.get("href"))


def test_qa_console_uses_local_assets_and_links_to_verified_ci_run():
    html = (ROOT / "qa" / "index.html").read_text(encoding="utf-8")
    parser = AssetParser()
    parser.feed(html)
    assert parser.scripts == ["app.js"]
    assert parser.stylesheets == ["styles.css"]
    assert "manual QA console, not an Android emulator" in html
    assert "https://github.com/GongadiAnjiprasad/Anji-offline-assistant/actions/runs/52228233557" in html
    assert (ROOT / "qa" / "app.js").is_file()
    assert (ROOT / "qa" / "styles.css").is_file()
