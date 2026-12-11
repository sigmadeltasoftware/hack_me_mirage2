package be.sigmadelta.solwallet.domain

import java.math.BigDecimal

data class Holding(
    val id: String,
    val symbol: String,
    val name: String,
    val amount: BigDecimal,
    val usdValue: BigDecimal?,
    val imageUrl: String?,
    val isNative: Boolean,
) {
    companion object {

        const val NATIVE_SOL_ID = "native-sol"
    }
}

class Portfolio private constructor(
    val holdings: List<Holding>,
    val totalUsd: BigDecimal,
    val unpricedCount: Int,
) {
    override fun equals(other: Any?): Boolean =
        other is Portfolio &&
            holdings == other.holdings &&
            totalUsd.compareTo(other.totalUsd) == 0 &&
            unpricedCount == other.unpricedCount

    override fun hashCode(): Int = 31 * (31 * holdings.hashCode() + totalUsd.stripTrailingZeros().hashCode()) + unpricedCount

    override fun toString(): String = "Portfolio(totalUsd=$totalUsd, unpricedCount=$unpricedCount, holdings=$holdings)"

    companion object {

        private val ORDER = compareByDescending<Holding> { it.isNative }
            .thenBy { it.usdValue == null }
            .thenByDescending { it.usdValue }
            .thenBy(String.CASE_INSENSITIVE_ORDER) { it.symbol }

        fun of(holdings: List<Holding>): Portfolio {
            val unique = holdings.distinctBy { it.id }
            return Portfolio(
                holdings = unique.sortedWith(ORDER),
                totalUsd = unique.mapNotNull { it.usdValue }.fold(BigDecimal.ZERO, BigDecimal::add),
                unpricedCount = unique.count { it.usdValue == null },
            )
        }
    }
}
