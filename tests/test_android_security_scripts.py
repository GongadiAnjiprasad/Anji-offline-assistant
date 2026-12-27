import os
from pathlib import Path
import subprocess
import sys


ROOT = Path(__file__).resolve().parents[1]
CHECKER = ROOT / "scripts" / "check_android_apk_permissions.py"


def run_checker(tmp_path: Path, *, internet: bool, expectation: str, aapt: Path | None = None):
    apk = tmp_path / "sample.apk"
    apk.write_bytes(b"test apk placeholder")
    if aapt is None:
        aapt = tmp_path / "aapt"
        aapt.write_text(
            "#!/usr/bin/env python3\n"
            "import os\n"
            "print('E: uses-permission')\n"
            "if os.environ.get('FAKE_INTERNET') == '1':\n"
            "    print('A: android:name=\"android.permission.INTERNET\"')\n"
        )
        aapt.chmod(0o755)
    env = os.environ.copy()
    env["AAPT"] = str(aapt)
    env["FAKE_INTERNET"] = "1" if internet else "0"
    return subprocess.run(
        [sys.executable, str(CHECKER), str(apk), expectation],
        env=env,
        capture_output=True,
        text=True,
        check=False,
    )


def test_merged_apk_checker_accepts_matching_permission_states(tmp_path):
    offline = run_checker(tmp_path, internet=False, expectation="--expect-no-internet")
    assert offline.returncode == 0, offline.stdout + offline.stderr
    assert "INTERNET is absent" in offline.stdout

    online = run_checker(tmp_path, internet=True, expectation="--expect-internet")
    assert online.returncode == 0, online.stdout + online.stderr
    assert "INTERNET is present" in online.stdout


def test_merged_apk_checker_rejects_permission_mismatch(tmp_path):
    result = run_checker(tmp_path, internet=True, expectation="--expect-no-internet")
    assert result.returncode == 1
    assert "must be absent" in result.stdout


def test_missing_configured_aapt_is_a_clean_error(tmp_path):
    result = run_checker(
        tmp_path,
        internet=False,
        expectation="--expect-no-internet",
        aapt=tmp_path / "does-not-exist",
    )
    assert result.returncode == 1
    assert "aapt was not found" in result.stdout


def test_source_manifest_audit_enforces_variant_isolation():
    result = subprocess.run(
        [sys.executable, str(ROOT / "scripts" / "check_android_manifest_security.py")],
        capture_output=True,
        text=True,
        check=False,
    )
    assert result.returncode == 0, result.stdout + result.stderr
    assert "all offline build types remove library-contributed INTERNET" in result.stdout
    assert "online variant isolates INTERNET" in result.stdout
