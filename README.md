# HackMeMirage_2

Android challenge build 0.19.0.

Install `HackMeMirage_2-0.19.0.apk` on a supported Android phone and use the setup code supplied by the challenge organizer. The APK's SHA-256 is listed in `SHA256SUMS`.

## Contents

- `HackMeMirage_2-0.19.0.apk` and `SHA256SUMS` — the signed release challenge APK (`be.sigmadelta.hackmemirage2`, version `0.19.0`) and its SHA-256 digest.
- `app/`, `buildSrc/`, `gradle/`, `build.gradle.kts`, `settings.gradle.kts`, `gradle.properties` — the Android app source and Gradle build configuration used to build the APK.
- `scripts/` — offline proof verification (`scripts/verify_offline_proof.py`), witness binding/checking (`scripts/signer_witness.py`), and release packaging/wiring checks (`scripts/tests/`).

## Building your own copy

Building a release APK requires Mirage Android SDK `0.19.0` plus your own local build inputs kept outside this repository (see `gradle.properties.example` and `.gitignore`):

- `solWalletAddress`, `heliusApiKey`, `solWalletPrivateKey` (64-byte Base58 Ed25519 keypair matching `solWalletAddress`)
- `mirageVaultEnrollmentUrl` (HTTPS endpoint) and `mirageVaultEnrollmentKeyFile` (local 32-byte enrollment key file)
- Release signing configuration in `keystore.properties` (or `-PallowDebugRelease=true` for local debug-signed builds)
