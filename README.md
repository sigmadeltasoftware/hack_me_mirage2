# HackMeMirage_2

[**Download HackMeMirage_2 0.19.0, build 11**](./HackMeMirage_2-0.19.0_autoenroll.apk?raw=true)

**Enrollment is automatic.** Open the app with an internet connection on a supported Android phone. You don't need a setup code or approval from the organizer. After setup, you can sign an offline wallet proof. Live balances still require a connection.

**Upgrading from build 10?** If you see a setup code prompt, install build 11 over the existing app without clearing its data. Build 10 requires a code that isn’t included here and uses the same device verification policy. You can verify both downloads against [SHA256SUMS](./SHA256SUMS).

## Which phones can enroll?

**Build 11 requires Android Remote Key Provisioning (RKP).** There is no model allowlist. We verified first-time setup and an upgrade from build 10 on a Pixel 6a.

Use the official APK on a stock phone with a locked bootloader and green verified boot. Android must provide a remotely provisioned, hardware-backed attestation for a generated RSA-2048 wrapping key. A trusted execution environment (TEE) or StrongBox can qualify. The server checks the certificate chain against trusted Google roots and current revocation data, the app’s package, version and signing certificate, and a fresh enrollment challenge.

### “This phone doesn’t support the device verification required for this wallet.”

Build 11 shows this message when the server identifies a **factory-provisioned** attestation chain. Even a locked phone with green verified boot can return one. This describes what the phone supplied on that attempt. A slow Keystore request or HTTP 403 alone cannot tell you why enrollment failed.

If the phone supports RKP, install any available system updates, leave it online and reopen the app later. Reinstalling the wallet or clearing its data cannot provision Android’s attestation keys. If the phone can only supply factory-provisioned attestation, you’ll need another device.

If the problem persists, report the model, Android build, app build, exact message and approximate time of the attempt in UTC. Please keep full logs and certificate chains private.

## Background enrollment source preview

This branch contains a source update for the next release. The downloadable APKs are unchanged. In the updated app, the public wallet address appears immediately and can be copied while verification runs. Balances and signing remain unavailable until the hardware key is verified.

Temporary connection failures retry silently. After a longer outage, the app listens for a validated connection. A factory-provisioned certificate leaves the public address available and the protected features closed. **Restore access** is reserved for a previously saved key that Android can no longer read.

## Contents

- `HackMeMirage_2-0.19.0_autoenroll.apk` is the current signed release, build 11.
- `HackMeMirage_2-0.19.0.apk` is the original build 10, which requires a setup code on first launch.
- `app/`, `buildSrc/`, `gradle/` and the Gradle configuration files contain the background enrollment source preview based on build 11.
- `scripts/` — offline proof verification (`scripts/verify_offline_proof.py`), witness binding/checking (`scripts/signer_witness.py`), and release packaging/wiring checks (`scripts/tests/`).

## Building your own copy

Building a release APK requires the updated Mirage Android SDK `0.19.0` native producer and plugin that generate `BackgroundEnrollment`, plus your own local build inputs kept outside this repository (see `gradle.properties.example` and `.gitignore`):

- `solWalletAddress`, `heliusApiKey`, `solWalletPrivateKey` (64-byte Base58 Ed25519 keypair matching `solWalletAddress`)
- `mirageVaultEnrollmentUrl` (HTTPS endpoint) and `mirageVaultEnrollmentKeyFile` (local 32-byte enrollment key file)
- Release signing configuration in `keystore.properties` (or `-PallowDebugRelease=true` for local debug-signed builds)
