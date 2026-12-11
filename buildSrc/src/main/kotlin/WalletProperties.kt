import java.math.BigInteger

private const val BASE58_ALPHABET = "123456789ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnopqrstuvwxyz"
private const val EXAMPLE_ADDRESS = "7xKXtg2CW87d97TXJSDpbD5jBkheTqA83TZRuJosgAsU"
private val ADDRESS_LENGTH = 32..44
private const val KEYPAIR_BYTES = 64
private const val PUBLIC_KEY_BYTES = 32
private val BASE = BigInteger.valueOf(58)

const val KEYPAIR_PATTERN = "^[1-9A-HJ-NP-Za-km-z]{86,88}$"
const val HELIUS_KEY_PATTERN = "^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$"
private val HELIUS_KEY = Regex(HELIUS_KEY_PATTERN)

fun walletPropertyErrors(address: String?, apiKey: String?, privateKey: String?): List<String> {
    val errors = mutableListOf<String>()
    val addressProblem = when {
        address.isNullOrBlank() -> "is missing"
        address.any { it !in BASE58_ALPHABET } -> "has a character that is not Base58"
        address.length !in ADDRESS_LENGTH -> "must be 32 to 44 characters long, but has ${address.length}"
        else -> null
    }
    if (addressProblem != null) {
        errors += "Gradle property solWalletAddress $addressProblem. " +
            "Set it in ~/.gradle/gradle.properties or pass -PsolWalletAddress=$EXAMPLE_ADDRESS"
    }
    val apiKeyProblem = when {
        apiKey.isNullOrBlank() -> "is missing or blank"
        !HELIUS_KEY.matches(apiKey) -> "must be a UUID-shaped Helius key (the shape the vault selects)"
        else -> null
    }
    if (apiKeyProblem != null) {
        errors += "Gradle property heliusApiKey $apiKeyProblem. " +
            "Set it in ~/.gradle/gradle.properties or pass -PheliusApiKey=<your Helius API key>"
    }
    val keypair = privateKey?.takeIf { it.isNotBlank() }?.let(::decodeBase58)
    val privateKeyProblem = when {
        privateKey.isNullOrBlank() -> "is missing or blank"
        keypair == null -> "has a character that is not Base58"
        keypair.size != KEYPAIR_BYTES -> "must decode to a 64-byte keypair, but decodes to ${keypair.size} bytes"
        encodeBase58(keypair.takeLast(PUBLIC_KEY_BYTES).toByteArray()) != address ->
            "does not belong to solWalletAddress: its public half spells another address"
        else -> null
    }
    if (privateKeyProblem != null) {
        errors += "Gradle property solWalletPrivateKey $privateKeyProblem. " +
            "Set it in ~/.gradle/gradle.properties or pass -PsolWalletPrivateKey=<64-byte Base58 keypair>"
    }
    return errors
}

private fun decodeBase58(text: String): ByteArray? {
    var number = BigInteger.ZERO
    for (char in text) {
        val digit = BASE58_ALPHABET.indexOf(char)
        if (digit < 0) return null
        number = number.multiply(BASE).add(BigInteger.valueOf(digit.toLong()))
    }
    val body = number.toByteArray().dropWhile { it == 0.toByte() }.toByteArray()
    return ByteArray(text.takeWhile { it == '1' }.length) + body
}

private fun encodeBase58(bytes: ByteArray): String {
    var number = BigInteger(1, bytes)
    val digits = StringBuilder()
    while (number > BigInteger.ZERO) {
        val (quotient, remainder) = number.divideAndRemainder(BASE)
        digits.append(BASE58_ALPHABET[remainder.toInt()])
        number = quotient
    }
    return "1".repeat(bytes.takeWhile { it == 0.toByte() }.size) + digits.reverse()
}

fun ByteArray.toOperationHex(): String = joinToString("") { "%02x".format(it) }

fun operationKeypairHex(value: String): String {
    require(value.length in 64..88) { "Invalid operation keypair length" }
    val raw = requireNotNull(decodeBase58(value)) { "Invalid Base58 operation keypair" }
    return try {
        require(raw.size == KEYPAIR_BYTES) { "An operation signer needs a 64-byte Ed25519 keypair" }
        raw.toOperationHex()
    } finally { raw.fill(0) }
}
