"""Owner-side release scan fixtures from RFC 8032 section 7.1, TEST 1."""
import base64
import os
from pathlib import Path
import subprocess
import sys
import tempfile
import zipfile

SCANNER = Path(__file__).with_name("apk_secrets_scan.py")
NAME = "scripts/tests/wallet_material_test.py::release_rejects_expanded_wallet_material"

# Public RFC test key. The canonical scalar was checked independently using libsodium.
KEYPAIR_B58 = "49W385L4rePHy6PAaQUovbD2aacgN4HsKXSMeUzRg4fmwXszN91JuMFrQRj3vMDpZuRF3ZknQBuRBoWQJEfXstMw"
PUBLIC = bytes.fromhex("d75a980182b10ab7d54bfed3c964073a0ee172f3daa62325af021a68f707511a")
HASH_HALF = bytes.fromhex("357c83864f2833cb427a2ef1c00a013cfdff2768d980c0a3a520f006904de90f")
PRUNED = bytes.fromhex("307c83864f2833cb427a2ef1c00a013cfdff2768d980c0a3a520f006904de94f")
REDUCED = bytes.fromhex("7c2cac12e69be96ae9065065462385e8fcff2768d980c0a3a520f006904de90f")
PREFIX = bytes.fromhex("9b4f0afe280b746a778684e75442502057b7473a03f08f96f5a38e9287e01f8f")


def scan(path: Path, entries: dict[str, bytes], enrollment_key: Path | None = None):
    with zipfile.ZipFile(path, "w", compression=zipfile.ZIP_DEFLATED) as archive:
        for name, value in entries.items():
            archive.writestr(name, value)
    # Isolate tests from the release operator's configuration.
    env = {**os.environ, "SOL_WALLET_PRIVATE_KEY": KEYPAIR_B58,
           "HELIUS_API_KEY": "test-only-service-key", "MIRAGE_RECEIPT_KEYPAIR": "",
           "MIRAGE_VAULT_ENROLLMENT_KEY_FILE": str(enrollment_key) if enrollment_key else ""}
    return subprocess.run([sys.executable, "-B", str(SCANNER), str(path)],
                          env=env, capture_output=True, text=True)


def check():
    scalar_forms = {"hash-half": HASH_HALF, "pruned": PRUNED, "reduced": REDUCED}
    leaks = {}
    for kind, raw in {**scalar_forms, "nonce-prefix": PREFIX}.items():
        leaks[kind + ".bin"] = raw
        leaks[kind + ".hex"] = raw.hex().encode()
        leaks[kind + ".HEX"] = raw.hex().upper().encode()
        leaks[kind + ".b64"] = base64.b64encode(raw)
        leaks[kind + ".unpadded"] = base64.b64encode(raw).rstrip(b"=")
    for kind, raw in scalar_forms.items():
        leaks[kind + "-expanded.bin"] = raw + PREFIX
        leaks[kind + "-expanded.hex"] = (raw + PREFIX).hex().encode()
        leaks[kind + "-expanded.b64"] = base64.b64encode(raw + PREFIX)
    public = {"identity.bin": PUBLIC, "identity.hex": PUBLIC.hex().encode(),
              "identity.b64": base64.b64encode(PUBLIC)}
    with tempfile.TemporaryDirectory() as temp:
        enrollment_key = Path(temp) / "enrollment.key"
        key = bytes(range(224, 256))
        enrollment_key.write_bytes(key)
        enrollment_leaks = {
            "key.bin": key,
            "key.hex": key.hex().encode(),
            "key.HEX": key.hex().upper().encode(),
            "key.b64": base64.b64encode(key),
            "key.b64url": base64.urlsafe_b64encode(key).rstrip(b"="),
        }
        for suffix, base in (("apk", "assets/"), ("aab", "base/assets/")):
            path = Path(temp) / f"wallet.{suffix}"
            clean = scan(path, {base + name: value for name, value in public.items()}, enrollment_key)
            assert clean.returncode == 0, "package with only public identity was rejected"

            entries = {base + name: value for name, value in leaks.items()}
            failed = scan(path, entries)
            assert failed.returncode == 1, f"{suffix} accepted exposed wallet signing material"
            found = {line.split(" in ", 1)[1] for line in failed.stdout.splitlines()
                     if line.startswith("FOUND Ed25519 ")}
            assert found == set(entries), f"missing {suffix} detections: {sorted(set(entries) - found)}"
            output = (failed.stdout + failed.stderr).encode()
            assert all(value not in output for value in leaks.values()), "scan printed key material"

            entries = {base + name: value for name, value in enrollment_leaks.items()}
            leaked = scan(path, entries, enrollment_key)
            assert leaked.returncode == 1, f"{suffix} accepted the enrollment key"
            found = {line.split(" in ", 1)[1] for line in leaked.stdout.splitlines()
                     if line.startswith("FOUND enrollment key ")}
            assert found == set(entries), f"missing {suffix} enrollment key detections"
            output = (leaked.stdout + leaked.stderr).encode()
            assert all(value not in output for value in enrollment_leaks.values()), "scan printed the enrollment key"


if __name__ == "__main__":
    try:
        check()
    except AssertionError:
        print(f"test {NAME} ... FAILED")
        raise
    print(f"test {NAME} ... ok")
    print("test result: ok. 1 passed; 0 failed; 0 ignored; 0 measured; 0 filtered out")
