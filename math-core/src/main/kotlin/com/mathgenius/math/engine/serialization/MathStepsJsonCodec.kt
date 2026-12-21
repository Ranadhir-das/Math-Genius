package com.mathgenius.math.engine.serialization

import com.mathgenius.math.geometry.DiagramAngleArc
import com.mathgenius.math.geometry.DiagramCircle
import com.mathgenius.math.geometry.DiagramCoordinateGrid
import com.mathgenius.math.geometry.DiagramPoint
import com.mathgenius.math.geometry.DiagramPolygon
import com.mathgenius.math.geometry.DiagramSector
import com.mathgenius.math.geometry.DiagramSegment
import com.mathgenius.math.geometry.GeometryDiagramData
import com.mathgenius.math.geometry.NumberLineData
import com.mathgenius.math.geometry.NumberLineInterval
import com.mathgenius.math.geometry.Point2D
import com.mathgenius.math.model.MathStep
import com.mathgenius.math.model.SolveOutcome
import com.mathgenius.math.model.SolveStatus
import com.mathgenius.math.model.VerificationResult
import com.mathgenius.math.model.VerificationStatus

/**
 * Persisted payload stored inside Room's `solution_steps_json` column.
 * Keeping serialization inside pure-JVM `:math-core` with zero external JSON libraries
 * preserves our lightweight APK footprint and avoids Room schema migration overhead.
 * Backward compatible with Phase 1–5 JSON payloads.
 */
data class StoredSolutionPayload(
    val status: SolveStatus = SolveStatus.SUCCESS,
    val alternateForms: List<String> = emptyList(),
    val verification: VerificationResult? = null,
    val steps: List<MathStep> = emptyList(),
    val geometryDiagram: GeometryDiagramData? = null,
    val numberLine: NumberLineData? = null,
    val givenSummary: List<String> = emptyList(),
    val unknownSummary: String? = null
) {
    companion object {
        fun fromSolved(solved: SolveOutcome.Solved): StoredSolutionPayload = StoredSolutionPayload(
            status = solved.status,
            alternateForms = solved.alternateForms,
            verification = solved.verification,
            steps = solved.steps,
            geometryDiagram = solved.geometryDiagram,
            numberLine = solved.numberLine,
            givenSummary = solved.givenSummary,
            unknownSummary = solved.unknownSummary
        )
    }
}

object MathStepsJsonCodec {

