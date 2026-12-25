package com.example.ui.canvas

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.example.cad.engine.Cad3DEngine
import com.example.cad.engine.MeshFace3D
import com.example.cad.model.Solid3DEntity
import com.example.cad.model.Vec3
import com.example.ui.theme.*
import kotlin.math.*

@Composable
fun Cad3DViewportCanvas(
    solids: List<Solid3DEntity>,
    selectedSolidId: String?,
    yawDeg: Float,
    pitchDeg: Float,
    zoom: Float,
    panOffset: Offset,
    wireframeOnly: Boolean,
    onOrbitPanZoom: (dYaw: Float, dPitch: Float, zoomFactor: Float, pan: Offset) -> Unit,
    modifier: Modifier = Modifier
) {
    Canvas(
        modifier = modifier
            .fillMaxSize()
            .clipToBounds()
            .background(CadVoidBlack)
            .semantics { contentDescription = "Interactive 3D CAD viewport" }
            .pointerInput(Unit) {
                detectTransformGestures { _, pan, gestureZoom, _ ->
                    if (abs(gestureZoom - 1f) > 0.01f) {
                        onOrbitPanZoom(0f, 0f, gestureZoom, Offset.Zero)
                    } else {
                        onOrbitPanZoom(pan.x * 0.45f, -pan.y * 0.35f, 1f, Offset.Zero)
                    }
                }
            }
    ) {
        val cx = size.width * 0.5f + panOffset.x
        val cy = size.height * 0.54f + panOffset.y
        val yaw = Math.toRadians(yawDeg.toDouble())
        val pitch = Math.toRadians(pitchDeg.toDouble())
        val cyaw = cos(yaw); val syaw = sin(yaw)
        val cpitch = cos(pitch); val spitch = sin(pitch)

        fun project(v: Vec3): Triple<Float, Float, Double> {
            val rx = v.x * cyaw - v.y * syaw
            val ry = v.x * syaw + v.y * cyaw
            val rz = v.z
            val py = ry * cpitch - rz * spitch
            val pz = ry * spitch + rz * cpitch
            val persp = 900.0 / (900.0 - py * 0.35).coerceAtLeast(180.0)
            val sx = (cx + rx * zoom * persp).toFloat()
            val sy = (cy - pz * zoom * persp).toFloat()
            return Triple(sx, sy, py)
        }

        // Ground plane grid (-200..200)
        val gridStep = 40.0
        for (i in -5..5) {
            val v = i * gridStep
            val p1 = project(Vec3(v, -200.0, 0.0))
            val p2 = project(Vec3(v, 200.0, 0.0))
            val q1 = project(Vec3(-200.0, v, 0.0))
            val q2 = project(Vec3(200.0, v, 0.0))
            val col = if (i == 0) CadCyan.copy(alpha = 0.45f) else CadBorder.copy(alpha = 0.35f)
            drawLine(col, Offset(p1.first, p1.second), Offset(p2.first, p2.second), if (i == 0) 1.6f else 1f)
            drawLine(col, Offset(q1.first, q1.second), Offset(q2.first, q2.second), if (i == 0) 1.6f else 1f)
        }

        // Collect all faces & depth-sort (painter's algorithm)
        val allFaces = mutableListOf<Pair<MeshFace3D, Boolean>>()
        solids.forEach { s ->
            val isSel = s.id == selectedSolidId
            Cad3DEngine.generateFaces(s).forEach { f -> allFaces.add(f to isSel) }
        }

        val lightDir = Vec3(0.45, 0.55, 0.72).normalized()

        val sorted = allFaces.map { (face, isSel) ->
            val projected = face.vertices.map(::project)
            val avgDepth = projected.map { it.third }.average()
            Triple(face, projected, Pair(avgDepth, isSel))
        }.sortedBy { it.third.first }

        for ((face, proj, meta) in sorted) {
            val isSel = meta.second
            if (proj.size < 3) continue
            val path = Path().apply {
                moveTo(proj[0].first, proj[0].second)
                for (i in 1 until proj.size) lineTo(proj[i].first, proj[i].second)
                close()
            }
            val baseCol = if (isSel) CadAmber else if (face.isSubtract) CadCoral else aciToColor(face.colorAci)
            val ndotl = abs(face.normal.dot(lightDir)).toFloat().coerceIn(0.22f, 1.0f)

            if (!wireframeOnly) {
                val shaded = Color(
                    red = (baseCol.red * (0.35f + 0.65f * ndotl)).coerceIn(0f, 1f),
                    green = (baseCol.green * (0.35f + 0.65f * ndotl)).coerceIn(0f, 1f),
                    blue = (baseCol.blue * (0.35f + 0.65f * ndotl)).coerceIn(0f, 1f),
                    alpha = if (face.isSubtract) 0.42f else 0.78f
                )
                drawPath(path, shaded)
            }
            drawPath(path, baseCol.copy(alpha = if (wireframeOnly) 0.92f else 0.9f), style = Stroke(width = if (isSel) 2.2f else 1.1f))
        }

        // 3D Axis Triad (Top-Left Corner)
        val gizmoCenter = Offset(72f, 84f)
        fun projAxis(v: Vec3): Offset {
            val rx = v.x * cyaw - v.y * syaw
            val ry = v.x * syaw + v.y * cyaw
            val pz = ry * spitch + v.z * cpitch
            return Offset(gizmoCenter.x + rx.toFloat() * 42f, gizmoCenter.y - pz.toFloat() * 42f)
        }
        drawLine(CadCoral, gizmoCenter, projAxis(Vec3(1.0, 0.0, 0.0)), 3f)
        drawLine(CadGreen, gizmoCenter, projAxis(Vec3(0.0, 1.0, 0.0)), 3f)
        drawLine(CadBlue, gizmoCenter, projAxis(Vec3(0.0, 0.0, 1.0)), 3f)
        drawCircle(CadTextPrimary, 4f, gizmoCenter)
    }
}
