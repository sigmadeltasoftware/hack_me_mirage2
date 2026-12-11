package be.sigmadelta.solwallet.domain

import java.math.BigDecimal
import org.junit.Assert.assertEquals
import org.junit.Test

class PortfolioTest {
    private fun h(sym: String, usd: String?, native: Boolean = false, amount: String = "1") =
        Holding(sym, sym, sym, BigDecimal(amount), usd?.let(::BigDecimal), null, native)

    @Test fun unpricedHoldingNeverChangesTotal() {
        val p = Portfolio.of(listOf(h("USDC", "10.00"), h("BONK", null, amount = "12000000000")))
        assertEquals(0, BigDecimal("10.00").compareTo(p.totalUsd))
        assertEquals(1, p.unpricedCount)
    }

    @Test fun solFirstThenPricedDescThenUnpricedBySymbol() {
        val p = Portfolio.of(
            listOf(h("ZZZ", null), h("JUP", "5"), h("SOL", "1", native = true), h("AAA", null), h("USDC", "50")),
        )
        assertEquals(listOf("SOL", "USDC", "JUP", "AAA", "ZZZ"), p.holdings.map { it.symbol })
    }

    @Test fun emptyPortfolioTotalsZero() =
        assertEquals(0, BigDecimal.ZERO.compareTo(Portfolio.of(emptyList()).totalUsd))

    @Test fun sameIdIsKeptOnceAndCountedOnce() {
        val p = Portfolio.of(listOf(h("USDC", "5"), h("USDC", "5"), h("SOL", "1", native = true)))
        assertEquals(listOf("SOL", "USDC"), p.holdings.map { it.id })
        assertEquals(0, BigDecimal("6").compareTo(p.totalUsd))
    }
}
