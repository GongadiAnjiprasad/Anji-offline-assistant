from pathlib import Path
import subprocess
import sys
import zipfile


ROOT = Path(__file__).resolve().parents[1]
REPORTER = ROOT / "scripts" / "report_android_apk_contents.py"


def test_apk_report_groups_sizes_and_does_not_modify_apk(tmp_path):
    apk = tmp_path / "sample.apk"
    with zipfile.ZipFile(apk, "w", compression=zipfile.ZIP_STORED) as archive:
        archive.writestr("assets/speech-model/tts-vits/model.onnx", b"t" * 100)
        archive.writestr("lib/arm64-v8a/libmitra.so", b"n" * 50)
        archive.writestr("classes.dex", b"d" * 10)
        archive.writestr("assets/other.txt", b"a" * 5)
    before = apk.read_bytes()

    result = subprocess.run(
        [sys.executable, str(REPORTER), str(apk), "--limit", "2"],
        capture_output=True,
        text=True,
        check=False,
    )

    assert result.returncode == 0, result.stdout + result.stderr
    assert "Telugu TTS: entries=1 uncompressed=100 compressed=100" in result.stdout
    assert "Native libraries: entries=1 uncompressed=50 compressed=50" in result.stdout
    assert "assets/speech-model/tts-vits/model.onnx: uncompressed=100 compressed=100" in result.stdout
    assert "::notice::Lite APK largest entry assets/speech-model/tts-vits/model.onnx:" in result.stdout
    assert apk.read_bytes() == before
