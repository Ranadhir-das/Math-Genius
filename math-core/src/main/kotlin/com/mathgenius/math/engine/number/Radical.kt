package com.mathgenius.math.engine.number

import java.math.BigDecimal
import java.math.BigInteger
import java.math.MathContext
import java.math.RoundingMode
import kotlin.math.abs
import kotlin.math.cbrt
import kotlin.math.pow
import kotlin.math.sqrt

/**
 * Exact integer and rational radical simplification helpers for square roots (index 2)
 * and cube roots (index 3).
 */
data class SimplifiedRadical(
    val coefficient: Rational,
    val radicand: BigInteger,
    val rootIndex: Int = 2,
    val isImaginary: Boolean = false
) {
    val isPureRational: Boolean get() = !isImaginary && radicand == BigInteger.ONE
    val isZero: Boolean get() = coefficient.isZero || radicand == BigInteger.ZERO

    fun toDoubleOrNull(): Double? {
        if (isImaginary) return null
        if (isZero) return 0.0
        val coeffVal = coefficient.toDouble()
        val rootVal = when (rootIndex) {
            2 -> sqrt(radicand.toDouble())
            3 -> cbrt(radicand.toDouble())
            else -> radicand.toDouble().pow(1.0 / rootIndex)
        }
        return coeffVal * rootVal
    }

    fun formatExact(): String {
        if (isZero) return "0"
        val iSuffix = if (isImaginary) "i" else ""
        if (radicand == BigInteger.ONE) {
            if (!isImaginary) return coefficient.toExactString()
            return when {
                coefficient == Rational.ONE -> "i"
                coefficient == Rational.NEG_ONE -> "-i"
                coefficient.isInteger -> "${coefficient.numerator}i"
                else -> "(${coefficient.toExactString()})i"
            }
        }

        val rootSymbol = when (rootIndex) {
            2 -> "√$radicand"
            3 -> "∛$radicand"
            else -> "${rootIndex}√$radicand"
        }

        val num = coefficient.numerator
        val den = coefficient.denominator
        val sign = if (num < BigInteger.ZERO) "-" else ""
        val absNum = num.abs()

        val numeratorPart = when {
            absNum == BigInteger.ONE -> "$rootSymbol$iSuffix"
            else -> "$absNum$rootSymbol$iSuffix"
        }
        return if (den == BigInteger.ONE) {
            "$sign$numeratorPart"
        } else {
            "$sign($numeratorPart)/$den"
        }
    }
}

object RadicalSimplifier {

    private const val MAX_TRIAL_FACTOR = 100_000L

    /**
     * Exact integer square root `floor(sqrt(n))` for `n >= 0`.
     */
    fun integerSqrt(n: BigInteger): BigInteger {
        require(n >= BigInteger.ZERO) { "Cannot compute real integerSqrt of negative value." }
        if (n == BigInteger.ZERO || n == BigInteger.ONE) return n
        var x = BigInteger.ONE.shiftLeft((n.bitLength() + 1) / 2)
        while (true) {
            val next = x.add(n.divide(x)).shiftRight(1)
            if (next >= x) return x
            x = next
        }
    }

    /**
     * Exact integer cube root `floor(cbrt(n))` for `n >= 0`.
     */
    fun integerCbrt(n: BigInteger): BigInteger {
        require(n >= BigInteger.ZERO) { "Use signed wrapper for negative integerCbrt." }
        if (n == BigInteger.ZERO || n == BigInteger.ONE) return n
        var x = BigInteger.ONE.shiftLeft((n.bitLength() + 2) / 3)
        val two = BigInteger.valueOf(2)
        val three = BigInteger.valueOf(3)
        while (true) {
            val xSq = x.multiply(x)
            val next = two.multiply(x).add(n.divide(xSq)).divide(three)
            if (next >= x) {
                var candidate = x
                while (candidate.multiply(candidate).multiply(candidate) > n) {
                    candidate = candidate.subtract(BigInteger.ONE)
                }
                return candidate
            }
            x = next
        }
    }

