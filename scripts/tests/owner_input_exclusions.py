"""Verify that Git ignores local secrets without hiding the checked-in defaults."""

import re
import shutil
import subprocess
from pathlib import Path
from tempfile import TemporaryDirectory

ROOT = Path(__file__).resolve().parents[2]
NAME = "scripts/tests/owner_input_exclusions.py::owner_inputs_are_ignored"
PRIVATE = {
    ".secrets/example",
    "release.gradle.properties",
    "wallet-keypair.json",
    "wallet-pkcs8.pem",
    "keystore.properties",
    "apk-signing.p12",
    "apk-signing-password",
    "enrollment/release-key",
    "enrollment/setup-code",
    "server/enrollment/tls-password",
}

try:
    with TemporaryDirectory() as repo:
        git = ["git", "-C", repo, "-c", "core.excludesFile=/dev/null"]
        subprocess.run(git + ["init", "--quiet", "--template="], check=True)
        shutil.copyfile(ROOT / ".gitignore", Path(repo) / ".gitignore")
        result = subprocess.run(
            git + ["check-ignore", "--no-index", "--stdin"],
            input="\n".join(sorted(PRIVATE | {"gradle.properties", "gradle.properties.example"})) + "\n",
            capture_output=True,
            text=True,
        )
        assert result.returncode in (0, 1), "git check-ignore failed"
        assert set(result.stdout.splitlines()) == PRIVATE, "private file exclusions differ"
    defaults = (ROOT / "gradle.properties").read_text()
    assert not re.search(r"^\s*solWalletPrivateKey(?:\s|[:=]|$)", defaults, re.MULTILINE), "wallet key property in tracked defaults"
except AssertionError:
    print(f"test {NAME} ... FAILED")
    raise
print(f"test {NAME} ... ok")
