#!/usr/bin/env python3
"""Bind detached signer commitments to an APK, or check a submitted witness from stdin."""
import argparse
import hashlib
import hmac
import json
import os
from pathlib import Path
import re
import sys
import tempfile

SCHEMA = "mirage-offline-witness/1"
HEX32 = re.compile(r"[0-9a-f]{64}")


def apk_digest(apk):
    digest = hashlib.sha256()
    with apk.open("rb") as stream:
        for block in iter(lambda: stream.read(1024 * 1024), b""):
            digest.update(block)
    return digest.hexdigest()


def valid_domain(value):
    return re.fullmatch(r"[1-9][0-9]{0,2}", value) is not None and int(value) <= 255


def bind(apk, properties, output, domains):
    commitments = {}
    for line in properties.read_text(encoding="ascii").splitlines():
        name, _, digest = line.partition("=")
        if not valid_domain(name) or name in commitments or not HEX32.fullmatch(digest):
            raise ValueError("invalid or duplicate signer commitment")
        commitments[name] = digest
    if set(domains) != commitments.keys() or len(domains) != len(commitments):
        raise ValueError("signer commitments differ from the configured domains")
    manifest = {"schema": SCHEMA, "apk_sha256": apk_digest(apk), "witness_sha256": commitments}
    output.parent.mkdir(parents=True, exist_ok=True)
    with tempfile.NamedTemporaryFile("w", dir=output.parent, delete=False, encoding="ascii") as tmp:
        try:
            json.dump(manifest, tmp, sort_keys=True, indent=2)
            tmp.write("\n")
            tmp.close()
            os.replace(tmp.name, output)
        finally:
            Path(tmp.name).unlink(missing_ok=True)


def verify_witness(apk, report, domain, witness):
    manifest = json.loads(report.read_text(encoding="ascii"))
    if not isinstance(manifest, dict) or manifest.get("schema") != SCHEMA:
        return False
    if manifest.get("apk_sha256") != apk_digest(apk):
        return False
    commitments = manifest.get("witness_sha256")
    if not valid_domain(domain) or not isinstance(commitments, dict):
        return False
    expected = commitments.get(domain)
    if not isinstance(expected, str) or not HEX32.fullmatch(expected) or not HEX32.fullmatch(witness):
        return False
    return hmac.compare_digest(hashlib.sha256(bytes.fromhex(witness)).hexdigest(), expected)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    commands = parser.add_subparsers(dest="command", required=True)
    attach = commands.add_parser("bind")
    attach.add_argument("apk", type=Path)
    attach.add_argument("properties", type=Path)
    attach.add_argument("output", type=Path)
    attach.add_argument("domains", nargs="+")
    check = commands.add_parser("check")
    check.add_argument("apk", type=Path)
    check.add_argument("report", type=Path)
    check.add_argument("domain")
    args = parser.parse_args()
    try:
        if args.command == "bind":
            bind(args.apk, args.properties, args.output, args.domains)
        else:
            submitted = sys.stdin.read(67)
            if len(submitted) == 67 or not verify_witness(args.apk, args.report, args.domain, submitted.rstrip("\r\n")):
                print("Witness verification failed", file=sys.stderr)
                return 1
            print("Witness matches the signed APK and signer domain")
    except (OSError, ValueError) as error:
        print(f"Witness {args.command} failed: {error}", file=sys.stderr)
        return 1
    return 0


if __name__ == "__main__":
    sys.exit(main())