    /**
     * Factors a positive integer `n` into `outside^rootIndex * inside` where `inside`
     * has no `rootIndex`-th power prime factors up to [MAX_TRIAL_FACTOR].
     */
    fun extractRootFactors(n: BigInteger, rootIndex: Int): Pair<BigInteger, BigInteger> {
        require(n > BigInteger.ZERO)
        require(rootIndex == 2 || rootIndex == 3)

        // Fast exact-root check first (handles arbitrarily large perfect squares/cubes cleanly)
        if (rootIndex == 2) {
            val s = integerSqrt(n)
            if (s.multiply(s) == n) return s to BigInteger.ONE
        } else {
            val c = integerCbrt(n)
            if (c.multiply(c).multiply(c) == n) return c to BigInteger.ONE
        }

        var remaining = n
        var outside = BigInteger.ONE
        var inside = BigInteger.ONE

        fun extractPrime(p: BigInteger) {
            var count = 0
            while (remaining.mod(p) == BigInteger.ZERO) {
                remaining = remaining.divide(p)
                count++
            }
            if (count > 0) {
                val outPow = count / rootIndex
                val inPow = count % rootIndex
                if (outPow > 0) outside = outside.multiply(p.pow(outPow))
                if (inPow > 0) inside = inside.multiply(p.pow(inPow))
            }
        }

        extractPrime(BigInteger.valueOf(2))
        var factor = 3L
        while (factor <= MAX_TRIAL_FACTOR) {
            val bigF = BigInteger.valueOf(factor)
            val bound = if (rootIndex == 2) bigF.multiply(bigF) else bigF.multiply(bigF).multiply(bigF)
            if (bound > remaining) break
            extractPrime(bigF)
            factor += 2
        }

        // Re-check if the remaining part itself is a perfect square/cube
        if (remaining > BigInteger.ONE) {
            if (rootIndex == 2) {
                val s = integerSqrt(remaining)
                if (s.multiply(s) == remaining) {
                    outside = outside.multiply(s)
                    remaining = BigInteger.ONE
                }
            } else {
                val c = integerCbrt(remaining)
                if (c.multiply(c).multiply(c) == remaining) {
                    outside = outside.multiply(c)
                    remaining = BigInteger.ONE
                }
            }
        }

        inside = inside.multiply(remaining)
        return outside to inside
    }

    /**
     * Simplifies `sqrt(r)` into a canonical [SimplifiedRadical] with rationalized denominator.
     * For `r < 0`, returns an imaginary radical `isImaginary = true`.
     */
    fun simplifySquareRoot(r: Rational): SimplifiedRadical {
        if (r.isZero) return SimplifiedRadical(Rational.ZERO, BigInteger.ONE, rootIndex = 2)
        val isImaginary = r.isNegative
        val absR = r.abs()
        // Rationalize denominator: sqrt(num / den) = sqrt(num * den) / den
        val product = absR.numerator.multiply(absR.denominator)
        val (outside, inside) = extractRootFactors(product, rootIndex = 2)
        val coeff = Rational.of(outside, absR.denominator)
        return SimplifiedRadical(
            coefficient = coeff,
            radicand = inside,
            rootIndex = 2,
            isImaginary = isImaginary
        )
    }

    /**
     * Simplifies `cbrt(r)` into a canonical [SimplifiedRadical] with rationalized denominator.
     * Supports negative real values cleanly (`cbrt(-8) = -2`).
     */
    fun simplifyCubeRoot(r: Rational): SimplifiedRadical {
        if (r.isZero) return SimplifiedRadical(Rational.ZERO, BigInteger.ONE, rootIndex = 3)
        val isNeg = r.isNegative
        val absR = r.abs()
        // Rationalize denominator: cbrt(num / den) = cbrt(num * den^2) / den
        val product = absR.numerator.multiply(absR.denominator).multiply(absR.denominator)
        val (outside, inside) = extractRootFactors(product, rootIndex = 3)
        val signedOutside = if (isNeg) outside.negate() else outside
        val coeff = Rational.of(signedOutside, absR.denominator)
        return SimplifiedRadical(
            coefficient = coeff,
            radicand = inside,
            rootIndex = 3,
            isImaginary = false
        )
    }

    fun bigDecimalSqrt(value: BigDecimal, mc: MathContext = MathContext(20, RoundingMode.HALF_UP)): BigDecimal {
        require(value >= BigDecimal.ZERO)
        if (value.compareTo(BigDecimal.ZERO) == 0) return BigDecimal.ZERO
        var x = BigDecimal(sqrt(value.toDouble()), mc)
        val two = BigDecimal.valueOf(2)
        repeat(8) {
            if (x.compareTo(BigDecimal.ZERO) == 0) return BigDecimal.ZERO
            x = x.add(value.divide(x, mc), mc).divide(two, mc)
        }
        return x
    }

    fun formatDecimalApprox(value: Double, decimals: Int = 6): String {
        if (!value.isFinite()) return value.toString()
        val bd = BigDecimal.valueOf(value)
            .setScale(decimals, RoundingMode.HALF_UP)
            .stripTrailingZeros()
        return if (abs(bd.toDouble()) < 1e-12) "0" else bd.toPlainString()
    }
}
