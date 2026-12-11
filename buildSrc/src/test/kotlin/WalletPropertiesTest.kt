import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WalletPropertiesTest {

    private val key = "2Ana1pUpv2ZbMVkwF5FXapYeBEjdxDatLn7nvJkhgTSXbs59SyZSx866bXirPgj8QQVB57uxHJBG1YFvkRbFj4T"
    private val good = "3ELeRTTg5W5hAYaEFznzFV1jknNFkjHqS8ytwvQEQP1Z"
    private val other = "7xKXtg2CW87d97TXJSDpbD5jBkheTqA83TZRuJosgAsU"
    private val helius = "11111111-2222-3333-4444-555555555555"

    private fun addressErrors(address: String?) = walletPropertyErrors(address, helius, key).filter { it.startsWith("Gradle property solWalletAddress ") }

    @Test fun validPropertiesHaveNoErrors() =
        assertEquals(emptyList<String>(), walletPropertyErrors(good, helius, key))

    @Test fun missingAddressNamesProperty() =
        assertTrue(addressErrors(null).single().contains("solWalletAddress"))

    @Test fun nonBase58CharacterFails() =
        assertTrue(addressErrors(good.replaceFirst('3', '0')).single().contains("solWalletAddress"))

    @Test fun shortAddressFails() = assertEquals(1, addressErrors("abc").size)

    @Test fun longAddressFails() = assertEquals(1, addressErrors(good + "abc").size)

    @Test fun blankKeyNamesProperty() =
        assertTrue(walletPropertyErrors(good, "  ", key).single().contains("heliusApiKey"))

    @Test fun nonUuidHeliusKeyNamesPropertyAndTheShape() {
        val message = walletPropertyErrors(good, "k", key).single()
        assertTrue(message.contains("heliusApiKey"))
        assertTrue(message.contains("UUID"))
    }

    @Test fun messageShowsExampleFlag() =
        assertTrue(addressErrors(null).single().contains("-PsolWalletAddress="))

    @Test fun missingPrivateKeyNamesProperty() =
        assertTrue(walletPropertyErrors(good, helius, null).single().contains("solWalletPrivateKey"))

    @Test fun blankPrivateKeyNamesProperty() =
        assertTrue(walletPropertyErrors(good, helius, "   ").single().contains("solWalletPrivateKey"))

    @Test fun addressIsNotAKeypair() =
        assertTrue(walletPropertyErrors(good, helius, good).single().contains("solWalletPrivateKey"))

    @Test fun nonBase58PrivateKeyFails() =
        assertTrue(walletPropertyErrors(good, helius, key.replaceFirst('A', '0')).single().contains("solWalletPrivateKey"))

    @Test fun keypairOfAnotherWalletFails() {
        val message = walletPropertyErrors(other, helius, key).single()
        assertTrue(message.contains("solWalletPrivateKey"))
        assertTrue(message.contains("solWalletAddress"))
    }

    @Test fun privateKeyExampleFlagCarriesNoValue() {
        val message = walletPropertyErrors(good, helius, null).single()
        assertTrue(message.contains("-PsolWalletPrivateKey=<"))
        assertFalse(message.contains(key))
    }

    @Test fun vaultPatternsAreTheShapesTheChecksAccept() {
        assertTrue(Regex(HELIUS_KEY_PATTERN).matches(helius))
        assertTrue(Regex(KEYPAIR_PATTERN).matches(key))
        assertFalse(Regex(KEYPAIR_PATTERN).matches(good))
    }
}
