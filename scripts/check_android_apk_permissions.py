#!/usr/bin/env python3
"""Check INTERNET in an APK's merged AndroidManifest.xml using Android aapt."""

import argparse
import os
from pathlib import Path
import shutil
import subprocess
import sys
from typing import Optional


def find_aapt() -> Optional[str]:
    configured = os.environ.get("AAPT")
    if configured:
        on_configured_path = shutil.which(configured)
        if on_configured_path:
            return on_configured_path
        candidate = Path(configured)
        if candidate.is_file() and os.access(candidate, os.X_OK):
            return str(candidate)
        return None
    on_path = shutil.which("aapt")
    if on_path:
        return on_path
    sdk_roots = [os.environ.get("ANDROID_HOME"), os.environ.get("ANDROID_SDK_ROOT")]
    candidates = []
    for sdk_root in filter(None, sdk_roots):
        build_tools = Path(sdk_root) / "build-tools"
        if build_tools.is_dir():
            candidates.extend(
                sorted(
                    build_tools.iterdir(),
                    key=lambda path: tuple(
                        (1, int(part)) if part.isdigit() else (0, part)
                        for part in path.name.split(".")
                    ),
                    reverse=True,
                )
            )
    for directory in candidates:
        candidate = directory / "aapt"
        if candidate.is_file() and os.access(candidate, os.X_OK):
            return str(candidate)
    return None


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("apk", type=Path)
    expectation = parser.add_mutually_exclusive_group(required=True)
    expectation.add_argument("--expect-internet", action="store_true")
    expectation.add_argument("--expect-no-internet", action="store_true")
    args = parser.parse_args()

    if not args.apk.is_file() or args.apk.stat().st_size == 0:
        print(f"ERROR: APK is missing or empty: {args.apk}")
        return 1
    aapt = find_aapt()
    if not aapt:
        print("ERROR: aapt was not found; set AAPT or ANDROID_HOME.")
        return 1
    try:
        result = subprocess.run(
            [aapt, "dump", "xmltree", str(args.apk), "AndroidManifest.xml"],
            capture_output=True,
            text=True,
            check=False,
            timeout=30,
        )
    except (OSError, subprocess.TimeoutExpired) as error:
        print(f"ERROR: could not execute aapt ({error}).")
        return 1
    if result.returncode != 0:
        print(f"ERROR: could not read merged manifest from {args.apk}")
        print(result.stderr.strip() or result.stdout.strip())
        return 1

    has_internet = "android.permission.INTERNET" in result.stdout
    expected = args.expect_internet
    if has_internet != expected:
        expectation_text = "present" if expected else "absent"
        print(f"ERROR: android.permission.INTERNET must be {expectation_text} in {args.apk}.")
        return 1
    print(f"PASS: {args.apk}: INTERNET is {'present' if has_internet else 'absent'} as expected.")
    return 0


if __name__ == "__main__":
    sys.exit(main())
