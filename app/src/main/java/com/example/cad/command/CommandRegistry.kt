package com.example.cad.command

import com.example.cad.model.CadTool

object CommandRegistry {

    val allCommands: List<CadCommandDescriptor> = listOf(
        // ==================== DRAW COMMANDS (12 requested + Donut/Boundary) ====================
        CadCommandDescriptor("LINE", "LINE", listOf("L"), "Draw straight line segments with length & angle", CadCommandCategory.DRAW, "line", CadTool.LINE),
        CadCommandDescriptor("PLINE", "PLINE", listOf("PL"), "Draw connected 2D polyline segments", CadCommandCategory.DRAW, "polyline", CadTool.PLINE),
        CadCommandDescriptor("CIRCLE", "CIRCLE", listOf("C"), "Draw a circle by center and radius", CadCommandCategory.DRAW, "circle", CadTool.CIRCLE),
        CadCommandDescriptor("ARC", "ARC", listOf("A"), "Draw a 3-point arc", CadCommandCategory.DRAW, "arc", CadTool.ARC),
        CadCommandDescriptor("RECTANGLE", "RECTANGLE", listOf("REC", "RECT"), "Draw a rectangle from opposite corners", CadCommandCategory.DRAW, "rect", CadTool.RECTANGLE),
        CadCommandDescriptor("POLYGON", "POLYGON", listOf("POL"), "Draw an equilateral polygon", CadCommandCategory.DRAW, "polygon", CadTool.POLYGON),
        CadCommandDescriptor("ELLIPSE", "ELLIPSE", listOf("EL"), "Draw an ellipse by center and axes", CadCommandCategory.DRAW, "ellipse", CadTool.ELLIPSE),
        CadCommandDescriptor("SPLINE", "SPLINE", listOf("SPL"), "Draw a smooth curve through control points", CadCommandCategory.DRAW, "spline", CadTool.SPLINE),
        CadCommandDescriptor("POINT", "POINT", listOf("PO"), "Place a point marker", CadCommandCategory.DRAW, "point", CadTool.POINT),
        CadCommandDescriptor("RAY", "RAY", listOf("RY"), "Draw a semi-infinite construction ray", CadCommandCategory.DRAW, "ray", CadTool.RAY),
        CadCommandDescriptor("XLINE", "XLINE", listOf("XL"), "Draw an infinite construction line", CadCommandCategory.DRAW, "xline", CadTool.XLINE),
        CadCommandDescriptor("HATCH", "HATCH", listOf("H"), "Fill a closed area with a hatch pattern", CadCommandCategory.DRAW, "hatch", CadTool.HATCH),
        CadCommandDescriptor("DONUT", "DONUT", listOf("DO"), "Draw a filled ring", CadCommandCategory.DRAW, "donut", CadTool.DONUT),
        CadCommandDescriptor("BOUNDARY", "BOUNDARY", listOf("BO"), "Create a closed boundary polyline", CadCommandCategory.DRAW, "boundary", CadTool.BOUNDARY),

        // ==================== MODIFY COMMANDS (17 requested + Lengthen) ====================
        CadCommandDescriptor("MOVE", "MOVE", listOf("M"), "Move selected entities by displacement", CadCommandCategory.MODIFY, "move", CadTool.MOVE),
        CadCommandDescriptor("COPY", "COPY", listOf("CO", "CP"), "Copy selected entities to a new location", CadCommandCategory.MODIFY, "copy", CadTool.COPY),
        CadCommandDescriptor("ROTATE", "ROTATE", listOf("RO"), "Rotate entities around a base point", CadCommandCategory.MODIFY, "rotate", CadTool.ROTATE),
        CadCommandDescriptor("MIRROR", "MIRROR", listOf("MI"), "Mirror entities across a 2-point axis", CadCommandCategory.MODIFY, "mirror", CadTool.MIRROR),
        CadCommandDescriptor("SCALE", "SCALE", listOf("SC"), "Resize selected entities proportionally", CadCommandCategory.MODIFY, "scale", CadTool.SCALE),
        CadCommandDescriptor("STRETCH", "STRETCH", listOf("STR"), "Stretch vertices within a region", CadCommandCategory.MODIFY, "stretch", CadTool.STRETCH),
        CadCommandDescriptor("TRIM", "TRIM", listOf("TR"), "Trim line segments at intersections", CadCommandCategory.MODIFY, "trim", CadTool.TRIM),
        CadCommandDescriptor("EXTEND", "EXTEND", listOf("EX"), "Extend a line to meet a boundary", CadCommandCategory.MODIFY, "extend", CadTool.EXTEND),
        CadCommandDescriptor("OFFSET", "OFFSET", listOf("O"), "Create parallel offset copies", CadCommandCategory.MODIFY, "offset", CadTool.OFFSET),
        CadCommandDescriptor("FILLET", "FILLET", listOf("F"), "Round corners with a tangent arc", CadCommandCategory.MODIFY, "fillet", CadTool.FILLET),
        CadCommandDescriptor("CHAMFER", "CHAMFER", listOf("CHA"), "Bevel corners with an angled line", CadCommandCategory.MODIFY, "chamfer", CadTool.CHAMFER),
        CadCommandDescriptor("BREAK", "BREAK", listOf("BR"), "Split an entity at a chosen point", CadCommandCategory.MODIFY, "break", CadTool.BREAK),
        CadCommandDescriptor("JOIN", "JOIN", listOf("J"), "Join connected lines into a polyline", CadCommandCategory.MODIFY, "join", CadTool.JOIN),
        CadCommandDescriptor("EXPLODE", "EXPLODE", listOf("X"), "Break compound objects into primitives", CadCommandCategory.MODIFY, "explode", CadTool.EXPLODE),
        CadCommandDescriptor("ARRAY", "ARRAY", listOf("AR"), "Duplicate entities in rectangular/polar array", CadCommandCategory.MODIFY, "array", CadTool.ARRAY),
        CadCommandDescriptor("ALIGN", "ALIGN", listOf("AL"), "Align selected entities with target points", CadCommandCategory.MODIFY, "align", CadTool.ALIGN),
        CadCommandDescriptor("LENGTHEN", "LENGTHEN", listOf("LEN"), "Change the length of a line segment", CadCommandCategory.MODIFY, "lengthen", CadTool.LENGTHEN),
        CadCommandDescriptor("ERASE", "ERASE", listOf("E", "DEL"), "Delete selected or tapped entities", CadCommandCategory.MODIFY, "erase", CadTool.ERASE),

        // ==================== ANNOTATION COMMANDS (9 requested) ====================
        CadCommandDescriptor("TEXT", "TEXT", listOf("T", "DT"), "Create a single-line text annotation", CadCommandCategory.ANNOTATION, "text", CadTool.TEXT),
        CadCommandDescriptor("MTEXT", "MTEXT", listOf("MT"), "Create a multiline text block", CadCommandCategory.ANNOTATION, "mtext", CadTool.MTEXT),
        CadCommandDescriptor("DIMLINEAR", "DIMLINEAR", listOf("D", "DLI", "DIM"), "Add horizontal or vertical linear dimension", CadCommandCategory.ANNOTATION, "dimlinear", CadTool.DIM_LINEAR),
        CadCommandDescriptor("DIMALIGNED", "DIMALIGNED", listOf("DAL"), "Add aligned distance dimension", CadCommandCategory.ANNOTATION, "dimaligned", CadTool.DIM_ALIGNED),
        CadCommandDescriptor("DIMANGULAR", "DIMANGULAR", listOf("DAN"), "Add angle dimension between two rays", CadCommandCategory.ANNOTATION, "dimangular", CadTool.DIM_ANGULAR),
        CadCommandDescriptor("DIMRADIUS", "DIMRADIUS", listOf("DRA"), "Dimension radius of a circle or arc", CadCommandCategory.ANNOTATION, "dimradius", CadTool.DIM_RADIUS),
        CadCommandDescriptor("DIMDIAMETER", "DIMDIAMETER", listOf("DDI"), "Dimension diameter of a circle", CadCommandCategory.ANNOTATION, "dimdiameter", CadTool.DIM_DIAMETER),
        CadCommandDescriptor("LEADER", "LEADER", listOf("LE"), "Add leader arrow with callout note", CadCommandCategory.ANNOTATION, "leader", CadTool.LEADER),
        CadCommandDescriptor("MLEADER", "MLEADER", listOf("MLD"), "Add multileader callout annotation", CadCommandCategory.ANNOTATION, "mleader", CadTool.MLEADER),

        // ==================== MEASUREMENT COMMANDS (6 requested) ====================
        CadCommandDescriptor("DISTANCE", "DISTANCE", listOf("DI", "DIST"), "Measure distance, ΔX, ΔY, and angle", CadCommandCategory.MEASUREMENT, "distance", CadTool.MEASURE_DIST),
        CadCommandDescriptor("AREA", "AREA", listOf("AA"), "Calculate polygon area and perimeter", CadCommandCategory.MEASUREMENT, "area", CadTool.MEASURE_AREA),
        CadCommandDescriptor("ANGLE", "ANGLE", listOf("ANG"), "Measure angle between two lines/rays", CadCommandCategory.MEASUREMENT, "angle", CadTool.MEASURE_ANGLE),
        CadCommandDescriptor("RADIUS", "RADIUS", listOf("RAD"), "Measure radius of a circle or arc", CadCommandCategory.MEASUREMENT, "radius", null, CommandActionType.MEASURE_RADIUS),
        CadCommandDescriptor("DIAMETER", "DIAMETER", listOf("DIA"), "Measure diameter of a circle or arc", CadCommandCategory.MEASUREMENT, "diameter", null, CommandActionType.MEASURE_DIAMETER),
        CadCommandDescriptor("COORDINATE", "COORDINATE", listOf("ID", "COORD"), "Read UCS & world coordinates of a point", CadCommandCategory.MEASUREMENT, "coordinate", CadTool.MEASURE_COORD),

        // ==================== VIEW COMMANDS (5 requested) ====================
        CadCommandDescriptor("ZOOM", "ZOOM", listOf("Z"), "Zoom in closer to the drawing", CadCommandCategory.VIEW, "zoom", null, CommandActionType.ZOOM_IN),
        CadCommandDescriptor("PAN", "PAN", listOf("P"), "Pan the drawing viewport", CadCommandCategory.VIEW, "pan", CadTool.PAN),
        CadCommandDescriptor("ZOOM_EXTENTS", "ZOOM EXTENTS", listOf("ZE", "EXTENTS"), "Fit all drawing entities inside view", CadCommandCategory.VIEW, "zoom_extents", null, CommandActionType.ZOOM_EXTENTS),
        CadCommandDescriptor("ZOOM_WINDOW", "ZOOM WINDOW", listOf("ZW"), "Zoom to a 2-point rectangular window", CadCommandCategory.VIEW, "zoom_window", null, CommandActionType.ZOOM_WINDOW),
        CadCommandDescriptor("REGEN", "REGEN", listOf("RE"), "Regenerate display geometry and snap index", CadCommandCategory.VIEW, "regen", null, CommandActionType.REGEN),

        // ==================== LAYERS COMMANDS (5 requested) ====================
        CadCommandDescriptor("LAYER", "LAYER", listOf("LA"), "Open the layer manager panel", CadCommandCategory.LAYERS, "layer", null, CommandActionType.LAYER_DIALOG),
        CadCommandDescriptor("LAYER_ON", "LAYER ON", listOf("LON"), "Turn all layers visible", CadCommandCategory.LAYERS, "layer_on", null, CommandActionType.LAYER_ON),
        CadCommandDescriptor("LAYER_OFF", "LAYER OFF", listOf("LOFF"), "Hide the active layer", CadCommandCategory.LAYERS, "layer_off", null, CommandActionType.LAYER_OFF),
        CadCommandDescriptor("LAYER_LOCK", "LAYER LOCK", listOf("LLK"), "Lock the active layer against edits", CadCommandCategory.LAYERS, "layer_lock", null, CommandActionType.LAYER_LOCK),
        CadCommandDescriptor("LAYER_UNLOCK", "LAYER UNLOCK", listOf("LUL"), "Unlock all layers for editing", CadCommandCategory.LAYERS, "layer_unlock", null, CommandActionType.LAYER_UNLOCK)
    )

