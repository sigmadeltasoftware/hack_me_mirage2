import com.libmorgana.mirage.offline.CapsuleProgramConfidentiality
import com.libmorgana.mirage.tasks.GenerateNativeVaultSourceTask
import com.libmorgana.mirage.tasks.GenerateOfflineStringGroupsTask
import java.net.URI
import java.util.Properties
import javax.inject.Inject
import org.gradle.process.ExecOperations

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    id("com.libmorgana.mirage")
}

val solWalletAddress: String? = providers.gradleProperty("solWalletAddress").orNull
val heliusApiKey: String? = providers.gradleProperty("heliusApiKey").orNull
val solWalletPrivateKey: String? = providers.gradleProperty("solWalletPrivateKey").orNull

walletPropertyErrors(solWalletAddress, heliusApiKey, solWalletPrivateKey).let { errors ->
    if (errors.isNotEmpty()) throw GradleException(errors.joinToString("\n"))
}
providers.gradleProperty("mirageExpectedWalletAddress").orNull?.let { expectedAddress ->
    check(solWalletAddress == expectedAddress) { "Effective wallet differs from the independent evaluation pin" }
}

abstract class VerifyReleaseSecrets : DefaultTask() {
    @get:Inject abstract val execOps: ExecOperations
    @get:InputFile abstract val apk: RegularFileProperty
    @get:InputFile abstract val scanScript: RegularFileProperty
    @get:Internal abstract val privateKey: Property<String>
    @get:Internal abstract val heliusApiKey: Property<String>
    @get:Internal abstract val receiptKey: Property<String>
    @get:InputFile @get:PathSensitive(PathSensitivity.NONE) abstract val enrollmentKey: RegularFileProperty
    @get:Input abstract val vaultLibrary: Property<String>

    @TaskAction
    open fun verify() {
        val result = execOps.exec {
            commandLine("python3", scanScript.get().asFile.absolutePath, apk.get().asFile.absolutePath, "--require-vault-post")
            environment("HELIUS_API_KEY", heliusApiKey.get())
            environment("SOL_WALLET_PRIVATE_KEY", privateKey.get())
            environment("MIRAGE_RECEIPT_KEYPAIR", receiptKey.getOrElse(""))
            environment("MIRAGE_VAULT_ENROLLMENT_KEY_FILE", enrollmentKey.get().asFile.absolutePath)
            environment("MIRAGE_VAULT_LIBRARY", vaultLibrary.get())
            setIgnoreExitValue(true)
        }
        if (result.exitValue != 0) throw GradleException("release secrets scan failed for ${apk.get().asFile}")
    }
}

abstract class VerifyReleaseApk : VerifyReleaseSecrets() {
    @get:InputFile abstract val witnessScript: RegularFileProperty
    @get:InputFile abstract val witnessCommitments: RegularFileProperty
    @get:OutputFile abstract val witnessReport: RegularFileProperty

    @TaskAction
    override fun verify() {
        super.verify()
        val domains = if (receiptKey.getOrElse("").isEmpty()) listOf("1") else listOf("1", "2")
        execOps.exec {
            commandLine(listOf("python3", witnessScript.get().asFile.absolutePath, "bind",
                apk.get().asFile.absolutePath, witnessCommitments.get().asFile.absolutePath,
                witnessReport.get().asFile.absolutePath) + domains)
        }
    }
}

// Debug uses the same group boundaries with its existing public puzzle fixture.
val debugGroups = tasks.register<GenerateOfflineStringGroupsTask>("generateDebugOperationGroups") {
    packageName.set("be.sigmadelta.solwallet.secrets")
    vaultStrings.put("helius/credential", providers.gradleProperty("heliusApiKey"))
    vaultStrings.put("helius/endpoint", "https://mainnet.helius-rpc.com/")
    vaultStrings.put("helius/query", "api-key")
    vaultStrings.put("portfolio/method", "getAssetsByOwner")
    vaultStrings.put("portfolio/version", "2.0")
    vaultStrings.put("portfolio/request", "home")
    timeLockedStrings.put("prize/keypair", "2Ana1pUpv2ZbMVkwF5FXapYeBEjdxDatLn7nvJkhgTSXbs59SyZSx866bXirPgj8QQVB57uxHJBG1YFvkRbFj4T")
    squarings.set(1024)
    variantName.set("debug")
}

