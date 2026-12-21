package com.mathgenius.math.geometry

/**
 * Pure-Kotlin 2D coordinate in abstract mathematical units.
 * Rendered responsively on Android via Jetpack Compose Canvas without any UI dependency in `:math-core`.
 */
data class Point2D(
    val x: Double,
    val y: Double
)

data class DiagramPoint(
    val id: String,
    val label: String,
    val x: Double,
    val y: Double,
    val isUnknown: Boolean = false,
    val highlightStepIds: Set<Int> = emptySet()
)

data class DiagramSegment(
    val id: String,
    val from: Point2D,
    val to: Point2D,
    val label: String? = null,
    val isDashed: Boolean = false,
    val isUnknown: Boolean = false,
    val highlightStepIds: Set<Int> = emptySet()
)

data class DiagramPolygon(
    val id: String,
    val vertices: List<Point2D>,
    val fillTint: Boolean = true,
    val highlightStepIds: Set<Int> = emptySet()
)

data class DiagramCircle(
    val id: String,
    val center: Point2D,
    val radius: Double,
    val label: String? = null,
    val isUnknown: Boolean = false,
    val highlightStepIds: Set<Int> = emptySet()
)

/**
 * Circular arc drawn at [vertex], starting at [startAngleDeg] (standard math degrees,
 * counter-clockwise from +X axis) sweeping by [sweepAngleDeg].
 */
data class DiagramAngleArc(
    val id: String,
    val vertex: Point2D,
    val startAngleDeg: Double,
    val sweepAngleDeg: Double,
    val label: String? = null,
    val isRightAngle: Boolean = false,
    val isUnknown: Boolean = false,
    val highlightStepIds: Set<Int> = emptySet()
)

data class DiagramSector(
    val id: String,
    val center: Point2D,
    val radius: Double,
    val startAngleDeg: Double,
    val sweepAngleDeg: Double,
    val label: String? = null,
    val highlightStepIds: Set<Int> = emptySet()
)

data class DiagramCoordinateGrid(
    val minX: Double,
    val maxX: Double,
    val minY: Double,
    val maxY: Double,
    val showAxes: Boolean = true,
    val showGrid: Boolean = true
)

/**
 * Complete mathematical description of a 2D geometry diagram.
 * Generated deterministically from solved geometry values and persisted in JSON inside Room.
 */
data class GeometryDiagramData(
    val title: String,
    val subtitle: String? = null,
    val givens: List<String> = emptyList(),
    val unknownLabel: String? = null,
    val points: List<DiagramPoint> = emptyList(),
    val segments: List<DiagramSegment> = emptyList(),
    val polygons: List<DiagramPolygon> = emptyList(),
    val circles: List<DiagramCircle> = emptyList(),
    val angleArcs: List<DiagramAngleArc> = emptyList(),
    val sectors: List<DiagramSector> = emptyList(),
    val coordinateGrid: DiagramCoordinateGrid? = null
)

/**
 * Structured representation of an inequality solution on the real number line.
 */
data class NumberLineInterval(
    val lowerBound: Double?,
    val lowerInclusive: Boolean,
    val upperBound: Double?,
    val upperInclusive: Boolean,
    val label: String
)

data class NumberLineData(
    val variable: String,
    val intervals: List<NumberLineInterval>,
    val intervalNotation: String,
    val isEmpty: Boolean = false,
    val isAllReals: Boolean = false
)
