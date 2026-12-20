package com.mathgenius.math.engine.serialization

import com.mathgenius.math.model.MathStep
import com.mathgenius.math.model.SolveStatus
import com.mathgenius.math.model.VerificationResult
import com.mathgenius.math.model.VerificationStatus

/**
 * Persisted payload stored inside Room's `solution_steps_json` column.
 * Keeping serialization inside pure-JVM `:math-core` with zero external JSON libraries
 * preserves our lightweight APK footprint and avoids schema migration overhead.
 */
data class StoredSolutionPayload(
    val status: SolveStatus = SolveStatus.SUCCESS,
    val alternateForms: List<String> = emptyList(),
    val verification: VerificationResult? = null,
    val steps: List<MathStep> = emptyList()
)

object MathStepsJsonCodec {

    fun encode(payload: StoredSolutionPayload): String {
        val sb = StringBuilder(256)
        sb.append("{")
        sb.append("\"status\":").append(quote(payload.status.name)).append(",")
        sb.append("\"alternateForms\":[")
        payload.alternateForms.forEachIndexed { idx, alt ->
            if (idx > 0) sb.append(",")
            sb.append(quote(alt))
        }
        sb.append("],")
        sb.append("\"verification\":")
        val v = payload.verification
        if (v == null) {
            sb.append("null")
        } else {
            sb.append("{")
            sb.append("\"status\":").append(quote(v.status.name)).append(",")
            sb.append("\"method\":").append(quote(v.method)).append(",")
            sb.append("\"checkExpression\":").append(v.checkExpression?.let(::quote) ?: "null").append(",")
            sb.append("\"details\":").append(quote(v.details))
            sb.append("}")
        }
        sb.append(",\"steps\":[")
        payload.steps.forEachIndexed { idx, step ->
            if (idx > 0) sb.append(",")
            sb.append("{")
            sb.append("\"stepNumber\":").append(step.stepNumber).append(",")
            sb.append("\"title\":").append(quote(step.title)).append(",")
            sb.append("\"explanation\":").append(quote(step.explanation)).append(",")
            sb.append("\"expressionBefore\":").append(step.expressionBefore?.let(::quote) ?: "null").append(",")
            sb.append("\"expressionAfter\":").append(quote(step.expressionAfter)).append(",")
            sb.append("\"operation\":").append(quote(step.operation)).append(",")
            sb.append("\"formula\":").append(step.formula?.let(::quote) ?: "null")
            sb.append("}")
        }
        sb.append("]}")
        return sb.toString()
    }

    fun decode(json: String): StoredSolutionPayload {
        val trimmed = json.trim()
        if (trimmed.isEmpty() || trimmed == "[]") return StoredSolutionPayload()
        return try {
            val root = MiniJsonParser(trimmed).parseValue()
            if (root is Map<*, *>) {
                val statusName = root["status"] as? String
                val status = SolveStatus.entries.firstOrNull { it.name == statusName } ?: SolveStatus.SUCCESS
                val alternateForms = (root["alternateForms"] as? List<*>)
                    ?.mapNotNull { it as? String }
                    .orEmpty()
                val verificationMap = root["verification"] as? Map<*, *>
                val verification = verificationMap?.let { vm ->
                    val vStatusName = vm["status"] as? String
                    val vStatus = VerificationStatus.entries.firstOrNull { it.name == vStatusName }
                        ?: VerificationStatus.UNABLE_TO_VERIFY
                    VerificationResult(
                        status = vStatus,
                        method = (vm["method"] as? String) ?: "Independent Verification",
                        checkExpression = vm["checkExpression"] as? String,
                        details = (vm["details"] as? String).orEmpty()
                    )
                }
                val steps = decodeStepsList(root["steps"] as? List<*>)
                StoredSolutionPayload(
                    status = status,
                    alternateForms = alternateForms,
                    verification = verification,
                    steps = steps
                )
            } else if (root is List<*>) {
                StoredSolutionPayload(steps = decodeStepsList(root))
            } else {
                StoredSolutionPayload()
            }
        } catch (_: Exception) {
            StoredSolutionPayload()
        }
    }

