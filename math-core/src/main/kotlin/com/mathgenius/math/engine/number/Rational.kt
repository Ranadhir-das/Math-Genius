package com.mathgenius.math.engine.number

import java.math.BigDecimal
import java.math.BigInteger
import java.math.MathContext
import java.math.RoundingMode

/**
 * Exact arbitrary-precision rational number (`numerator / denominator`) backed by [BigInteger].
 *
 * Always kept in canonical lowest terms with `denominator > 0` and `0` normalized to `0/1`.
 * Eliminates IEEE-754 floating-point drift (e.g., `0.1 + 0.2 == 0.3` exactly) across
 * arithmetic, fractions, percentages, algebra, and equation solving.
 */
class Rational private constructor(
    val numerator: BigInteger,
    val denominator: BigInteger
) : Comparable<Rational> {

    val isZero: Boolean get() = numerator == BigInteger.ZERO
    val isOne: Boolean get() = numerator == BigInteger.ONE && denominator == BigInteger.ONE
    val isNegative: Boolean get() = numerator < BigInteger.ZERO
    val isPositive: Boolean get() = numerator > BigInteger.ZERO
    val isInteger: Boolean get() = denominator == BigInteger.ONE

    operator fun plus(other: Rational): Rational {
        val num = numerator.multiply(other.denominator).add(other.numerator.multiply(denominator))
        val den = denominator.multiply(other.denominator)
        return of(num, den)
    }

    operator fun minus(other: Rational): Rational {
        val num = numerator.multiply(other.denominator).subtract(other.numerator.multiply(denominator))
        val den = denominator.multiply(other.denominator)
        return of(num, den)
    }

    operator fun times(other: Rational): Rational {
        if (this.isZero || other.isZero) return ZERO
        return of(numerator.multiply(other.numerator), denominator.multiply(other.denominator))
    }

    operator fun div(other: Rational): Rational {
        if (other.isZero) throw ArithmeticException("Division by zero is undefined.")
        if (this.isZero) return ZERO
        return of(numerator.multiply(other.denominator), denominator.multiply(other.numerator))
    }

    operator fun unaryMinus(): Rational =
        if (isZero) ZERO else Rational(numerator.negate(), denominator)

    fun abs(): Rational = if (isNegative) -this else this

    fun reciprocal(): Rational {
        if (isZero) throw ArithmeticException("Zero has no reciprocal.")
        return of(denominator, numerator)
    }

    fun pow(exponent: Int): Rational {
        if (kotlin.math.abs(exponent) > MAX_EXPONENT) {
            throw MathLimitExceededException(
                "Exponent $exponent exceeds the offline safety limit of ±$MAX_EXPONENT."
            )
        }
        if (exponent == 0) {
            if (isZero) throw ArithmeticException("0^0 is indeterminate.")
            return ONE
        }
        if (isZero) {
            if (exponent < 0) throw ArithmeticException("Cannot raise zero to a negative power.")
            return ZERO
        }
        if (isOne) return ONE
        val absExp = kotlin.math.abs(exponent)
        val estimatedBits = maxOf(numerator.abs().bitLength(), denominator.bitLength()).toLong() * absExp
        if (estimatedBits > MAX_BIT_LENGTH) {
            throw MathLimitExceededException(
                "Result exceeds safe memory precision for offline mobile calculation."
            )
        }
        val numPow = numerator.pow(absExp)
        val denPow = denominator.pow(absExp)
        return if (exponent > 0) of(numPow, denPow) else of(denPow, numPow)
    }

    /**
     * Returns an exact [BigDecimal] if this fraction has a terminating base-10 expansion
     * (i.e., reduced denominator has only prime factors 2 and 5), or `null` otherwise.
     */
    fun toExactBigDecimalOrNull(): BigDecimal? {
        if (isInteger) return BigDecimal(numerator)
        var d = denominator
        val two = BigInteger.valueOf(2)
        val five = BigInteger.valueOf(5)
        while (d.mod(two) == BigInteger.ZERO) d = d.divide(two)
        while (d.mod(five) == BigInteger.ZERO) d = d.divide(five)
        if (d != BigInteger.ONE) return null
        return BigDecimal(numerator)
            .divide(BigDecimal(denominator))
            .stripTrailingZeros()
            .let { if (it.compareTo(BigDecimal.ZERO) == 0) BigDecimal.ZERO else it }
    }

    fun toBigDecimal(scale: Int = 12): BigDecimal {
        val exact = toExactBigDecimalOrNull()
        if (exact != null && exact.scale() <= scale) return exact
        return BigDecimal(numerator)
            .divide(BigDecimal(denominator), scale, RoundingMode.HALF_UP)
            .stripTrailingZeros()
    }

    fun toDouble(): Double = toBigDecimal(16).toDouble()

    fun toDecimalDisplay(maxDecimals: Int = 6): String {
        val exact = toExactBigDecimalOrNull()
        if (exact != null && exact.scale() <= maxDecimals) {
            return exact.toPlainString()
        }
        return BigDecimal(numerator)
            .divide(BigDecimal(denominator), maxDecimals, RoundingMode.HALF_UP)
            .stripTrailingZeros()
            .toPlainString()
    }

    fun toMixedFractionStringOrNull(): String? {
        if (isInteger) return null
        val absNum = numerator.abs()
        if (absNum < denominator) return null
        val whole = absNum.divide(denominator)
        val rem = absNum.remainder(denominator)
        if (rem == BigInteger.ZERO) return null
        val sign = if (isNegative) "-" else ""
        return "$sign$whole $rem/$denominator"
    }

    fun toExactString(): String =
        if (isInteger) numerator.toString() else "$numerator/$denominator"

    /**
     * Prefers decimal representation when inputs were decimals and expansion terminates cleanly,
     * otherwise returns canonical reduced fraction or integer.
     */
    fun formatPreferred(preferDecimal: Boolean = false): String {
        if (isInteger) return numerator.toString()
        if (preferDecimal) {
            val exact = toExactBigDecimalOrNull()
            if (exact != null && exact.scale() <= 10) {
                return exact.toPlainString()
            }
        }
        return toExactString()
    }

    override fun compareTo(other: Rational): Int =
        numerator.multiply(other.denominator).compareTo(other.numerator.multiply(denominator))

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is Rational) return false
        return numerator == other.numerator && denominator == other.denominator
    }

    override fun hashCode(): Int = 31 * numerator.hashCode() + denominator.hashCode()

    override fun toString(): String = toExactString()

    companion object {
        const val MAX_EXPONENT = 500
        const val MAX_BIT_LENGTH = 8192L

        val ZERO = Rational(BigInteger.ZERO, BigInteger.ONE)
        val ONE = Rational(BigInteger.ONE, BigInteger.ONE)
        val NEG_ONE = Rational(BigInteger.ONE.negate(), BigInteger.ONE)
        val HUNDRED = Rational(BigInteger.valueOf(100), BigInteger.ONE)

        fun of(value: Long): Rational = when (value) {
            0L -> ZERO
            1L -> ONE
            -1L -> NEG_ONE
            else -> Rational(BigInteger.valueOf(value), BigInteger.ONE)
        }

        fun of(value: BigInteger): Rational =
            if (value == BigInteger.ZERO) ZERO else Rational(value, BigInteger.ONE)

        fun of(numerator: Long, denominator: Long): Rational =
            of(BigInteger.valueOf(numerator), BigInteger.valueOf(denominator))

        fun of(numerator: BigInteger, denominator: BigInteger): Rational {
            if (denominator == BigInteger.ZERO) {
                throw ArithmeticException("Division by zero is undefined.")
            }
            if (numerator == BigInteger.ZERO) return ZERO
            if (numerator.abs().bitLength() > MAX_BIT_LENGTH ||
                denominator.abs().bitLength() > MAX_BIT_LENGTH
            ) {
                throw MathLimitExceededException(
                    "Number exceeds safe precision limits for offline mobile calculation."
                )
            }
            var num = numerator
            var den = denominator
            if (den < BigInteger.ZERO) {
                num = num.negate()
                den = den.negate()
            }
            val gcd = num.abs().gcd(den)
            return if (gcd == BigInteger.ONE) {
                Rational(num, den)
            } else {
                Rational(num.divide(gcd), den.divide(gcd))
            }
        }

        /**
         * Parses an integer or decimal literal (e.g., `"42"`, `"-3.125"`, `".5"`) into an exact [Rational].
         */
        fun parseDecimal(raw: String): Rational {
            val cleaned = raw.trim()
            if (cleaned.isEmpty()) throw IllegalArgumentException("Empty number literal.")
            val bd = BigDecimal(cleaned)
            val normalized = if (bd.compareTo(BigDecimal.ZERO) == 0) BigDecimal.ZERO else bd.stripTrailingZeros()
            val scale = normalized.scale()
            return if (scale <= 0) {
                of(normalized.toBigIntegerExact())
            } else {
                val den = BigInteger.TEN.pow(scale)
                of(normalized.unscaledValue(), den)
            }
        }

        fun fromBigDecimal(bd: BigDecimal): Rational = parseDecimal(bd.toPlainString())

        val HIGH_PRECISION_CONTEXT: MathContext = MathContext(24, RoundingMode.HALF_UP)
    }
}

class MathLimitExceededException(message: String) : RuntimeException(message)
