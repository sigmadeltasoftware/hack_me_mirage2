from pathlib import Path
import base64
import hashlib
import os
import re
import struct
import sys
import zipfile

ALPHABET = "123456789ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnopqrstuvwxyz"
ED25519_ORDER = 2**252 + 27742317777372353535851937790883648493
# A 64-byte keypair in Base58 is normally 87-88 characters; 86 is kept for a
# leading-zero pair. The public address is 44, so it is not flagged.
BASE58_RE = re.compile(r"^[1-9A-HJ-NP-Za-km-z]{86,88}$")
# A standalone Base58 run in an asset/resource. The lookarounds exclude a
# longer Base58 or Base64 token (the old Base64 false positive ended in '=').
BASE58_RUN_RE = re.compile(rb"(?<![A-Za-z0-9+/=])[1-9A-HJ-NP-Za-km-z]{86,88}(?![A-Za-z0-9+/=])")
READER = "Lbe/sigmadelta/solwallet/secrets/OperationStrings"
PUBLIC_GROUP_METHODS = {(READER + ";", "readTimeLock"), (READER + "$Assets;", "open")}


def b58decode(text: str) -> bytes:
    number = 0
    for char in text:
        number = number * 58 + ALPHABET.index(char)
    body = number.to_bytes((number.bit_length() + 7) // 8, "big") if number else b""
    return b"\x00" * (len(text) - len(text.lstrip("1"))) + body


def configured_secrets() -> dict[str, str]:
    """Prefer the environment the Gradle task passes; fall back to the file."""
    values: dict[str, str] = {}
    if os.environ.get("HELIUS_API_KEY"):
        values["heliusApiKey"] = os.environ["HELIUS_API_KEY"]
    if os.environ.get("SOL_WALLET_PRIVATE_KEY"):
        values["solWalletPrivateKey"] = os.environ["SOL_WALLET_PRIVATE_KEY"]
    if len(values) == 2:
        return values
    properties = Path.home() / ".gradle/gradle.properties"
    if properties.is_file():
        for line in properties.read_text().splitlines():
            match = re.match(r"^(heliusApiKey|solWalletPrivateKey)=(.*)$", line.strip())
            if match and match[1] not in values:
                values[match[1]] = match[2].strip()
    return values


def expanded_key_needles(seed: bytes) -> dict[str, bytes]:
    """Known owner values for the RFC 8032 expansion used by the native wallet signer."""
    digest = hashlib.sha512(seed).digest()
    low, prefix = digest[:32], digest[32:]
    pruned = bytearray(low)
    pruned[0] &= 248
    pruned[31] &= 63
    pruned[31] |= 64
    reduced = int.from_bytes(pruned, "little") % ED25519_ORDER
    scalars = {"hash lower half": low, "pruned scalar": bytes(pruned),
               "reduced scalar": reduced.to_bytes(32, "little")}
    probes = {}
    for kind, raw in {**scalars, "nonce prefix": prefix}.items():
        probes[f"Ed25519 {kind} (32 bytes)"] = raw
        probes[f"Ed25519 {kind} (hex, lower)"] = raw.hex().encode()
        probes[f"Ed25519 {kind} (hex, upper)"] = raw.hex().upper().encode()
        probes[f"Ed25519 {kind} (base64)"] = base64.b64encode(raw).rstrip(b"=")
    # Base64 of the two halves together crosses a 3-byte encoding boundary.
    for kind, raw in scalars.items():
        probes[f"Ed25519 {kind} with nonce prefix (base64)"] = base64.b64encode(raw + prefix).rstrip(b"=")
    return probes


def key_needles(private_key: str | None) -> dict[str, bytes]:
    if not private_key:
        return {}
    keypair = b58decode(private_key)
    if len(keypair) != 64:
        return {}
    seed = keypair[:32]
    return {
        "private key (Base58, UTF-8)": private_key.encode(),
        "private key (Base58, UTF-16LE)": private_key.encode("utf-16-le"),
        "keypair (64 bytes)": keypair,
        "keypair (base64)": base64.b64encode(keypair),
        "private half (32 bytes)": seed,
        "private half (base64)": base64.b64encode(seed),
        "private half (hex, lower)": seed.hex().encode(),
        "private half (hex, upper)": seed.hex().upper().encode(),
        **expanded_key_needles(seed),
    }


def helius_needles(api_key: str | None) -> dict[str, bytes]:
    if not api_key:
        return {}
    return {
        "Helius API key (UTF-8)": api_key.encode(),
        "Helius API key (UTF-16LE)": api_key.encode("utf-16-le"),
    }


def enrollment_needles(key_path: str | None) -> dict[str, bytes]:
    if not key_path:
        return {}
    with Path(key_path).open("rb") as source:
        key = source.read(33)
    if len(key) != 32:
        raise ValueError("expected a 32-byte enrollment key")
    return {
        "enrollment key (raw)": key,
        "enrollment key (hex, lower)": key.hex().encode(),
        "enrollment key (hex, upper)": key.hex().upper().encode(),
        "enrollment key (base64)": base64.b64encode(key).rstrip(b"="),
        "enrollment key (base64url)": base64.urlsafe_b64encode(key).rstrip(b"="),
    }


def dex_strings(data: bytes):
    """Yield the whole strings in a DEX string table (MUTF-8, ASCII-safe here)."""
    if len(data) < 0x44 or not data.startswith(b"dex\n"):
        return
    string_ids_size = int.from_bytes(data[0x38:0x3C], "little")
    string_ids_off = int.from_bytes(data[0x3C:0x40], "little")
    for i in range(string_ids_size):
        start = string_ids_off + i * 4
        if start + 4 > len(data):
            return
        offset = int.from_bytes(data[start:start + 4], "little")
        # ULEB128 length in UTF-16 code units; the bytes that follow are MUTF-8.
        while offset < len(data) and data[offset] & 0x80:
            offset += 1
        offset += 1
        end = data.find(b"\x00", offset)
        if end < 0:
            continue
        yield data[offset:end].decode("utf-8", "replace")


NATIVE_PACKAGE = "Lbe/sigmadelta/solwallet/mirage/"
NATIVE_METHODS = {(NATIVE_PACKAGE + "OfflineOperations;", name)
                  for name in ("readGroup", "signProof")}
NATIVE_METHODS.add((NATIVE_PACKAGE + "NativeVault;", "_mrg_consumeOperation"))
POST_METHODS = {(NATIVE_PACKAGE + "NativeVault;", "_mrg_prepareJsonPost"),
                (NATIVE_PACKAGE + "OfflineOperations;", "prepareJsonPost")}


def native_asset_errors(archive: zipfile.ZipFile, bundle: bool, library: str = "") -> list[str]:
    base = "base/" if bundle else ""
    names = archive.namelist()
    errors = []
    if any(n.startswith(base + "assets/mirage/groups/") or n == base + "assets/mirage/time-lock-v1.txt" for n in names):
        errors.append("legacy operation group or puzzle in release")
    if not re.fullmatch(r"[a-zA-Z0-9_]+", library):
        errors.append("expected vault library name missing")
    else:
        library_path = base + "lib/arm64-v8a/lib" + library + ".so"
        if names.count(library_path) != 1 or archive.read(library_path)[:4] != b"\x7fELF":
            errors.append("expected arm64 vault library missing")
    return errors


def group_asset_errors(archive: zipfile.ZipFile, prefix: str) -> list[str]:
    root = prefix + "mirage/groups/"
    guide = prefix + "mirage/time-lock-v1.txt"
    if archive.namelist().count(guide) != 1 or archive.getinfo(guide).file_size > 8192:
        return ["public puzzle specification missing"]
    text = archive.read(guide)
    if any(field not in text for field in (b"MRGTML01", b"Mirage/time-lock/v1", b"Mirage/operation-string/v1", b"384", b"GCM")):
        return ["public puzzle specification incomplete"]
    portfolio = ("credential", "endpoint", "query", "method", "version", "request")
    records = {root + f"portfolio/{name}.mgs" for name in portfolio} | {root + "prize/keypair.mgs"}
    puzzle = root + "prize/work.mtl"
    names = [entry.filename for entry in archive.infolist() if entry.filename.startswith(root) and not entry.is_dir()]
    if len(names) != len(set(names)) or set(names) != records | {puzzle}:
        return ["operation group asset inventory differs"]
    if any(not 28 <= archive.getinfo(name).file_size <= 65_564 for name in records):
        return ["invalid authenticated entry size"]
    if archive.getinfo(puzzle).file_size != 396:
        return ["invalid time-lock header size"]
    header = archive.read(puzzle)
    if (header[:8] != b"MRGTML01" or int.from_bytes(header[8:12], "big") != 1 << 26
            or not header[12] & 128 or not header[-1] & 1):
        return ["invalid release time-lock parameters"]
    return []


def public_group_methods(data: bytes, strings: list[str], expected=PUBLIC_GROUP_METHODS) -> set[tuple[str, str]]:
    """Read DEX method IDs so an unrelated class named 'open' cannot satisfy the gate."""
    if len(data) < 112 or not data.startswith(b"dex\n"):
        return set()
    ntypes, types_at = struct.unpack_from("<II", data, 0x40)
    nmethods, methods_at = struct.unpack_from("<II", data, 0x58)
    if types_at + 4 * ntypes > len(data) or methods_at + 8 * nmethods > len(data):
        return set()
    types = [index for index, in struct.iter_unpack("<I", data[types_at:types_at + 4 * ntypes])]
    found = set()
    for owner, _, name in struct.iter_unpack("<HHI", data[methods_at:methods_at + 8 * nmethods]):
        if owner < ntypes and types[owner] < len(strings) and name < len(strings):
            method = (strings[types[owner]], strings[name])
            if method in expected:
                found.add(method)
    return found


def defined_native_operations(data: bytes, strings: list[str]) -> set[tuple[str, str]]:
    """Inspect class_data and prototypes. A reference to a method does not define it."""
    u32 = lambda pos: struct.unpack_from("<I", data, pos)[0]
    types_at, protos_at, methods_at = (u32(pos) for pos in (0x44, 0x4c, 0x5c))
    count, classes_at = struct.unpack_from("<II", data, 0x60)
    descriptor = lambda index: strings[u32(types_at + 4 * index)]

    def uleb(pos):
        result = 0
        for shift in range(0, 35, 7):
            byte = data[pos]
            pos += 1
            result |= (byte & 127) << shift
            if byte < 128:
                return result, pos
        raise ValueError("invalid DEX integer")

    found = set()
    for i in range(count):
        cls = classes_at + i * 32
        owner = descriptor(u32(cls))
        if owner not in {NATIVE_PACKAGE + "NativeVault;", NATIVE_PACKAGE + "OfflineOperations;"}:
            continue
        pos = u32(cls + 24)
        if not pos:
            continue
        counts = []
        for _ in range(4):
            value, pos = uleb(pos)
            counts.append(value)
        for _ in range(2 * (counts[0] + counts[1])):
            _, pos = uleb(pos)
        for size in counts[2:]:
            method = 0
            for _ in range(size):
                delta, pos = uleb(pos)
                flags, pos = uleb(pos)
                code, pos = uleb(pos)
                method += delta
                cls_idx, proto_idx, name_idx = struct.unpack_from("<HHI", data, methods_at + 8 * method)
                name = strings[name_idx]
                if (owner, name) not in NATIVE_METHODS | POST_METHODS or descriptor(cls_idx) != owner:
                    continue
                _, result, params = struct.unpack_from("<III", data, protos_at + 12 * proto_idx)
                args = [descriptor(struct.unpack_from("<H", data, params + 4 + 2*j)[0])
                        for j in range(u32(params))] if params else []
                native = name in ("_mrg_consumeOperation", "_mrg_prepareJsonPost")
                if native:
                    expected, returns = ["I", "[B", "Ljava/util/function/Function;"], "[B"
                    if name == "_mrg_prepareJsonPost":
                        returns = "Ljava/lang/Object;"
                elif name == "prepareJsonPost":
                    expected, returns = ["Ljava/lang/String;"], NATIVE_PACKAGE + "OfflineOperations$JsonPost;"
                elif name == "readGroup":
                    expected, returns = ["Ljava/lang/String;"], "Ljava/util/Map;"
                else:
                    expected, returns = ["Ljava/lang/String;", "[B"], "[B"
                if (descriptor(result) == returns and args == expected and flags & 0x9 == 0x9
                        and bool(flags & 0x100) == native and bool(code) != native):
                    found.add((owner, name))
    return found


def main() -> int:
    apk = sys.argv[1] if len(sys.argv) > 1 else os.environ.get("APK")
    if not apk or not Path(apk).is_file():
        print("usage: apk_secrets_scan.py <apk-or-aab>", file=sys.stderr)
        return 2
    values = configured_secrets()
    probes = key_needles(values.get("solWalletPrivateKey"))
    probes.update(helius_needles(values.get("heliusApiKey")))
    probes.update({"receipt " + label: value for label, value in key_needles(os.environ.get("MIRAGE_RECEIPT_KEYPAIR")).items()})
    try:
        probes.update(enrollment_needles(os.environ.get("MIRAGE_VAULT_ENROLLMENT_KEY_FILE")))
    except (OSError, ValueError):
        print("Could not read the enrollment key for the package scan", file=sys.stderr)
        return 2
    hits = []
    asset_errors = []
    require_groups = "--require-operation-groups" in sys.argv[2:]
    require_post = "--require-vault-post" in sys.argv[2:]
    require_native = require_post or "--require-native-operations" in sys.argv[2:]
    group_methods = set()
    native_methods = set()
    with zipfile.ZipFile(apk) as archive:
        if require_groups:
            prefix = "base/assets/" if Path(apk).suffix == ".aab" else "assets/"
            asset_errors = group_asset_errors(archive, prefix)
        if require_native:
            asset_errors.extend(native_asset_errors(archive, Path(apk).suffix == ".aab", os.environ.get("MIRAGE_VAULT_LIBRARY", "")))
        entries = archive.infolist()
        for info in entries:
            data = archive.read(info)
            if re.search(rb"mrggrp1_[0-9a-f]{64}", data):
                hits.append(("plaintext operation group key", info.filename, ""))
            if info.filename.endswith(".dex"):
                strings = list(dex_strings(data))
                if require_groups:
                    group_methods.update(public_group_methods(data, strings))
                if require_native:
                    try:
                        native_methods.update(defined_native_operations(data, strings))
                        native_methods.update(public_group_methods(data, strings))
                    except (IndexError, struct.error, ValueError):
                        asset_errors.append("invalid operation DEX tables")
                for text in strings:
                    if BASE58_RE.fullmatch(text) and len(b58decode(text)) == 64:
                        hits.append(("keypair-shaped Base58 (DEX string)", info.filename, text))
            for match in BASE58_RUN_RE.finditer(data):
                text = match.group().decode("ascii")
                if len(b58decode(text)) == 64:
                    hits.append(("keypair-shaped Base58 (asset)", info.filename, text))
            for kind, needle in probes.items():
                if needle in data:
                    hits.append((kind, info.filename, ""))
    if require_groups and group_methods != PUBLIC_GROUP_METHODS:
        asset_errors.append("public puzzle reader or asset callback missing from DEX method IDs")
    required_methods = NATIVE_METHODS | POST_METHODS if require_post else NATIVE_METHODS
    if require_native and (not required_methods.issubset(native_methods) or native_methods & PUBLIC_GROUP_METHODS):
        asset_errors.append("native operation ABI differs or a legacy solver remains")
    for kind, entry, value in hits:
        if value:
            fingerprint = hashlib.sha256(value.encode()).hexdigest()[:16]
            print(f"FOUND {kind} in {entry}: sha256:{fingerprint}")
        else:
            print(f"FOUND {kind} in {entry}")

    outcome = "not ok" if hits or asset_errors else "ok"
    print(f"{outcome} 1 - package scan: {len(entries)} entries, {2 + len(probes)} probes, {len(hits)} hits, {len(asset_errors)} packaging errors")
    for error in asset_errors:
        print(f"FAILED: {error}")
    return 1 if hits or asset_errors else 0


if __name__ == "__main__":
    sys.exit(main())
