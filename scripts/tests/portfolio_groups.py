"""Check release wiring that mock transport tests cannot see."""
from pathlib import Path
import re

ROOT = Path(__file__).resolve().parents[2]
NAME = "scripts/tests/portfolio_groups.py::portfolio_uses_isolated_groups"


def check():
    check_enrollment()
    action = (ROOT / "app/src/main/java/be/sigmadelta/solwallet/OfflineProofAction.kt").read_text()
    assert 'modifier = Modifier.navigationBarsPadding().fillMaxWidth()' in action, "offline button overlaps system navigation"
    build = (ROOT / "app/build.gradle.kts").read_text()
    assert 'providers.gradleProperty("mirageExpectedWalletAddress")' in build
    assert 'check(solWalletAddress == expectedAddress)' in build
    assert 'offlineAttestationSigningCertificate.set(enrollmentCertificate)' in build
    app = (ROOT / "app/src/main/java/be/sigmadelta/solwallet/SolWalletApp.kt").read_text()
    release = (ROOT / "app/src/release/java/be/sigmadelta/solwallet/ProtectedWallet.kt").read_text()
    assert "ProtectedWallet.initialize(this)" in app and "OfflineDeviceAdmission.initialize(context)" in release
    assert 'offlineJsonPost("helius")' in build
    assert '"--require-vault-post"' in build
    assert 'versionName = "0.19.0"' in build
    assert 'com.libmorgana:mirage-annotations:0.19.0' in build
    settings = (ROOT / "settings.gradle.kts").read_text()
    assert settings.count('version "0.19.0"') == 3
    assert 'signer-witness-sha256.properties' in build
    expected = {"portfolio/method", "portfolio/version", "portfolio/request",
                "helius/endpoint", "helius/query", "helius/credential"}
    for declaration in ("offlineStrings", "offlineHoneyStrings"):
        fields = re.findall(rf'{declaration}\.put\("([^"]+)"', build)
        assert sorted(fields) == sorted(expected), (declaration, fields)
    real_fields = dict(re.findall(r'offlineStrings\.put\("([^"]+)", (.+)\)$', build, re.MULTILINE))
    honey_fields = dict(re.findall(r'offlineHoneyStrings\.put\("([^"]+)", (.+)\)$', build, re.MULTILINE))
    assert real_fields == {
        "helius/endpoint": '"https://mainnet.helius-rpc.com/"', "helius/query": '"api-key"',
        "helius/credential": 'providers.gradleProperty("heliusApiKey")',
        "portfolio/method": '"getAssetsByOwner"', "portfolio/version": '"2.0"', "portfolio/request": '"home"',
    }
    assert honey_fields["helius/endpoint"] == '"https://portfolio.invalid/"'
    assert all(value.startswith('"') and value.endswith('"') for value in honey_fields.values())
    assert 'proofSigner(1, "wallet", providers.gradleProperty("solWalletPrivateKey")' in build
    assert 'proofSigner(2, "receipt",' in build and build.count("honeyOnIntegrityFailure = true") == 2
    assert 'https://portfolio.invalid/' in build and 'mirageGenerateNativeVaultRelease' in build
    assert 'val releaseGroups' not in build and 'timeLockedStrings.put("prize/keypair", privateKey)' not in build
    assert 'time-lock' not in (ROOT / "app/proguard-rules.pro").read_text()
    app = (ROOT / "app/src/main/java/be/sigmadelta/solwallet/SolWalletApp.kt").read_text()
    assert 'withContext(Dispatchers.IO)' in app
    assert 'openRpc = { openOnWorker(ProtectedWallet::portfolio) }' in app
    assert 'postJson = { body -> withContext(Dispatchers.IO) { ProtectedWallet.post(assets, body) } }' in app
    assert all('solWalletPrivateKey' not in line for line in build.splitlines() if 'offlineStrings.put(' in line)
    release = (ROOT / "app/src/release/java/be/sigmadelta/solwallet/ProtectedWallet.kt").read_text()
    assert re.findall(r'OfflineOperations\.readGroup\("([^"]+)"\)', release) == ["portfolio"]
    assert 'OfflineOperations.prepareJsonPost("helius")' in release
    assert 'OfflineOperations.signProof(' in release and 'OfflineGroupKeys' not in release and 'readTimeLock' not in release


def check_enrollment():
    package = "java/be/sigmadelta/solwallet"
    activity = (ROOT / "app/src/main" / package / "MainActivity.kt").read_text()
    setup = (ROOT / "app/src/release" / package / "WalletSetup.kt").read_text()
    assert "BackgroundEnrollment.start(" in setup, "release must start the SDK worker automatically"
    assert re.search(r"WalletSetup\(app.walletAddress\) \{\s+val state by viewModel\.state", activity), "protected model must wait for verification"
    assert "proofAction =" in activity.split("WalletSetup(app.walletAddress) {", 1)[1]
    assert "if (state == State.READY) {\n        content()" in setup and setup.count("content()") == 1
    assert "WalletPreview(address" in setup and "Setting up your wallet" not in setup
    assert "val ticket by lazy { fetchTicket(endpoint) }" in setup, "offline launches must skip ticket requests"
    assert "VaultEnrollment.https(endpoint) { ticket }" in setup
    assert "Setup code" not in setup and "TextField" not in setup
    assert "State.UNSUPPORTED" in setup and "State.RECOVERY_REQUIRED" in setup
    assert "rememberSaveable" not in setup
    assert "session.close()" in setup
    manifest = (ROOT / "app/src/release/AndroidManifest.xml").read_text()
    assert "android.permission.ACCESS_NETWORK_STATE" in manifest, "reconnect notifications need network state"
    assert "State.WAITING_FOR_NETWORK" in setup and "enrollment::retry" in setup
    debug = (ROOT / "app/src/debug" / package / "WalletSetup.kt").read_text()
    assert "content()" in debug and "VaultEnrollment" not in debug
    build = (ROOT / "app/build.gradle.kts").read_text()
    assert 'providers.gradleProperty("mirageStagingEnrollment")' in build
    assert 'applicationId = "be.sigmadelta.hackmemirage2"' in build, "challenge shares the earlier release package"
    assert 'if (stagingEnrollment) applicationIdSuffix = ".staging"' in build, "staging shares the reference package"
    assert "vaultEnrollmentKeyFile.set(layout.file(enrollmentKeyFile))" in build
    assert "dependsOn(verifyVaultEnrollmentInputs)" in build
    assert "capsulinkConfidentiality(CapsuleProgramConfidentiality.LOCAL_HARDENED)" in build


if __name__ == "__main__":
    try:
        check()
    except AssertionError:
        print(f"test {NAME} ... FAILED")
        raise
    print(f"test {NAME} ... ok")
    print("test result: ok. 1 passed; 0 failed; 0 ignored; 0 measured; 0 filtered out")
