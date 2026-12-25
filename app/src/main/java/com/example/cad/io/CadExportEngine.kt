package com.example.cad.io

import android.content.Context
import android.graphics.*
import android.graphics.pdf.PdfDocument
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import com.example.cad.engine.CadGeometry
import com.example.cad.model.*
import com.example.ui.theme.aciToIntArgb
import java.io.File
import java.io.FileOutputStream
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

enum class PaperSize(val label: String, val widthPt: Int, val heightPt: Int) {
    A4_LANDSCAPE("A4 Landscape", 842, 595),
    A3_LANDSCAPE("A3 Landscape", 1191, 842),
    A2_LANDSCAPE("A2 Landscape", 1684, 1191),
    A1_LANDSCAPE("A1 Landscape", 2384, 1684),
    LETTER_LANDSCAPE("Letter Landscape", 792, 612)
}

object CadExportEngine {

    fun exportPdf(
        doc: CadDocument,
        outFile: File,
        paperSize: PaperSize = PaperSize.A3_LANDSCAPE,
        monochrome: Boolean = false,
        darkBackground: Boolean = false,
        includeTitleBlock: Boolean = true
    ): File {
        outFile.parentFile?.mkdirs()
        val pdf = PdfDocument()
        val pageInfo = PdfDocument.PageInfo.Builder(paperSize.widthPt, paperSize.heightPt, 1).create()
        val page = pdf.startPage(pageInfo)
        val canvas = page.canvas
        val w = paperSize.widthPt.toFloat()
        val h = paperSize.heightPt.toFloat()

        canvas.drawColor(if (darkBackground) Color.rgb(10, 13, 18) else Color.WHITE)
        val margin = 36f
        val plotRect = RectF(margin, margin, w - margin, h - margin - (if (includeTitleBlock) 44f else 0f))

        renderDocumentToCanvas(canvas, doc, plotRect, monochrome, darkBackground)

        if (includeTitleBlock) {
            val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = if (darkBackground) Color.CYAN else Color.DKGRAY
                style = Paint.Style.STROKE
                strokeWidth = 1.2f
            }
            canvas.drawRect(margin - 4f, margin - 4f, w - margin + 4f, h - margin + 4f, borderPaint)
            val tbTop = h - margin - 38f
            canvas.drawLine(margin - 4f, tbTop, w - margin + 4f, tbTop, borderPaint)

            val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = if (darkBackground) Color.WHITE else Color.BLACK
                textSize = 11f
                typeface = Typeface.MONOSPACE
            }
            canvas.drawText(
                "DWG PRO EDITOR  |  ${doc.name}  |  Units: ${doc.unit.label}  |  Entities: ${doc.entities.size}  |  Layers: ${doc.layers.size}  |  ${paperSize.label}",
                margin + 6f,
                tbTop + 23f,
                textPaint
            )
        }

        pdf.finishPage(page)
        FileOutputStream(outFile).use { pdf.writeTo(it) }
        pdf.close()
        return outFile
    }

    fun exportPng(
        doc: CadDocument,
        outFile: File,
        widthPx: Int = 1920,
        heightPx: Int = 1080,
        darkBackground: Boolean = true,
        monochrome: Boolean = false
    ): File {
        outFile.parentFile?.mkdirs()
        val bmp = Bitmap.createBitmap(widthPx, heightPx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        canvas.drawColor(if (darkBackground) Color.rgb(6, 9, 13) else Color.WHITE)
        val pad = min(widthPx, heightPx) * 0.06f
        renderDocumentToCanvas(canvas, doc, RectF(pad, pad, widthPx - pad, heightPx - pad), monochrome, darkBackground)
        FileOutputStream(outFile).use { bmp.compress(Bitmap.CompressFormat.PNG, 95, it) }
        bmp.recycle()
        return outFile
    }

    fun printDocument(context: Context, doc: CadDocument, paperSize: PaperSize) {
        val printManager = context.getSystemService(Context.PRINT_SERVICE) as? PrintManager ?: return
        val adapter = object : PrintDocumentAdapter() {
            override fun onLayout(
                oldAttributes: PrintAttributes?,
                newAttributes: PrintAttributes,
                cancellationSignal: CancellationSignal?,
                callback: LayoutResultCallback,
                extras: Bundle?
            ) {
                val info = PrintDocumentInfo.Builder("${doc.name}.pdf")
                    .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
                    .setPageCount(1)
                    .build()
                callback.onLayoutFinished(info, true)
            }

            override fun onWrite(
                pages: Array<out PageRange>?,
                destination: ParcelFileDescriptor,
                cancellationSignal: CancellationSignal?,
                callback: WriteResultCallback
            ) {
                try {
                    val temp = File(context.cacheDir, "exports/print_job.pdf")
                    exportPdf(doc, temp, paperSize, monochrome = false, darkBackground = false)
                    temp.inputStream().use { input ->
                        FileOutputStream(destination.fileDescriptor).use { out ->
                            input.copyTo(out)
                        }
                    }
                    callback.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
                } catch (e: Exception) {
                    callback.onWriteFailed(e.message)
                }
            }
        }
        printManager.print(doc.name, adapter, PrintAttributes.Builder().build())
    }

    private fun renderDocumentToCanvas(
        canvas: Canvas,
        doc: CadDocument,
        rect: RectF,
        monochrome: Boolean,
        darkBg: Boolean
    ) {
        val bounds = CadGeometry.documentBounds(doc) ?: Bounds2D(-100.0, -100.0, 100.0, 100.0)
        val bw = bounds.width.coerceAtLeast(10.0)
        val bh = bounds.height.coerceAtLeast(10.0)
        val scale = min(rect.width() / bw, rect.height() / bh).toFloat() * 0.94f
        val cx = rect.centerX()
        val cy = rect.centerY()
        val bc = bounds.center

        fun toScreen(p: Vec2): PointF = PointF(
            cx + ((p.x - bc.x) * scale).toFloat(),
            cy - ((p.y - bc.y) * scale).toFloat()
        )

        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        for (entity in doc.entities.filter { doc.isEntityVisible(it) }) {
            val layer = doc.getLayer(entity.layerName)
            val baseColor = when {
                monochrome -> if (darkBg) Color.WHITE else Color.BLACK
                else -> {
                    val c = aciToIntArgb(doc.resolveColorAci(entity))
                    if (!darkBg && c == Color.WHITE) Color.rgb(30, 35, 45) else c
                }
            }
            paint.color = baseColor
            paint.alpha = ((1f - layer.transparency) * 255).toInt().coerceIn(30, 255)
            paint.strokeWidth = max(0.9f, doc.resolveLineWeight(entity) * 3.5f)
            paint.style = Paint.Style.STROKE
            val lt = doc.resolveLinetype(entity)
            paint.pathEffect = lt.dashPatternPx?.let { DashPathEffect(it, 0f) }

            when (entity) {
                is LineEntity -> {
                    val a = toScreen(entity.start); val b = toScreen(entity.end)
                    canvas.drawLine(a.x, a.y, b.x, b.y, paint)
                }
                is PolylineEntity -> {
                    if (entity.vertices.size >= 2) {
                        val path = Path()
                        val p0 = toScreen(entity.vertices[0])
                        path.moveTo(p0.x, p0.y)
                        for (i in 1 until entity.vertices.size) {
                            val pt = toScreen(entity.vertices[i])
                            path.lineTo(pt.x, pt.y)
                        }
                        if (entity.isClosed) path.close()
                        canvas.drawPath(path, paint)
                    }
                }
                is CircleEntity -> {
                    val c = toScreen(entity.center)
                    canvas.drawCircle(c.x, c.y, (entity.radius * scale).toFloat(), paint)
                }
                is ArcEntity -> {
                    val c = toScreen(entity.center)
                    val r = (entity.radius * scale).toFloat()
                    val oval = RectF(c.x - r, c.y - r, c.x + r, c.y + r)
                    val sweep = CadGeometry.normalizeDeg(entity.endAngleDeg - entity.startAngleDeg).toFloat()
                    canvas.drawArc(oval, -entity.startAngleDeg.toFloat(), -sweep, false, paint)
                }
                is EllipseEntity -> {
                    val c = toScreen(entity.center)
                    canvas.save()
                    canvas.rotate(-entity.rotationDeg.toFloat(), c.x, c.y)
                    canvas.drawOval(
                        RectF(
                            c.x - (entity.radiusX * scale).toFloat(),
                            c.y - (entity.radiusY * scale).toFloat(),
                            c.x + (entity.radiusX * scale).toFloat(),
                            c.y + (entity.radiusY * scale).toFloat()
                        ), paint
                    )
                    canvas.restore()
                }
                is SplineEntity -> {
                    val pts = CadGeometry.sampleSpline(entity.controlPoints, 10, entity.isClosed)
                    if (pts.size >= 2) {
                        val path = Path()
                        val p0 = toScreen(pts[0])
                        path.moveTo(p0.x, p0.y)
                        pts.drop(1).forEach { val pt = toScreen(it); path.lineTo(pt.x, pt.y) }
                        canvas.drawPath(path, paint)
                    }
                }
                is DonutEntity -> {
                    val c = toScreen(entity.center)
                    canvas.drawCircle(c.x, c.y, (entity.outerRadius * scale).toFloat(), paint)
                    canvas.drawCircle(c.x, c.y, (entity.innerRadius * scale).toFloat(), paint)
                }
                is HatchEntity -> {
                    if (entity.boundary.size >= 3) {
                        val path = Path()
                        val p0 = toScreen(entity.boundary[0])
                        path.moveTo(p0.x, p0.y)
                        entity.boundary.drop(1).forEach { val pt = toScreen(it); path.lineTo(pt.x, pt.y) }
                        path.close()
                        paint.style = Paint.Style.FILL
                        paint.alpha = 55
                        canvas.drawPath(path, paint)
                        paint.style = Paint.Style.STROKE
                        paint.alpha = 180
                        canvas.drawPath(path, paint)
                    }
                }
                is TextEntity -> {
                    val pos = toScreen(entity.position)
                    paint.style = Paint.Style.FILL
                    paint.pathEffect = null
                    paint.textSize = (entity.height * scale).toFloat().coerceIn(7f, 48f)
                    canvas.save()
                    canvas.rotate(-entity.rotationDeg.toFloat(), pos.x, pos.y)
                    entity.text.split("\n").forEachIndexed { i, line ->
                        canvas.drawText(line, pos.x, pos.y + i * paint.textSize * 1.2f, paint)
                    }
                    canvas.restore()
                }
                is DimensionEntity -> {
                    val a = toScreen(entity.p1)
                    val b = toScreen(entity.p2)
                    val d = toScreen(entity.dimLinePoint)
                    canvas.drawLine(a.x, a.y, d.x, d.y, paint)
                    canvas.drawLine(b.x, b.y, d.x, d.y, paint)
                    paint.style = Paint.Style.FILL
                    paint.pathEffect = null
                    paint.textSize = 10f
                    val txt = entity.overrideText ?: "${"%.1f".format(entity.measuredValue)} ${doc.unit.symbol}"
                    canvas.drawText(txt, d.x + 3f, d.y - 3f, paint)
                }
                is LeaderEntity -> {
                    if (entity.points.size >= 2) {
                        val path = Path()
                        val p0 = toScreen(entity.points[0])
                        path.moveTo(p0.x, p0.y)
                        entity.points.drop(1).forEach { val pt = toScreen(it); path.lineTo(pt.x, pt.y) }
                        canvas.drawPath(path, paint)
                        val end = toScreen(entity.points.last())
                        paint.style = Paint.Style.FILL
                        paint.textSize = 10f
                        canvas.drawText(entity.label, end.x + 4f, end.y, paint)
                    }
                }
                is PointEntity -> {
                    val c = toScreen(entity.position)
                    canvas.drawLine(c.x - 4f, c.y, c.x + 4f, c.y, paint)
                    canvas.drawLine(c.x, c.y - 4f, c.x, c.y + 4f, paint)
                }
                is BlockRefEntity -> {
                    val blk = doc.getBlock(entity.blockName) ?: continue
                    val rad = Math.toRadians(entity.rotationDeg)
                    val cosR = cos(rad); val sinR = sin(rad)
                    blk.entities.filterIsInstance<LineEntity>().forEach { seg ->
                        val a = toScreen(Vec2(
                            entity.insertionPoint.x + (seg.start.x * cosR - seg.start.y * sinR) * entity.scaleX,
                            entity.insertionPoint.y + (seg.start.x * sinR + seg.start.y * cosR) * entity.scaleY
                        ))
                        val b = toScreen(Vec2(
                            entity.insertionPoint.x + (seg.end.x * cosR - seg.end.y * sinR) * entity.scaleX,
                            entity.insertionPoint.y + (seg.end.x * sinR + seg.end.y * cosR) * entity.scaleY
                        ))
                        canvas.drawLine(a.x, a.y, b.x, b.y, paint)
                    }
                }
                is Solid3DEntity -> {
                    if (entity.profilePoints.size >= 2) {
                        val path = Path()
                        val p0 = toScreen(entity.profilePoints[0])
                        path.moveTo(p0.x, p0.y)
                        entity.profilePoints.drop(1).forEach { val pt = toScreen(it); path.lineTo(pt.x, pt.y) }
                        path.close()
                        canvas.drawPath(path, paint)
                    }
                }
                else -> Unit
            }
        }
    }
}
