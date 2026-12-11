package be.sigmadelta.solwallet.ui

import java.math.BigDecimal
import java.math.RoundingMode
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale

private fun usFormat(pattern: String) = DecimalFormat(pattern, DecimalFormatSymbols(Locale.US)).apply {
    roundingMode = RoundingMode.HALF_UP
    isParseBigDecimal = true
}

fun formatUsd(value: BigDecimal): String = usFormat("$#,##0.00").format(value)

fun formatAmount(value: BigDecimal): String = usFormat("#,##0.######").format(value)
