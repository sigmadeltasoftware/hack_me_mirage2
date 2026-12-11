package be.sigmadelta.solwallet.domain

import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class SolanaAddressTest {
    @Test fun validAddressParses() = assertNotNull(SolanaAddress.parse("7xKXtg2CW87d97TXJSDpbD5jBkheTqA83TZRuJosgAsU"))

    @Test fun fortyFourCharsThatDecodeToMoreThan32BytesFails() = assertNull(SolanaAddress.parse("z".repeat(44)))

    @Test fun nonBase58Fails() = assertNull(SolanaAddress.parse("0".repeat(44)))

    @Test fun emptyFails() = assertNull(SolanaAddress.parse(""))
}
