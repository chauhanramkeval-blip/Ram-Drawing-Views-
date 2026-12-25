package com.example.cad.model

enum class ToolCategory(val label: String) {
    SELECT("Select"),
    DRAW("Draw"),
    MODIFY("Modify"),
    ANNOTATE("Annotate"),
    MEASURE("Measure")
}

enum class CadTool(
    val label: String,
    val command: String,
    val aliases: List<String>,
    val category: ToolCategory,
    val promptHint: String
) {
    SELECT("Select", "SELECT", listOf("SEL", "S"), ToolCategory.SELECT, "Tap entity to select or drag window"),
    PAN("Pan", "PAN", listOf("P"), ToolCategory.SELECT, "Drag to pan viewport"),

    // DRAW COMMANDS (14)
    LINE("Line", "LINE", listOf("L"), ToolCategory.DRAW, "Specify first point, then next point"),
    PLINE("Polyline", "PLINE", listOf("PL"), ToolCategory.DRAW, "Tap vertices; tap Done to finish"),
    CIRCLE("Circle", "CIRCLE", listOf("C"), ToolCategory.DRAW, "Specify center point, then radius point"),
    ARC("Arc", "ARC", listOf("A"), ToolCategory.DRAW, "Specify start, mid, and end points"),
    RECTANGLE("Rectangle", "RECTANGLE", listOf("REC", "RECT"), ToolCategory.DRAW, "Specify opposite corners"),
    POLYGON("Polygon", "POLYGON", listOf("POL"), ToolCategory.DRAW, "Specify center, then vertex radius"),
    ELLIPSE("Ellipse", "ELLIPSE", listOf("EL"), ToolCategory.DRAW, "Specify center, then X/Y corner"),
    SPLINE("Spline", "SPLINE", listOf("SPL"), ToolCategory.DRAW, "Tap control points; tap Done to finish"),
    POINT("Point", "POINT", listOf("PO"), ToolCategory.DRAW, "Tap to place point marker"),
    RAY("Ray", "RAY", emptyList(), ToolCategory.DRAW, "Specify origin, then direction point"),
    XLINE("XLine", "XLINE", listOf("XL"), ToolCategory.DRAW, "Specify base point, then direction"),
    DONUT("Donut", "DONUT", listOf("DO"), ToolCategory.DRAW, "Specify center, then outer radius"),
    HATCH("Hatch", "HATCH", listOf("H"), ToolCategory.DRAW, "Tap inside closed shape or drag box"),
    BOUNDARY("Boundary", "BOUNDARY", listOf("BO"), ToolCategory.DRAW, "Tap vertices to trace closed boundary"),

    // MODIFY COMMANDS
    MOVE("Move", "MOVE", listOf("M"), ToolCategory.MODIFY, "Select entities, tap base point then destination"),
    COPY("Copy", "COPY", listOf("CO", "CP"), ToolCategory.MODIFY, "Tap base point then target copy point"),
    ROTATE("Rotate", "ROTATE", listOf("RO"), ToolCategory.MODIFY, "Tap pivot center then rotation angle point"),
    MIRROR("Mirror", "MIRROR", listOf("MI"), ToolCategory.MODIFY, "Tap 2 points defining mirror axis"),
    SCALE("Scale", "SCALE", listOf("SC"), ToolCategory.MODIFY, "Tap base point then drag scale factor"),
    STRETCH("Stretch", "STRETCH", listOf("STR"), ToolCategory.MODIFY, "Tap vertex region then target offset"),
    TRIM("Trim", "TRIM", listOf("TR"), ToolCategory.MODIFY, "Tap entity segment to trim"),
    EXTEND("Extend", "EXTEND", listOf("EX"), ToolCategory.MODIFY, "Tap line end to extend to boundary"),
    OFFSET("Offset", "OFFSET", listOf("O"), ToolCategory.MODIFY, "Tap entity to offset parallel copy"),
    FILLET("Fillet", "FILLET", listOf("F"), ToolCategory.MODIFY, "Tap 2 intersecting lines to round corner"),
    CHAMFER("Chamfer", "CHAMFER", listOf("CHA"), ToolCategory.MODIFY, "Tap 2 lines to bevel corner"),
    BREAK("Break", "BREAK", listOf("BR"), ToolCategory.MODIFY, "Tap entity at split point"),
    JOIN("Join", "JOIN", listOf("J"), ToolCategory.MODIFY, "Join selected lines into polyline"),
    EXPLODE("Explode", "EXPLODE", listOf("X"), ToolCategory.MODIFY, "Break polyline/block into primitives"),
    ARRAY("Array", "ARRAY", listOf("AR"), ToolCategory.MODIFY, "Configure rectangular/polar array"),
    ALIGN("Align", "ALIGN", listOf("AL"), ToolCategory.MODIFY, "Align selected entities to target line"),
    LENGTHEN("Lengthen", "LENGTHEN", listOf("LEN"), ToolCategory.MODIFY, "Extend or shorten selected line"),
    ERASE("Erase", "ERASE", listOf("E", "DEL"), ToolCategory.MODIFY, "Tap entity to erase or delete selection"),

    // ANNOTATE & DIMENSION COMMANDS
    DIM_LINEAR("Linear", "DIMLINEAR", listOf("DLI", "DIM"), ToolCategory.ANNOTATE, "Tap 2 points for horizontal/vertical dim"),
    DIM_ALIGNED("Aligned", "DIMALIGNED", listOf("DAL"), ToolCategory.ANNOTATE, "Tap 2 points for aligned dimension"),
    DIM_ANGULAR("Angular", "DIMANGULAR", listOf("DAN"), ToolCategory.ANNOTATE, "Tap vertex then 2 angle points"),
    DIM_RADIUS("Radius", "DIMRADIUS", listOf("DRA"), ToolCategory.ANNOTATE, "Tap circle or arc to dimension radius"),
    DIM_DIAMETER("Diameter", "DIMDIAMETER", listOf("DDI"), ToolCategory.ANNOTATE, "Tap circle to dimension diameter"),
    DIM_ARC("Arc Len", "DIMARC", listOf("DAR"), ToolCategory.ANNOTATE, "Tap arc to dimension arc length"),
    DIM_ORDINATE("Ordinate", "DIMORDINATE", listOf("DOR"), ToolCategory.ANNOTATE, "Tap point for X/Y ordinate label"),
    DIM_BASELINE("Baseline", "DIMBASELINE", listOf("DBA"), ToolCategory.ANNOTATE, "Tap points from baseline origin"),
    DIM_CONTINUE("Continue", "DIMCONTINUE", listOf("DCO"), ToolCategory.ANNOTATE, "Tap next chained dimension point"),
    TEXT("Text", "TEXT", listOf("T", "DT"), ToolCategory.ANNOTATE, "Tap insertion point for single-line text"),
    MTEXT("MText", "MTEXT", listOf("MT"), ToolCategory.ANNOTATE, "Tap insertion point for multiline text"),
    LEADER("Leader", "LEADER", listOf("LE"), ToolCategory.ANNOTATE, "Tap arrow point then label point"),
    MLEADER("MLeader", "MLEADER", listOf("MLD"), ToolCategory.ANNOTATE, "Tap leader target then callout text"),

    // MEASURE COMMANDS
    MEASURE_DIST("Distance", "DIST", listOf("DI"), ToolCategory.MEASURE, "Tap 2 points to measure distance & angle"),
    MEASURE_AREA("Area", "AREA", listOf("AA"), ToolCategory.MEASURE, "Tap polygon vertices to compute area"),
    MEASURE_ANGLE("Angle", "ANGLE", listOf("ANG"), ToolCategory.MEASURE, "Tap vertex then 2 rays"),
    MEASURE_COORD("Coords", "ID", listOf("COORD"), ToolCategory.MEASURE, "Tap anywhere to read exact coordinates");

    companion object {
        fun fromCommand(input: String): CadTool? {
            val upper = input.trim().uppercase()
            return entries.firstOrNull {
                it.command == upper || it.aliases.contains(upper) || it.label.uppercase() == upper
            }
        }
    }
}
