package com.mathgenius.math.engine.number

import java.util.TreeMap

/**
 * Canonical monomial key mapping sorted variable names to positive integer exponents.
 * Empty map represents a constant term (degree 0).
 */
data class MonomialKey(
    val powers: Map<String, Int>
) : Comparable<MonomialKey> {

    val totalDegree: Int get() = powers.values.sum()
    val isConstant: Boolean get() = powers.isEmpty()

    operator fun times(other: MonomialKey): MonomialKey {
        val merged = TreeMap<String, Int>(powers)
        for ((varName, exp) in other.powers) {
            val next = (merged[varName] ?: 0) + exp
            if (next != 0) merged[varName] = next else merged.remove(varName)
        }
        return MonomialKey(merged)
    }

    override fun compareTo(other: MonomialKey): Int {
        // Higher total degree first, then lexicographical by variable & higher exponent first
        val degCmp = other.totalDegree.compareTo(this.totalDegree)
        if (degCmp != 0) return degCmp
        val allVars = (this.powers.keys + other.powers.keys).sorted()
        for (v in allVars) {
            val a = this.powers[v] ?: 0
            val b = other.powers[v] ?: 0
            val cmp = b.compareTo(a)
            if (cmp != 0) return cmp
        }
        return 0
    }

    fun format(includeUnitCoeff: Boolean = false): String {
        if (powers.isEmpty()) return if (includeUnitCoeff) "1" else ""
        return powers.entries.sortedBy { it.key }.joinToString("") { (name, exp) ->
            when (exp) {
                1 -> name
                2 -> "${name}²"
                3 -> "${name}³"
                else -> "$name^$exp"
            }
        }
    }

    companion object {
        val CONSTANT = MonomialKey(emptyMap())
        fun single(variable: String, exponent: Int = 1): MonomialKey =
            if (exponent == 0) CONSTANT else MonomialKey(mapOf(variable to exponent))
    }
}

/**
 * Exact symbolic polynomial over [Rational] coefficients.
 * Supports like-term simplification, expansion, integer powers, substitution, and factoring.
 */
