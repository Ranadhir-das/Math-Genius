package com.mathgenius.math.engine.number

import kotlin.math.hypot

/**
 * Lightweight complex number used for quadratic complex root verification and exact formatting.
 */
data class ComplexDouble(
    val real: Double,
    val imaginary: Double
) {
    operator fun plus(other: ComplexDouble) = ComplexDouble(real + other.real, imaginary + other.imaginary)
    operator fun minus(other: ComplexDouble) = ComplexDouble(real - other.real, imaginary - other.imaginary)
    operator fun times(other: ComplexDouble) = ComplexDouble(
        real * other.real - imaginary * other.imaginary,
        real * other.imaginary + imaginary * other.real
    )

    operator fun div(other: ComplexDouble): ComplexDouble {
        val denom = other.real * other.real + other.imaginary * other.imaginary
        if (denom == 0.0) throw ArithmeticException("Complex division by zero.")
        return ComplexDouble(
            (real * other.real + imaginary * other.imaginary) / denom,
            (imaginary * other.real - real * other.imaginary) / denom
        )
    }

    operator fun unaryMinus() = ComplexDouble(-real, -imaginary)

    fun magnitude(): Double = hypot(real, imaginary)

    companion object {
        val ZERO = ComplexDouble(0.0, 0.0)
        fun ofReal(value: Double) = ComplexDouble(value, 0.0)
    }
}

/**
 * Exact symbolic representation of a quadratic root `realPart ± radicalPart`.
 */
data class ExactQuadraticRoot(
    val realPart: Rational,
    val radicalPart: SimplifiedRadical,
    val plusRadical: Boolean
) {
    val isComplex: Boolean get() = radicalPart.isImaginary && !radicalPart.isZero
    val isRational: Boolean get() = !isComplex && radicalPart.isPureRational

    fun toRationalOrNull(): Rational? {
        if (!isRational) return null
        return if (plusRadical) {
            realPart + radicalPart.coefficient
        } else {
            realPart - radicalPart.coefficient
        }
    }

    fun toComplexDouble(): ComplexDouble {
        val r = realPart.toDouble()
        if (radicalPart.isZero) return ComplexDouble(r, 0.0)
        val radMag = radicalPart.coefficient.toDouble() * kotlin.math.sqrt(radicalPart.radicand.toDouble())
        val signedMag = if (plusRadical) radMag else -radMag
        return if (radicalPart.isImaginary) {
            ComplexDouble(r, signedMag)
        } else {
            ComplexDouble(r + signedMag, 0.0)
        }
    }

    fun formatExact(): String {
        val rational = toRationalOrNull()
        if (rational != null) return rational.toExactString()

        val signedRadical = if (plusRadical) {
            radicalPart
        } else {
            radicalPart.copy(coefficient = -radicalPart.coefficient)
        }

        if (realPart.isZero) {
            return signedRadical.formatExact()
        }

        val signStr = if (signedRadical.coefficient.isNegative) " - " else " + "
        val positiveRadical = signedRadical.copy(coefficient = signedRadical.coefficient.abs())
        return "${realPart.toExactString()}$signStr${positiveRadical.formatExact()}"
    }
}