    fun encode(payload: StoredSolutionPayload): String {
        val sb = StringBuilder(512)
        sb.append("{")
        sb.append("\"status\":").append(quote(payload.status.name)).append(",")
        sb.append("\"alternateForms\":"); appendStringList(sb, payload.alternateForms); sb.append(",")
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
        sb.append("]")

        if (payload.givenSummary.isNotEmpty()) {
            sb.append(",\"givenSummary\":"); appendStringList(sb, payload.givenSummary)
        }
        if (payload.unknownSummary != null) {
            sb.append(",\"unknownSummary\":").append(quote(payload.unknownSummary))
        }
        payload.geometryDiagram?.let { diag ->
            sb.append(",\"geometryDiagram\":")
            encodeDiagram(sb, diag)
        }
        payload.numberLine?.let { nl ->
            sb.append(",\"numberLine\":")
            encodeNumberLine(sb, nl)
        }
        sb.append("}")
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
                val givenSummary = (root["givenSummary"] as? List<*>)?.mapNotNull { it as? String }.orEmpty()
                val unknownSummary = root["unknownSummary"] as? String
                val diagram = (root["geometryDiagram"] as? Map<*, *>)?.let(::decodeDiagram)
                val numberLine = (root["numberLine"] as? Map<*, *>)?.let(::decodeNumberLine)

                StoredSolutionPayload(
                    status = status,
                    alternateForms = alternateForms,
                    verification = verification,
                    steps = steps,
                    geometryDiagram = diagram,
                    numberLine = numberLine,
                    givenSummary = givenSummary,
                    unknownSummary = unknownSummary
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

    private fun encodeDiagram(sb: StringBuilder, d: GeometryDiagramData) {
        sb.append("{")
        sb.append("\"title\":").append(quote(d.title)).append(",")
        sb.append("\"subtitle\":").append(d.subtitle?.let(::quote) ?: "null").append(",")
        sb.append("\"givens\":"); appendStringList(sb, d.givens); sb.append(",")
        sb.append("\"unknownLabel\":").append(d.unknownLabel?.let(::quote) ?: "null").append(",")

        sb.append("\"points\":[")
        d.points.forEachIndexed { idx, p ->
            if (idx > 0) sb.append(",")
            sb.append("{\"id\":").append(quote(p.id))
                .append(",\"label\":").append(quote(p.label))
                .append(",\"x\":").append(safeNum(p.x))
                .append(",\"y\":").append(safeNum(p.y))
                .append(",\"isUnknown\":").append(p.isUnknown)
                .append(",\"highlightStepIds\":"); appendIntSet(sb, p.highlightStepIds); sb.append("}")
        }
        sb.append("],\"segments\":[")
        d.segments.forEachIndexed { idx, s ->
            if (idx > 0) sb.append(",")
            sb.append("{\"id\":").append(quote(s.id))
                .append(",\"x1\":").append(safeNum(s.from.x))
                .append(",\"y1\":").append(safeNum(s.from.y))
                .append(",\"x2\":").append(safeNum(s.to.x))
                .append(",\"y2\":").append(safeNum(s.to.y))
                .append(",\"label\":").append(s.label?.let(::quote) ?: "null")
                .append(",\"isDashed\":").append(s.isDashed)
                .append(",\"isUnknown\":").append(s.isUnknown)
                .append(",\"highlightStepIds\":"); appendIntSet(sb, s.highlightStepIds); sb.append("}")
        }
        sb.append("],\"polygons\":[")
        d.polygons.forEachIndexed { idx, poly ->
            if (idx > 0) sb.append(",")
            sb.append("{\"id\":").append(quote(poly.id))
                .append(",\"fillTint\":").append(poly.fillTint)
                .append(",\"highlightStepIds\":"); appendIntSet(sb, poly.highlightStepIds)
            sb.append(",\"vertices\":[")
            poly.vertices.forEachIndexed { vIdx, pt ->
                if (vIdx > 0) sb.append(",")
                sb.append("[").append(safeNum(pt.x)).append(",").append(safeNum(pt.y)).append("]")
            }
            sb.append("]}")
        }
        sb.append("],\"circles\":[")
        d.circles.forEachIndexed { idx, c ->
            if (idx > 0) sb.append(",")
            sb.append("{\"id\":").append(quote(c.id))
                .append(",\"cx\":").append(safeNum(c.center.x))
                .append(",\"cy\":").append(safeNum(c.center.y))
                .append(",\"r\":").append(safeNum(c.radius))
                .append(",\"label\":").append(c.label?.let(::quote) ?: "null")
                .append(",\"isUnknown\":").append(c.isUnknown)
                .append(",\"highlightStepIds\":"); appendIntSet(sb, c.highlightStepIds); sb.append("}")
        }
        sb.append("],\"angleArcs\":[")
        d.angleArcs.forEachIndexed { idx, a ->
            if (idx > 0) sb.append(",")
            sb.append("{\"id\":").append(quote(a.id))
                .append(",\"vx\":").append(safeNum(a.vertex.x))
                .append(",\"vy\":").append(safeNum(a.vertex.y))
                .append(",\"start\":").append(safeNum(a.startAngleDeg))
                .append(",\"sweep\":").append(safeNum(a.sweepAngleDeg))
                .append(",\"label\":").append(a.label?.let(::quote) ?: "null")
                .append(",\"isRightAngle\":").append(a.isRightAngle)
                .append(",\"isUnknown\":").append(a.isUnknown)
                .append(",\"highlightStepIds\":"); appendIntSet(sb, a.highlightStepIds); sb.append("}")
        }
        sb.append("],\"sectors\":[")
        d.sectors.forEachIndexed { idx, s ->
            if (idx > 0) sb.append(",")
            sb.append("{\"id\":").append(quote(s.id))
                .append(",\"cx\":").append(safeNum(s.center.x))
                .append(",\"cy\":").append(safeNum(s.center.y))
                .append(",\"r\":").append(safeNum(s.radius))
                .append(",\"start\":").append(safeNum(s.startAngleDeg))
                .append(",\"sweep\":").append(safeNum(s.sweepAngleDeg))
                .append(",\"label\":").append(s.label?.let(::quote) ?: "null")
                .append(",\"highlightStepIds\":"); appendIntSet(sb, s.highlightStepIds); sb.append("}")
        }
        sb.append("],\"coordinateGrid\":")
        val g = d.coordinateGrid
        if (g == null) {
            sb.append("null")
        } else {
            sb.append("{\"minX\":").append(safeNum(g.minX))
                .append(",\"maxX\":").append(safeNum(g.maxX))
                .append(",\"minY\":").append(safeNum(g.minY))
                .append(",\"maxY\":").append(safeNum(g.maxY))
                .append(",\"showAxes\":").append(g.showAxes)
                .append(",\"showGrid\":").append(g.showGrid).append("}")
        }
        sb.append("}")
    }

    private fun decodeDiagram(m: Map<*, *>): GeometryDiagramData {
        val points = (m["points"] as? List<*>).orEmpty().mapNotNull { item ->
            val p = item as? Map<*, *> ?: return@mapNotNull null
            DiagramPoint(
                id = (p["id"] as? String).orEmpty(),
                label = (p["label"] as? String).orEmpty(),
                x = (p["x"] as? Number)?.toDouble() ?: 0.0,
                y = (p["y"] as? Number)?.toDouble() ?: 0.0,
                isUnknown = (p["isUnknown"] as? Boolean) ?: false,
                highlightStepIds = decodeIntSet(p["highlightStepIds"] as? List<*>)
            )
        }
        val segments = (m["segments"] as? List<*>).orEmpty().mapNotNull { item ->
            val s = item as? Map<*, *> ?: return@mapNotNull null
            DiagramSegment(
                id = (s["id"] as? String).orEmpty(),
                from = Point2D((s["x1"] as? Number)?.toDouble() ?: 0.0, (s["y1"] as? Number)?.toDouble() ?: 0.0),
                to = Point2D((s["x2"] as? Number)?.toDouble() ?: 0.0, (s["y2"] as? Number)?.toDouble() ?: 0.0),
                label = s["label"] as? String,
                isDashed = (s["isDashed"] as? Boolean) ?: false,
                isUnknown = (s["isUnknown"] as? Boolean) ?: false,
                highlightStepIds = decodeIntSet(s["highlightStepIds"] as? List<*>)
            )
        }
        val polygons = (m["polygons"] as? List<*>).orEmpty().mapNotNull { item ->
            val poly = item as? Map<*, *> ?: return@mapNotNull null
            val verts = (poly["vertices"] as? List<*>).orEmpty().mapNotNull { pair ->
                val arr = pair as? List<*> ?: return@mapNotNull null
                if (arr.size < 2) null
                else Point2D((arr[0] as? Number)?.toDouble() ?: 0.0, (arr[1] as? Number)?.toDouble() ?: 0.0)
            }
            DiagramPolygon(
                id = (poly["id"] as? String).orEmpty(),
                vertices = verts,
                fillTint = (poly["fillTint"] as? Boolean) ?: true,
                highlightStepIds = decodeIntSet(poly["highlightStepIds"] as? List<*>)
            )
        }
        val circles = (m["circles"] as? List<*>).orEmpty().mapNotNull { item ->
            val c = item as? Map<*, *> ?: return@mapNotNull null
            DiagramCircle(
                id = (c["id"] as? String).orEmpty(),
                center = Point2D((c["cx"] as? Number)?.toDouble() ?: 0.0, (c["cy"] as? Number)?.toDouble() ?: 0.0),
                radius = (c["r"] as? Number)?.toDouble() ?: 1.0,
                label = c["label"] as? String,
                isUnknown = (c["isUnknown"] as? Boolean) ?: false,
                highlightStepIds = decodeIntSet(c["highlightStepIds"] as? List<*>)
            )
        }
        val arcs = (m["angleArcs"] as? List<*>).orEmpty().mapNotNull { item ->
            val a = item as? Map<*, *> ?: return@mapNotNull null
            DiagramAngleArc(
                id = (a["id"] as? String).orEmpty(),
                vertex = Point2D((a["vx"] as? Number)?.toDouble() ?: 0.0, (a["vy"] as? Number)?.toDouble() ?: 0.0),
                startAngleDeg = (a["start"] as? Number)?.toDouble() ?: 0.0,
                sweepAngleDeg = (a["sweep"] as? Number)?.toDouble() ?: 0.0,
                label = a["label"] as? String,
                isRightAngle = (a["isRightAngle"] as? Boolean) ?: false,
                isUnknown = (a["isUnknown"] as? Boolean) ?: false,
                highlightStepIds = decodeIntSet(a["highlightStepIds"] as? List<*>)
            )
        }
        val sectors = (m["sectors"] as? List<*>).orEmpty().mapNotNull { item ->
            val s = item as? Map<*, *> ?: return@mapNotNull null
            DiagramSector(
                id = (s["id"] as? String).orEmpty(),
                center = Point2D((s["cx"] as? Number)?.toDouble() ?: 0.0, (s["cy"] as? Number)?.toDouble() ?: 0.0),
                radius = (s["r"] as? Number)?.toDouble() ?: 1.0,
                startAngleDeg = (s["start"] as? Number)?.toDouble() ?: 0.0,
                sweepAngleDeg = (s["sweep"] as? Number)?.toDouble() ?: 0.0,
                label = s["label"] as? String,
                highlightStepIds = decodeIntSet(s["highlightStepIds"] as? List<*>)
            )
        }
        val grid = (m["coordinateGrid"] as? Map<*, *>)?.let { g ->
            DiagramCoordinateGrid(
                minX = (g["minX"] as? Number)?.toDouble() ?: -5.0,
                maxX = (g["maxX"] as? Number)?.toDouble() ?: 5.0,
                minY = (g["minY"] as? Number)?.toDouble() ?: -5.0,
                maxY = (g["maxY"] as? Number)?.toDouble() ?: 5.0,
                showAxes = (g["showAxes"] as? Boolean) ?: true,
                showGrid = (g["showGrid"] as? Boolean) ?: true
            )
        }
        return GeometryDiagramData(
            title = (m["title"] as? String).orEmpty(),
            subtitle = m["subtitle"] as? String,
            givens = (m["givens"] as? List<*>)?.mapNotNull { it as? String }.orEmpty(),
            unknownLabel = m["unknownLabel"] as? String,
            points = points,
            segments = segments,
            polygons = polygons,
            circles = circles,
            angleArcs = arcs,
            sectors = sectors,
            coordinateGrid = grid
        )
    }

    private fun encodeNumberLine(sb: StringBuilder, nl: NumberLineData) {
        sb.append("{\"variable\":").append(quote(nl.variable))
            .append(",\"intervalNotation\":").append(quote(nl.intervalNotation))
            .append(",\"isEmpty\":").append(nl.isEmpty)
            .append(",\"isAllReals\":").append(nl.isAllReals)
            .append(",\"intervals\":[")
        nl.intervals.forEachIndexed { idx, iv ->
            if (idx > 0) sb.append(",")
            sb.append("{\"lower\":").append(iv.lowerBound?.let(::safeNum) ?: "null")
                .append(",\"lowerInc\":").append(iv.lowerInclusive)
                .append(",\"upper\":").append(iv.upperBound?.let(::safeNum) ?: "null")
                .append(",\"upperInc\":").append(iv.upperInclusive)
                .append(",\"label\":").append(quote(iv.label)).append("}")
        }
        sb.append("]}")
    }

    private fun decodeNumberLine(m: Map<*, *>): NumberLineData {
        val intervals = (m["intervals"] as? List<*>).orEmpty().mapNotNull { item ->
            val iv = item as? Map<*, *> ?: return@mapNotNull null
            NumberLineInterval(
                lowerBound = (iv["lower"] as? Number)?.toDouble(),
                lowerInclusive = (iv["lowerInc"] as? Boolean) ?: false,
                upperBound = (iv["upper"] as? Number)?.toDouble(),
                upperInclusive = (iv["upperInc"] as? Boolean) ?: false,
                label = (iv["label"] as? String).orEmpty()
            )
        }
        return NumberLineData(
            variable = (m["variable"] as? String) ?: "x",
            intervals = intervals,
            intervalNotation = (m["intervalNotation"] as? String).orEmpty(),
            isEmpty = (m["isEmpty"] as? Boolean) ?: false,
            isAllReals = (m["isAllReals"] as? Boolean) ?: false
        )
    }

    private fun appendStringList(sb: StringBuilder, list: List<String>) {
        sb.append("[")
        list.forEachIndexed { idx, item ->
            if (idx > 0) sb.append(",")
            sb.append(quote(item))
        }
        sb.append("]")
    }

    private fun appendIntSet(sb: StringBuilder, set: Set<Int>) {
        sb.append("[")
        set.sorted().forEachIndexed { idx, v ->
            if (idx > 0) sb.append(",")
            sb.append(v)
        }
        sb.append("]")
    }

    private fun decodeIntSet(list: List<*>?): Set<Int> =
        list.orEmpty().mapNotNull { (it as? Number)?.toInt() }.toSet()

    private fun safeNum(v: Double): String = if (v.isFinite()) v.toString() else "0.0"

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