val secondarySigner = providers.gradleProperty("mirageReceiptKeypair")
val enrollmentKeyFile = providers.gradleProperty("mirageVaultEnrollmentKeyFile").map { rootProject.file(it) }
val enrollmentEndpoint = providers.gradleProperty("mirageVaultEnrollmentUrl").map { raw ->
    val uri = URI(raw)
    require(uri.scheme == "https" && uri.host != null && uri.userInfo == null &&
        uri.query == null && uri.fragment == null && (uri.port == -1 || uri.port in 1..65535)) {
        "mirageVaultEnrollmentUrl must be an HTTPS URL without credentials, a query, or a fragment"
    }
    uri.toASCIIString()
}
val enrollmentCertificate = providers.gradleProperty("mirageVaultEnrollmentCertificateSha256")
    .orElse("c1f77d0542a3981fe58c4e52477330f065cf97dafb2a10ade730c6f40a74aa4a")
val stagingEnrollment = providers.gradleProperty("mirageStagingEnrollment")
    .map(String::toBooleanStrict).getOrElse(false)
val verifyVaultEnrollmentInputs = tasks.register("verifyVaultEnrollmentInputs") {
    doLast {
        check(enrollmentEndpoint.isPresent) { "Set mirageVaultEnrollmentUrl for the enrolled wallet release" }
        check(enrollmentKeyFile.isPresent) { "Set mirageVaultEnrollmentKeyFile for the enrolled wallet release" }
    }
}