    private fun decodeStepsList(rawList: List<*>?): List<MathStep> {
        if (rawList == null) return emptyList()
        return rawList.mapIndexedNotNull { idx, item ->
            val map = item as? Map<*, *> ?: return@mapIndexedNotNull null
            MathStep(
                stepNumber = (map["stepNumber"] as? Number)?.toInt() ?: (idx + 1),
                title = (map["title"] as? String).orEmpty(),
                explanation = (map["explanation"] as? String)
                    ?: (map["text"] as? String).orEmpty(),
                expressionBefore = map["expressionBefore"] as? String,
                expressionAfter = (map["expressionAfter"] as? String)
                    ?: (map["expression"] as? String).orEmpty(),
                operation = (map["operation"] as? String) ?: "TRANSFORM",
                formula = map["formula"] as? String
            )
        }
    }

    private fun quote(value: String): String {
        val sb = StringBuilder(value.length + 2)
        sb.append('"')
        for (ch in value) {
            when (ch) {
                '\\' -> sb.append("\\\\")
                '"' -> sb.append("\\\"")
                '\n' -> sb.append("\\n")
                '\r' -> sb.append("\\r")
                '\t' -> sb.append("\\t")
                else -> {
                    if (ch.code < 0x20) {
                        sb.append("\\u%04x".format(ch.code))
                    } else {
                        sb.append(ch)
                    }
                }
            }
        }
        sb.append('"')
        return sb.toString()
    }

    private class MiniJsonParser(private val s: String) {
        private var pos = 0

        fun parseValue(): Any? {
            skipWhitespace()
            if (pos >= s.length) return null
            return when (s[pos]) {
                '{' -> parseObject()
                '[' -> parseArray()
                '"' -> parseString()
                't', 'f' -> parseBoolean()
                'n' -> parseNull()
                else -> parseNumber()
            }
        }

        private fun parseObject(): Map<String, Any?> {
            pos++ // '{'
            val map = linkedMapOf<String, Any?>()
            skipWhitespace()
            if (pos < s.length && s[pos] == '}') {
                pos++
                return map
            }
            while (pos < s.length) {
                skipWhitespace()
                val key = parseString()
                skipWhitespace()
                if (pos < s.length && s[pos] == ':') pos++
                val value = parseValue()
                map[key] = value
                skipWhitespace()
                if (pos < s.length && s[pos] == ',') {
                    pos++
                } else if (pos < s.length && s[pos] == '}') {
                    pos++
                    break
                } else {
                    break
                }
            }
            return map
        }

        private fun parseArray(): List<Any?> {
            pos++ // '['
            val list = mutableListOf<Any?>()
            skipWhitespace()
            if (pos < s.length && s[pos] == ']') {
                pos++
                return list
            }
            while (pos < s.length) {
                list.add(parseValue())
                skipWhitespace()
                if (pos < s.length && s[pos] == ',') {
                    pos++
                } else if (pos < s.length && s[pos] == ']') {
                    pos++
                    break
                } else {
                    break
                }
            }
            return list
        }

        private fun parseString(): String {
            pos++ // '"'
            val sb = StringBuilder()
            while (pos < s.length) {
                val ch = s[pos++]
                if (ch == '"') break
                if (ch == '\\' && pos < s.length) {
                    when (val esc = s[pos++]) {
                        '"' -> sb.append('"')
                        '\\' -> sb.append('\\')
                        '/' -> sb.append('/')
                        'n' -> sb.append('\n')
                        'r' -> sb.append('\r')
                        't' -> sb.append('\t')
                        'u' -> {
                            if (pos + 4 <= s.length) {
                                val hex = s.substring(pos, pos + 4)
                                sb.append(hex.toInt(16).toChar())
                                pos += 4
                            }
                        }
                        else -> sb.append(esc)
                    }
                } else {
                    sb.append(ch)
                }
            }
            return sb.toString()
        }

        private fun parseBoolean(): Boolean {
            return if (s.startsWith("true", pos)) {
                pos += 4
                true
            } else {
                pos += 5
                false
            }
        }

        private fun parseNull(): Any? {
            pos += 4
            return null
        }

        private fun parseNumber(): Number {
            val start = pos
            while (pos < s.length && (s[pos].isDigit() || s[pos] in setOf('-', '+', '.', 'e', 'E'))) {
                pos++
            }
            val token = s.substring(start, pos)
            return token.toLongOrNull() ?: token.toDouble()
        }

        private fun skipWhitespace() {
            while (pos < s.length && s[pos].isWhitespace()) pos++
        }
    }
}
