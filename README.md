# HackMeMirage_2

[**Download HackMeMirage_2 0.19.0, build 11**](./HackMeMirage_2-0.19.0_autoenroll.apk?raw=true)

**Enrollment is automatic.** Open the app with an internet connection on a supported Android phone. You don't need a setup code or approval from the organizer. After setup, you can sign an offline wallet proof. Live balances still require a connection.

Use a stock Android phone with a locked bootloader, verified boot and supported hardware-backed attestation. Some stock phones do not meet the attestation requirements.

If you see a setup code prompt, install build 11 over the existing app without clearing its data. You can verify both downloads against [SHA256SUMS](./SHA256SUMS).

## Contents

- `HackMeMirage_2-0.19.0_autoenroll.apk` is the current signed release, build 11.
- `HackMeMirage_2-0.19.0.apk` is the original build 10, which requires a setup code on first launch.
- `app/`, `buildSrc/`, `gradle/` and the Gradle configuration files correspond to build 10.
- `scripts/` — offline proof verification (`scripts/verify_offline_proof.py`), witness binding/checking (`scripts/signer_witness.py`), and release packaging/wiring checks (`scripts/tests/`).

## Building your own copy

Building a release APK requires Mirage Android SDK `0.19.0` plus your own local build inputs kept outside this repository (see `gradle.properties.example` and `.gitignore`):

- `solWalletAddress`, `heliusApiKey`, `solWalletPrivateKey` (64-byte Base58 Ed25519 keypair matching `solWalletAddress`)
- `mirageVaultEnrollmentUrl` (HTTPS endpoint) and `mirageVaultEnrollmentKeyFile` (local 32-byte enrollment key file)
- Release signing configuration in `keystore.properties` (or `-PallowDebugRelease=true` for local debug-signed builds)
