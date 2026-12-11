import io
from pathlib import Path
import struct
import sys
import unittest
import zipfile
from apk_secrets_scan import (NATIVE_PACKAGE, PUBLIC_GROUP_METHODS, READER, defined_native_operations,
                             group_asset_errors, native_asset_errors, public_group_methods)


class GroupAssetsTest(unittest.TestCase):
    def archive(self, prefix, steps=1 << 26, omit=None):
        data = io.BytesIO()
        with zipfile.ZipFile(data, "w") as archive:
            archive.writestr(prefix + "mirage/time-lock-v1.txt", (Path(__file__).resolve().parents[2] /
                            "app/src/debug/assets/mirage/time-lock-v1.txt").read_bytes())
            modulus = bytes([0x80]) + bytes(382) + bytes([1])
            files = {f"portfolio/{name}.mgs": bytes(29) for name in
                     ("credential", "endpoint", "query", "method", "version", "request")}
            files["prize/keypair.mgs"] = bytes(29)
            files["prize/work.mtl"] = b"MRGTML01" + steps.to_bytes(4, "big") + modulus
            for name, content in files.items():
                if name != omit:
                    archive.writestr(prefix + "mirage/groups/" + name, content)
        return zipfile.ZipFile(data)

    def test_assets_and_release_work_are_present_in_both_containers(self):
        for prefix in ("assets/", "base/assets/"):
            with self.archive(prefix) as z:
                self.assertEqual([], group_asset_errors(z, prefix))
            with self.archive(prefix, steps=1024) as z:
                self.assertTrue(group_asset_errors(z, prefix))
            with self.archive(prefix, omit="prize/keypair.mgs") as z:
                self.assertTrue(group_asset_errors(z, prefix))

    def test_native_packages_reject_legacy_prize_and_require_native_library(self):
        for bundle in (False, True):
            base = "base/" if bundle else ""
            for native, old, clean in ((True, "", True), (False, "", False),
                                       (True, "mirage/groups/prize/keypair.mgs", False),
                                       (True, "mirage/time-lock-v1.txt", False)):
                buffer = io.BytesIO()
                with zipfile.ZipFile(buffer, "w") as archive:
                    if native: archive.writestr(base + "lib/arm64-v8a/libfixture.so", b"\x7fELFfixture")
                    if old: archive.writestr(base + "assets/" + old, b"fixture")
                with zipfile.ZipFile(buffer) as archive:
                    self.assertEqual(not native_asset_errors(archive, bundle, 'fixture'), clean)

    def test_native_method_needs_definition_and_exact_shape(self):
        owner = NATIVE_PACKAGE + "NativeVault;"
        name = "_mrg_consumeOperation"
        strings = [owner, "I", "[B", "Ljava/util/function/Function;", name]
        dex = bytearray(230)
        dex[:8] = b"dex\n039\0"
        for header, offset in ((0x44,112), (0x4c,128), (0x5c,140), (0x64,148)):
            struct.pack_into("<I", dex, header, offset)
        struct.pack_into("<I", dex, 0x60, 1)
        struct.pack_into("<IIII", dex, 112, 0,1,2,3)       # type descriptors
        struct.pack_into("<III", dex, 128, 0,2,180)        # byte[] result, params at 180
        struct.pack_into("<HHI", dex, 140, 0,0,4)
        struct.pack_into("<I", dex, 148+24, 200)           # class_data
        struct.pack_into("<IHHH", dex, 180, 3,1,2,3)
        dex[200:208] = bytes([0,0,1,0, 0,0x89,0x02,0])   # one public static native method
        self.assertEqual({(owner,name)}, defined_native_operations(dex, strings))
        post = "_mrg_prepareJsonPost"
        strings[4] = post
        self.assertEqual(set(), defined_native_operations(dex, strings), "the sender must not return bytes")
        # Add an Object return descriptor without changing the byte-array argument.
        strings.append("Ljava/lang/Object;")
        struct.pack_into("<I", dex, 0x44, len(dex))
        dex.extend(struct.pack("<IIIII", 0, 1, 2, 3, 5))
        struct.pack_into("<I", dex, 132, 4)
        self.assertEqual({(owner,post)}, defined_native_operations(dex, strings))
        strings[4] = name
        struct.pack_into("<I", dex, 132, 2)
        struct.pack_into("<H", dex, 184, 2)                # first argument is byte[] instead of int
        self.assertEqual(set(), defined_native_operations(dex, strings))
        struct.pack_into("<H", dex, 184, 1)
        dex[202] = 0                                      # leave only a method reference
        self.assertEqual(set(), defined_native_operations(dex, strings))

    def test_public_callback_name_belongs_to_the_reader_interface(self):
        strings = [READER + ";", READER + "$Assets;", "Lelsewhere;", "readTimeLock", "open", "renamed"]
        dex = bytearray(112)
        dex[:8] = b"dex\n039\0"
        struct.pack_into("<II", dex, 0x40, 3, 112)
        struct.pack_into("<II", dex, 0x58, 3, 124)
        dex.extend(struct.pack("<III", 0, 1, 2))
        for owner, name in ((0, 3), (2, 4), (1, 5)):
            dex.extend(struct.pack("<HHI", owner, 0, name))
        self.assertEqual({(READER + ";", "readTimeLock")}, public_group_methods(dex, strings))
        struct.pack_into("<I", dex, len(dex) - 4, 4)
        self.assertEqual(PUBLIC_GROUP_METHODS, public_group_methods(dex, strings))


if __name__ == "__main__":
    if len(sys.argv) == 1:
        unittest.main()
    test = sys.argv[1]
    method = test.split("::")[1]
    result = unittest.main(argv=[sys.argv[0], f"GroupAssetsTest.{method}"], exit=False).result
    ok = result.wasSuccessful() and result.testsRun == 1
    print(f"test {test} ... {'ok' if ok else 'FAILED'}")
    if ok:
        print("test result: ok. 1 passed; 0 failed; 0 ignored; 0 measured; 0 filtered out")
    sys.exit(0 if ok else 1)