    private val byId: Map<String, CadCommandDescriptor> = allCommands.associateBy { it.id }

    fun findById(id: String): CadCommandDescriptor? = byId[id]

    fun findByNameOrAlias(raw: String): CadCommandDescriptor? {
        val key = raw.trim().uppercase()
        if (key.isEmpty()) return null
        return allCommands.firstOrNull { cmd ->
            cmd.name.uppercase() == key ||
                cmd.id.uppercase() == key ||
                cmd.aliases.any { it.uppercase() == key }
        }
    }

    fun byCategory(category: CadCommandCategory): List<CadCommandDescriptor> =
        allCommands.filter { it.category == category }

    /**
     * Instant search prioritizing exact alias/name matches, then prefix matches, then substring/description matches.
     */
    fun search(
        query: String,
        categoryFilter: CadCommandCategory? = null
    ): List<CadCommandDescriptor> {
        val base = if (categoryFilter == null) allCommands else byCategory(categoryFilter)
        val q = query.trim().uppercase()
        if (q.isEmpty()) return base

        return base.mapNotNull { cmd ->
            val score = when {
                cmd.aliases.any { it.uppercase() == q } -> 100
                cmd.name.uppercase() == q -> 95
                cmd.name.uppercase().startsWith(q) -> 80
                cmd.aliases.any { it.uppercase().startsWith(q) } -> 75
                cmd.name.uppercase().contains(q) -> 60
                cmd.description.uppercase().contains(q) -> 40
                cmd.category.label.uppercase().contains(q) -> 30
                else -> 0
            }
            if (score > 0) score to cmd else null
        }
            .sortedWith(compareByDescending<Pair<Int, CadCommandDescriptor>> { it.first }.thenBy { it.second.name })
            .map { it.second }
    }
}
