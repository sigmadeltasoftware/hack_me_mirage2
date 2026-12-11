package be.sigmadelta.solwallet.ui

import java.math.BigDecimal
import java.util.Locale
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test

class FormatTest {
    private val original = Locale.getDefault()

    @After fun restoreLocale() = Locale.setDefault(original)

    @Test fun usdUsesUsLocaleEvenOnBelgianDevice() {
        Locale.setDefault(Locale.forLanguageTag("nl-BE"))
        assertEquals("$1,234.56", formatUsd(BigDecimal("1234.564")))
    }

    @Test fun usdRoundsHalfUp() = assertEquals("$0.01", formatUsd(BigDecimal("0.005")))

    @Test fun tinyAmountIsPlain() = assertEquals("0.000001", formatAmount(BigDecimal("0.0000012")))

    @Test fun hugeAmountIsPlain() = assertEquals("12,000,000,000", formatAmount(BigDecimal("1.2E10")))

    @Test fun amountStripsZeros() = assertEquals("1.5", formatAmount(BigDecimal("1.500000000")))
}