android {
    namespace = "be.sigmadelta.solwallet"
    compileSdk = 36

    defaultConfig {
        applicationId = "be.sigmadelta.hackmemirage2"
        minSdk = 28
        targetSdk = 36
        versionCode = 11
        versionName = "0.19.0"
        buildConfigField("boolean", "HAS_RECEIPT_PROOF", secondarySigner.isPresent.toString())
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        buildConfigField("String", "SOL_WALLET_ADDRESS", "\"$solWalletAddress\"")
    }

    val allowDebugRelease = providers.gradleProperty("allowDebugRelease").map { it.toBooleanStrict() }.getOrElse(false)
    val keystoreProperties = Properties()
    val keystorePropertiesFile = rootProject.file("keystore.properties")
    val hasReleaseKeystore = keystorePropertiesFile.isFile
    if (hasReleaseKeystore) keystoreProperties.load(keystorePropertiesFile.inputStream())
    if (!hasReleaseKeystore && !allowDebugRelease) {
        throw GradleException(
            "keystore.properties is missing: the release build must carry the release identity. " +
                "Create release.keystore and keystore.properties (see README), or pass -PallowDebugRelease=true on purpose.",
        )
    }
    signingConfigs {
        if (hasReleaseKeystore) {
            create("release") {
                storeFile = rootProject.file(keystoreProperties.getProperty("storeFile"))
                storePassword = keystoreProperties.getProperty("storePassword")
                keyAlias = keystoreProperties.getProperty("keyAlias")
                keyPassword = keystoreProperties.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        getByName("debug") {
            vcsInfo { include = false }
        }
        release {
            if (stagingEnrollment) applicationIdSuffix = ".staging"
            vcsInfo { include = false }
            isMinifyEnabled = true
            isShrinkResources = true
            signingConfig = signingConfigs.getByName(if (hasReleaseKeystore) "release" else "debug")
            buildConfigField("String", "VAULT_ENROLLMENT_URL", "\"${enrollmentEndpoint.getOrElse("")}\"")
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }
}

androidComponents {

    onVariants(selector().all()) { variant ->
        val capitalized = variant.name.replaceFirstChar { it.uppercaseChar() }
        val legacySecrets = tasks.register<Delete>("remove${capitalized}LegacyWalletSecrets") {
            val secretPackage = "be/sigmadelta/solwallet/secrets"
            delete(layout.buildDirectory.dir("generated/walletSecrets/generateWalletSecrets$capitalized"))
            delete(layout.buildDirectory.file("tmp/kotlin-classes/${variant.name}/$secretPackage/WalletSecrets.class"))
            if (variant.name == "release") {
                delete(layout.buildDirectory.dir("generated/mirage/operation-groups/release"))
                for (root in listOf("tmp/kotlin-classes/release", "intermediates/classes/release/transformReleaseClassesWithAsm/dirs")) {
                    for (name in listOf("WalletSecrets", "OfflineGroupKeys")) {
                        delete(layout.buildDirectory.file("$root/$secretPackage/$name.class"))
                    }
                }
            }
        }
        tasks.matching { it.name == "pre${capitalized}Build" }.configureEach {
            dependsOn(legacySecrets)
            if (variant.name == "debug") dependsOn(debugGroups)
            if (variant.name == "release") dependsOn(verifyVaultEnrollmentInputs)
        }
    }
}

android.sourceSets.getByName("debug") {
    val sources = debugGroups.flatMap { it.outputDirectory.dir("src") }
    java.srcDir(sources)
    kotlin.srcDir(sources)
    assets.srcDir(debugGroups.flatMap { it.outputDirectory.dir("assets") })
}

mirage {

    enabled.set(true)
    production {
        enable()
        capsulinkConfidentiality(CapsuleProgramConfidentiality.LOCAL_HARDENED)
    }
    nativeKeyVault {
        offlineAttestationSigningCertificate.set(enrollmentCertificate)
        vaultEnrollmentKeyFile.set(layout.file(enrollmentKeyFile))
        offlineJsonPost("helius")
        offlineStrings.put("helius/endpoint", "https://mainnet.helius-rpc.com/")
        offlineStrings.put("helius/credential", providers.gradleProperty("heliusApiKey"))
        offlineStrings.put("helius/query", "api-key")
        offlineStrings.put("portfolio/method", "getAssetsByOwner")
        offlineStrings.put("portfolio/version", "2.0")
        offlineStrings.put("portfolio/request", "home")
        offlineHoneyStrings.put("helius/endpoint", "https://portfolio.invalid/")
        offlineHoneyStrings.put("helius/credential", "00000000-0000-4000-8000-000000000000")
        offlineHoneyStrings.put("helius/query", "demo-key")
        offlineHoneyStrings.put("portfolio/method", "getFixturePortfolio")
        offlineHoneyStrings.put("portfolio/version", "1.0")
        offlineHoneyStrings.put("portfolio/request", "preview")
        proofSigner(1, "wallet", providers.gradleProperty("solWalletPrivateKey").map(::operationKeypairHex), honeyOnIntegrityFailure = true)
        if (secondarySigner.isPresent) proofSigner(2, "receipt", secondarySigner.map(::operationKeypairHex), honeyOnIntegrityFailure = true)
        credentialPatterns.add(KEYPAIR_PATTERN)
        credentialPatterns.add(HELIUS_KEY_PATTERN)
    }
}

tasks.withType<GenerateNativeVaultSourceTask>().configureEach {
    if (name == "mirageGenerateNativeVaultRelease") dependsOn(verifyVaultEnrollmentInputs)
}

tasks.withType<VerifyReleaseSecrets>().configureEach {
    enrollmentKey.set(layout.file(enrollmentKeyFile))
    vaultLibrary.set(providers.provider { tasks.named<GenerateNativeVaultSourceTask>("mirageGenerateNativeVaultRelease").get().libraryBaseName.get() })
}

val verifyReleaseSecrets = tasks.register<VerifyReleaseApk>("verifyReleaseSecrets") {
    apk.set(layout.buildDirectory.file("outputs/apk/release/app-release.apk"))
    scanScript.set(rootProject.file("scripts/tests/apk_secrets_scan.py"))
    witnessScript.set(rootProject.file("scripts/signer_witness.py"))
    witnessCommitments.set(tasks.named<GenerateNativeVaultSourceTask>("mirageGenerateNativeVaultRelease")
        .flatMap { it.operationVerificationDir.file("signer-witness-sha256.properties") })
    witnessReport.set(layout.buildDirectory.file("outputs/apk/release/signer-witness.json"))
    outputs.upToDateWhen { false } // Recheck the owner's scan inputs on every qualification.
    heliusApiKey.set(providers.gradleProperty("heliusApiKey"))
    privateKey.set(providers.gradleProperty("solWalletPrivateKey"))
    receiptKey.set(secondarySigner.orElse(""))
}

tasks.matching { it.name == "assembleRelease" }.configureEach { finalizedBy(verifyReleaseSecrets) }

val verifyBundleSecrets = tasks.register<VerifyReleaseSecrets>("verifyBundleSecrets") {
    apk.set(layout.buildDirectory.file("outputs/bundle/release/app-release.aab"))
    scanScript.set(rootProject.file("scripts/tests/apk_secrets_scan.py"))
    heliusApiKey.set(providers.gradleProperty("heliusApiKey"))
    privateKey.set(providers.gradleProperty("solWalletPrivateKey"))
    receiptKey.set(secondarySigner.orElse(""))
    mustRunAfter("bundleRelease")
}

tasks.matching { it.name == "bundleRelease" }.configureEach { finalizedBy(verifyBundleSecrets) }

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

dependencies {
    compileOnly("com.libmorgana:mirage-annotations:0.19.0")
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.ui.tooling.preview)
    implementation(libs.compose.material3)
    implementation(libs.ktor.client.core)
    implementation(libs.ktor.client.okhttp)
    implementation(libs.ktor.client.content.negotiation)
    implementation(libs.ktor.serialization.kotlinx.json)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.coil.compose)
    implementation(libs.coil.network.okhttp)
    debugImplementation(libs.compose.ui.tooling)
    debugImplementation(libs.compose.ui.test.manifest)

    testImplementation(libs.junit)
    testImplementation(libs.ktor.client.mock)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.turbine)

    androidTestImplementation(platform(libs.compose.bom))
    androidTestImplementation(libs.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.junit)
}
