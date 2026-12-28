#!/usr/bin/env python3
"""Report the largest entries in an Android APK without modifying it."""

from __future__ import annotations

import argparse
import os
from collections import defaultdict
from pathlib import Path
import zipfile


GROUP_PREFIXES = (
    ("assets/speech-model/tts-vits/", "Telugu TTS"),
    ("assets/speech-model/tts-vits-en/", "English TTS"),
    ("assets/speech-model/whisper-multilingual/", "Whisper ASR"),
    ("assets/wake-word/", "Wake-word ASR"),
    ("assets/local-brain/", "Local brain"),
    ("lib/", "Native libraries"),
)


def group_for(name: str) -> str:
    for prefix, label in GROUP_PREFIXES:
        if name.startswith(prefix):
            return label
    if name.startswith("assets/"):
        return "Other assets"
    if name.startswith("classes") and name.endswith(".dex"):
        return "DEX"
    if name == "resources.arsc":
        return "Resources"
    return "Other"


def annotation_text(value: str) -> str:
    """Escape text used in a GitHub Actions workflow command."""
    return value.replace("%", "%25").replace("\r", "%0D").replace("\n", "%0A")


def make_report(apk_path: Path, limit: int) -> tuple[list[str], list[str]]:
    with zipfile.ZipFile(apk_path) as apk:
        entries = [item for item in apk.infolist() if not item.is_dir()]

    groups: dict[str, list[zipfile.ZipInfo]] = defaultdict(list)
    for item in entries:
        groups[group_for(item.filename)].append(item)

    lines = [
        f"Lite APK: {apk_path}",
        f"Lite APK exact size: {os.path.getsize(apk_path)} bytes",
        "Content groups (uncompressed / compressed entry payload):",
    ]
    annotations: list[str] = []
    group_rows = sorted(
        groups.items(),
        key=lambda row: sum(item.file_size for item in row[1]),
        reverse=True,
    )
    for label, items in group_rows:
        uncompressed = sum(item.file_size for item in items)
        compressed = sum(item.compress_size for item in items)
        row = (
            f"  {label}: entries={len(items)} "
            f"uncompressed={uncompressed} compressed={compressed}"
        )
        lines.append(row)
        if len(annotations) < 6:
            annotations.append(f"Lite APK group {label}: {uncompressed} bytes uncompressed; {compressed} bytes compressed")

    lines.append("Largest entries by uncompressed size:")
    by_uncompressed = sorted(entries, key=lambda item: item.file_size, reverse=True)
    for item in by_uncompressed[:limit]:
        lines.append(
            f"  {item.filename}: uncompressed={item.file_size} compressed={item.compress_size}"
        )
    for item in by_uncompressed[: min(8, limit)]:
        annotations.append(
            f"Lite APK largest entry {item.filename}: {item.file_size} bytes uncompressed; "
            f"{item.compress_size} bytes compressed"
        )

    lines.append("Largest entries by compressed size:")
    by_compressed = sorted(entries, key=lambda item: item.compress_size, reverse=True)
    for item in by_compressed[:limit]:
        lines.append(
            f"  {item.filename}: uncompressed={item.file_size} compressed={item.compress_size}"
        )
    return lines, annotations


def main() -> None:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("apk", type=Path)
    parser.add_argument("--limit", type=int, default=10, help="entries per size ranking (default: 10)")
    args = parser.parse_args()
    if args.limit < 1:
        parser.error("--limit must be at least 1")

    lines, annotations = make_report(args.apk, args.limit)
    for line in lines:
        print(line)
    for annotation in annotations:
        print(f"::notice::{annotation_text(annotation)}")


if __name__ == "__main__":
    main()
