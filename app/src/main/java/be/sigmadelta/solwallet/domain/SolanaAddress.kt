package be.sigmadelta.solwallet.domain

import java.math.BigInteger

@JvmInline
value class SolanaAddress private constructor(val value: String) {
    companion object {
        private const val ALPHABET = "123456789ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnopqrstuvwxyz"
        private const val KEY_BYTES = 32
        private val BASE = BigInteger.valueOf(58)

        fun parse(raw: String): SolanaAddress? {
            if (raw.isEmpty()) return null
            var number = BigInteger.ZERO
            for (char in raw) {
                val digit = ALPHABET.indexOf(char)
                if (digit < 0) return null
                number = number.multiply(BASE).add(BigInteger.valueOf(digit.toLong()))
            }
            val leadingZeroBytes = raw.takeWhile { it == '1' }.length
            val body = number.toByteArray().dropWhile { it == 0.toByte() }
            return if (leadingZeroBytes + body.size == KEY_BYTES) SolanaAddress(raw) else null
        }
    }
}
