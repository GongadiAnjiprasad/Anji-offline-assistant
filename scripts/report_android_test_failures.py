#!/usr/bin/env python3
"""Print concise GitHub Actions annotations for failed Android XML tests."""

from pathlib import Path
import sys
import xml.etree.ElementTree as ET


def workflow_text(value: str, limit: int = 2000) -> str:
    """Flatten and escape text for a GitHub workflow command."""
    flattened = " ".join(value.split())
    if len(flattened) > limit:
        flattened = flattened[: limit - 3] + "..."
    return flattened.replace("%", "%25").replace("\r", "%0D").replace("\n", "%0A")


def main() -> int:
    if len(sys.argv) != 2:
        print("usage: report_android_test_failures.py ANDROID_TEST_RESULTS_DIR", file=sys.stderr)
        return 2

    root = Path(sys.argv[1])
    reports = sorted(root.glob("**/*.xml"))
    if not reports:
        print(f"::error::No Android instrumentation XML reports found under {root}")
        return 0

    failures: list[tuple[str, str, str]] = []
    for report in reports:
        variant = report.parent.name
        try:
            document = ET.parse(report)
        except (ET.ParseError, OSError) as exc:
            print(f"::error::{workflow_text(f'Could not parse {report}: {exc}')}")
            continue
        for case in document.getroot().iter("testcase"):
            failure = next(
                (child for child in case if child.tag in {"failure", "error"}),
                None,
            )
            if failure is None:
                continue
            classname = case.attrib.get("classname", "unknown-class")
            name = case.attrib.get("name", "unknown-test")
            detail = failure.attrib.get("message") or "".join(failure.itertext())
            failures.append((variant, f"{classname}.{name}", detail))

    for variant, test_name, detail in failures[:100]:
        print(f"::error::{workflow_text(f'[{variant}] {test_name}: {detail}')}")
    print(f"::notice::Android XML failure summary: {len(failures)} failed test(s) in {len(reports)} report(s).")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
