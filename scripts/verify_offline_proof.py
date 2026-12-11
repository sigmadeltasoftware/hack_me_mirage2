#!/usr/bin/env python3
"""Verify the offline proof shown by HackMeMirage using an independently supplied public key."""
import argparse
import json
from pathlib import Path
import sys
from cryptography.exceptions import InvalidSignature
from cryptography.hazmat.primitives.asymmetric.ed25519 import Ed25519PublicKey


def fixed_hex(value, size):
    raw = bytes.fromhex(value)
    if len(raw) != size:
        raise ValueError(f"expected {size} bytes")
    return raw


def verify(public, operation, challenge, nonce, signature):
    slot = {"wallet": 1, "receipt": 2}[operation]
    message = b"Mirage/offline-proof/v1\0" + bytes([slot]) + fixed_hex(challenge, 32) + fixed_hex(nonce, 32)
    key = Ed25519PublicKey.from_public_bytes(fixed_hex(public[operation + "_public_hex"], 32))
    key.verify(fixed_hex(signature, 64), message)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("public_keys", type=Path)
    parser.add_argument("operation", choices=("wallet", "receipt"))
    parser.add_argument("challenge")
    parser.add_argument("nonce")
    parser.add_argument("signature")
    args = parser.parse_args()
    try:
        verify(json.loads(args.public_keys.read_text()), args.operation, args.challenge, args.nonce, args.signature)
    except (OSError, KeyError, ValueError, InvalidSignature):
        print("Proof verification failed", file=sys.stderr)
        return 1
    print("Valid offline " + args.operation + " proof")
    return 0


if __name__ == "__main__":
    sys.exit(main())
