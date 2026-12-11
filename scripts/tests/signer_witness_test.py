"""Use synthetic inputs to check the release owner's detached witness verifier."""
from hashlib import sha256
from pathlib import Path
import subprocess
import sys
import tempfile

NAME = "scripts/tests/signer_witness_test.py::binds_signed_apk_and_domain"
SCRIPT = Path(__file__).resolve().parents[1] / "signer_witness.py"


def check():
    with tempfile.TemporaryDirectory() as tmp:
        root = Path(tmp)
        apk, props, report = (root / name for name in ("app.apk", "inputs.properties", "manifest.json"))
        first, second = (bytes([i]) * 32 for i in (1, 2))
        lines = [f"{i}={sha256(value).hexdigest()}\n" for i, value in enumerate((first, second), 1)]
        apk.write_bytes(b"signed test package")
        props.write_text("".join(lines))

        def run(*args, submitted=""):
            return subprocess.run([sys.executable, "-B", SCRIPT, *args], input=submitted,
                                  text=True, capture_output=True)

        bound = run("bind", apk, props, report, "1", "2")
        assert bound.returncode == 0, bound.stderr
        assert first.hex() not in report.read_text()
        assert run("check", apk, report, "1", submitted=first.hex() + "\n").returncode == 0
        assert run("check", apk, report, "2", submitted=second.hex()).returncode == 0
        assert run("check", apk, report, "2", submitted=first.hex()).returncode != 0
        assert run("check", apk, report, "1", submitted="00").returncode != 0
        apk.write_bytes(b"other signed test package")
        assert run("check", apk, report, "1", submitted=first.hex()).returncode != 0
        original = report.read_bytes()
        for invalid in (lines[0], "".join(lines + [lines[0]]), lines[0] + "2=invalid\n"):
            props.write_text(invalid)
            assert run("bind", apk, props, report, "1", "2").returncode != 0
            assert report.read_bytes() == original


if __name__ == "__main__":
    try:
        check()
    except AssertionError:
        print(f"test {NAME} ... FAILED")
        raise
    print(f"test {NAME} ... ok")
    print("test result: ok. 1 passed; 0 failed; 0 ignored; 0 measured; 0 filtered out")