class Polynomial private constructor(
    val terms: Map<MonomialKey, Rational>
) {
    val isZero: Boolean get() = terms.isEmpty()
    val isConstant: Boolean get() = terms.keys.all { it.isConstant }
    val variables: Set<String> get() = terms.keys.flatMap { it.powers.keys }.toSortedSet()
    val totalDegree: Int get() = terms.keys.maxOfOrNull { it.totalDegree } ?: 0

    fun constantValueOrNull(): Rational? =
        if (isConstant) terms[MonomialKey.CONSTANT] ?: Rational.ZERO else null

    fun coefficientOf(variable: String, degree: Int): Rational =
        terms[MonomialKey.single(variable, degree)] ?: Rational.ZERO

    fun constantTerm(): Rational = terms[MonomialKey.CONSTANT] ?: Rational.ZERO

    operator fun plus(other: Polynomial): Polynomial {
        val result = TreeMap<MonomialKey, Rational>(terms)
        for ((k, v) in other.terms) {
            val sum = (result[k] ?: Rational.ZERO) + v
            if (sum.isZero) result.remove(k) else result[k] = sum
        }
        return Polynomial(result)
    }

    operator fun minus(other: Polynomial): Polynomial = this + (-other)

    operator fun unaryMinus(): Polynomial =
        Polynomial(terms.mapValuesTo(TreeMap()) { (_, v) -> -v })

    operator fun times(scalar: Rational): Polynomial {
        if (scalar.isZero || isZero) return ZERO
        return Polynomial(terms.mapValuesTo(TreeMap()) { (_, v) -> v * scalar })
    }

    operator fun div(scalar: Rational): Polynomial {
        if (scalar.isZero) throw ArithmeticException("Division by zero is undefined.")
        return this * scalar.reciprocal()
    }

    operator fun times(other: Polynomial): Polynomial {
        if (this.isZero || other.isZero) return ZERO
        val result = TreeMap<MonomialKey, Rational>()
        for ((k1, v1) in terms) {
            for ((k2, v2) in other.terms) {
                val key = k1 * k2
                if (key.totalDegree > MAX_DEGREE) {
                    throw MathLimitExceededException(
                        "Polynomial degree exceeds offline safety limit of $MAX_DEGREE."
                    )
                }
                val sum = (result[key] ?: Rational.ZERO) + (v1 * v2)
                if (sum.isZero) result.remove(key) else result[key] = sum
            }
        }
        if (result.size > MAX_TERMS) {
            throw MathLimitExceededException(
                "Expanded expression has too many terms ($MAX_TERMS limit) for offline mobile processing."
            )
        }
        return Polynomial(result)
    }

    fun pow(exponent: Int): Polynomial {
        require(exponent >= 0) { "Negative exponent on variable expression is not a polynomial." }
        if (exponent > MAX_POLY_EXPONENT) {
            throw MathLimitExceededException(
                "Polynomial exponent $exponent exceeds offline safety limit of $MAX_POLY_EXPONENT."
            )
        }
        if (exponent == 0) return ONE
        var result = ONE
        var base = this
        var exp = exponent
        while (exp > 0) {
            if (exp and 1 == 1) result *= base
            exp = exp shr 1
            if (exp > 0) base *= base
        }
        return result
    }

    fun evaluate(assignments: Map<String, Rational>): Rational {
        var total = Rational.ZERO
        for ((key, coeff) in terms) {
            var termVal = coeff
            for ((varName, exp) in key.powers) {
                val v = assignments[varName]
                    ?: throw IllegalArgumentException("Missing value for variable '$varName'.")
                termVal *= v.pow(exp)
            }
            total += termVal
        }
        return total
    }

    fun format(preferDecimal: Boolean = false): String {
        if (isZero) return "0"
        val sorted = terms.entries.sortedBy { it.key }
        val sb = StringBuilder()
        sorted.forEachIndexed { index, (monomial, coeff) ->
            val isNeg = coeff.isNegative
            val absCoeff = coeff.abs()
            if (index == 0) {
                if (isNeg) sb.append("-")
            } else {
                sb.append(if (isNeg) " - " else " + ")
            }

            if (monomial.isConstant) {
                sb.append(absCoeff.formatPreferred(preferDecimal))
            } else {
                val varPart = monomial.format()
                when {
                    absCoeff == Rational.ONE -> sb.append(varPart)
                    absCoeff.isInteger -> sb.append(absCoeff.numerator).append(varPart)
                    preferDecimal && absCoeff.toExactBigDecimalOrNull() != null ->
                        sb.append(absCoeff.formatPreferred(true)).append(varPart)
                    else -> sb.append("(").append(absCoeff.toExactString()).append(")").append(varPart)
                }
            }
        }
        return sb.toString()
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is Polynomial) return false
        return terms == other.terms
    }

    override fun hashCode(): Int = terms.hashCode()

    override fun toString(): String = format()

    companion object {
        const val MAX_DEGREE = 12
        const val MAX_POLY_EXPONENT = 10
        const val MAX_TERMS = 128

        val ZERO = Polynomial(emptyMap())
        val ONE = constant(Rational.ONE)

        fun constant(value: Rational): Polynomial =
            if (value.isZero) ZERO else Polynomial(mapOf(MonomialKey.CONSTANT to value))

        fun variable(name: String, coeff: Rational = Rational.ONE, degree: Int = 1): Polynomial =
            if (coeff.isZero) ZERO else Polynomial(mapOf(MonomialKey.single(name, degree) to coeff))

        fun ofTerms(map: Map<MonomialKey, Rational>): Polynomial {
            val cleaned = TreeMap<MonomialKey, Rational>()
            for ((k, v) in map) {
                if (!v.isZero) cleaned[k] = v
            }
            return Polynomial(cleaned)
        }
    }
}
