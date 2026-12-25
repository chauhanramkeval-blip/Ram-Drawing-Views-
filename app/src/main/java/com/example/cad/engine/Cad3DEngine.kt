package com.example.cad.engine

import com.example.cad.model.*
import kotlin.math.*

data class MeshFace3D(
    val vertices: List<Vec3>,
    val colorAci: Int,
    val normal: Vec3,
    val isSubtract: Boolean = false
)

enum class ViewPreset3D(val label: String, val yawDeg: Float, val pitchDeg: Float) {
    SW_ISO("SW Iso", 45f, 35f),
    SE_ISO("SE Iso", -45f, 35f),
    NE_ISO("NE Iso", -135f, 35f),
    NW_ISO("NW Iso", 135f, 35f),
    TOP("Top", 0f, 89f),
    FRONT("Front", 0f, 0f),
    RIGHT("Right", 90f, 0f)
}

object Cad3DEngine {

    fun generateFaces(solid: Solid3DEntity, defaultColorAci: Int = 4): List<MeshFace3D> {
        if (solid.profilePoints.size < 2) return emptyList()
        val color = solid.colorAci ?: defaultColorAci
        val faces = when (solid.kind) {
            Solid3DKind.EXTRUDE, Solid3DKind.PRESSPULL -> buildExtrude(solid, color, 1.0)
            Solid3DKind.LOFT -> buildExtrude(solid, color, solid.topScale)
            Solid3DKind.SWEEP -> buildSweep(solid, color)
            Solid3DKind.REVOLVE -> buildRevolve(solid, color)
        }
        return faces.map { f ->
            val transformed = f.vertices.map { transformVertex(it, solid) }
            val n = computeNormal(transformed)
            f.copy(vertices = transformed, normal = n, isSubtract = solid.booleanOp == CadBooleanOp.SUBTRACT)
        }
    }

    private fun buildExtrude(solid: Solid3DEntity, color: Int, topScale: Double): List<MeshFace3D> {
        val pts = solid.profilePoints
        val center = Bounds2D.fromPoints(pts)?.center ?: Vec2(0.0, 0.0)
        val z0 = solid.baseElevation
        val z1 = solid.baseElevation + solid.height
        val bottom = pts.map { Vec3(it.x, it.y, z0) }
        val top = pts.map { p ->
            val s = p.scaleAround(center, topScale)
            Vec3(s.x, s.y, z1)
        }
        val faces = mutableListOf<MeshFace3D>()
        faces.add(MeshFace3D(bottom.reversed(), color, Vec3(0.0, 0.0, -1.0)))
        faces.add(MeshFace3D(top, color, Vec3(0.0, 0.0, 1.0)))
        for (i in pts.indices) {
            val next = (i + 1) % pts.size
            val quad = listOf(bottom[i], bottom[next], top[next], top[i])
            faces.add(MeshFace3D(quad, color, computeNormal(quad)))
        }
        return faces
    }

    private fun buildSweep(solid: Solid3DEntity, color: Int): List<MeshFace3D> {
        val pts = solid.profilePoints
        val z0 = solid.baseElevation
        val slices = 5
        val rings = (0..slices).map { s ->
            val t = s.toDouble() / slices
            val z = z0 + solid.height * t
            val driftX = sin(t * PI) * 28.0
            val driftY = t * 18.0
            pts.map { p -> Vec3(p.x + driftX, p.y + driftY, z) }
        }
        val faces = mutableListOf<MeshFace3D>()
        faces.add(MeshFace3D(rings.first().reversed(), color, Vec3(0.0, 0.0, -1.0)))
        faces.add(MeshFace3D(rings.last(), color, Vec3(0.0, 0.0, 1.0)))
        for (s in 0 until slices) {
            for (i in pts.indices) {
                val next = (i + 1) % pts.size
                val quad = listOf(rings[s][i], rings[s][next], rings[s + 1][next], rings[s + 1][i])
                faces.add(MeshFace3D(quad, color, computeNormal(quad)))
            }
        }
        return faces
    }

    private fun buildRevolve(solid: Solid3DEntity, color: Int): List<MeshFace3D> {
        val center = Bounds2D.fromPoints(solid.profilePoints)?.center ?: Vec2(0.0, 0.0)
        val radius = (Bounds2D.fromPoints(solid.profilePoints)?.width ?: 40.0) * 0.45
        val steps = 14
        val sweepRad = Math.toRadians(solid.revolveAngleDeg.coerceIn(30.0, 360.0))
        val h = solid.height.coerceAtLeast(20.0)
        val profile = listOf(
            0.35 * radius to 0.0,
            1.0 * radius to 0.25 * h,
            0.75 * radius to 0.65 * h,
            0.95 * radius to h
        )
        val rings = (0..steps).map { s ->
            val a = sweepRad * s / steps
            profile.map { (r, z) ->
                Vec3(center.x + r * cos(a), center.y + r * sin(a), solid.baseElevation + z)
            }
        }
        val faces = mutableListOf<MeshFace3D>()
        for (s in 0 until steps) {
            for (i in 0 until profile.size - 1) {
                val quad = listOf(rings[s][i], rings[s + 1][i], rings[s + 1][i + 1], rings[s][i + 1])
                faces.add(MeshFace3D(quad, color, computeNormal(quad)))
            }
        }
        return faces
    }

    fun convertEntitiesToSolids(doc: CadDocument, defaultHeight: Double = 45.0): List<Solid3DEntity> {
        val existing = doc.entities.filterIsInstance<Solid3DEntity>()
        if (existing.isNotEmpty()) return existing
        val generated = mutableListOf<Solid3DEntity>()
        for (e in doc.entities.filter { doc.isEntityVisible(it) }) {
            when (e) {
                is PolylineEntity -> if (e.isClosed && e.vertices.size >= 3) {
                    generated.add(
                        Solid3DEntity(
                            layerName = "3D_SOLIDS",
                            colorAci = doc.resolveColorAci(e),
                            kind = Solid3DKind.EXTRUDE,
                            profilePoints = e.vertices,
                            height = defaultHeight
                        )
                    )
                }
                is CircleEntity -> {
                    generated.add(
                        Solid3DEntity(
                            layerName = "3D_SOLIDS",
                            colorAci = doc.resolveColorAci(e),
                            kind = Solid3DKind.EXTRUDE,
                            profilePoints = CadGeometry.polygonVertices(e.center, e.radius, 18),
                            height = defaultHeight * 0.8
                        )
                    )
                }
                is LineEntity -> {
                    // Extrude thin wall ribbon for floorplan walls
                    val dir = (e.end - e.start).normalized()
                    val perp = Vec2(-dir.y, dir.x) * 3.5
                    generated.add(
                        Solid3DEntity(
                            layerName = "3D_SOLIDS",
                            colorAci = doc.resolveColorAci(e),
                            kind = Solid3DKind.EXTRUDE,
                            profilePoints = listOf(e.start - perp, e.end - perp, e.end + perp, e.start + perp),
                            height = if (e.layerName.equals("WALLS", true)) 75.0 else 18.0
                        )
                    )
                }
                else -> Unit
            }
            if (generated.size >= 40) break
        }
        return generated
    }

    private fun transformVertex(v: Vec3, solid: Solid3DEntity): Vec3 {
        val center = Bounds2D.fromPoints(solid.profilePoints)?.center ?: Vec2(0.0, 0.0)
        val cz = solid.baseElevation + solid.height * 0.5
        var x = v.x - center.x
        var y = v.y - center.y
        var z = v.z - cz

        // Rotate Z
        if (abs(solid.rotationZDeg) > 0.01) {
            val r = Math.toRadians(solid.rotationZDeg)
            val nx = x * cos(r) - y * sin(r)
            val ny = x * sin(r) + y * cos(r)
            x = nx; y = ny
        }
        // Rotate X
        if (abs(solid.rotationXDeg) > 0.01) {
            val r = Math.toRadians(solid.rotationXDeg)
            val ny = y * cos(r) - z * sin(r)
            val nz = y * sin(r) + z * cos(r)
            y = ny; z = nz
        }
        // Rotate Y
        if (abs(solid.rotationYDeg) > 0.01) {
            val r = Math.toRadians(solid.rotationYDeg)
            val nx = x * cos(r) + z * sin(r)
            val nz = -x * sin(r) + z * cos(r)
            x = nx; z = nz
        }

        return Vec3(
            x + center.x + solid.offset3D.x,
            y + center.y + solid.offset3D.y,
            z + cz + solid.offset3D.z
        )
    }

    private fun computeNormal(verts: List<Vec3>): Vec3 {
        if (verts.size < 3) return Vec3(0.0, 0.0, 1.0)
        val a = verts[1] - verts[0]
        val b = verts[2] - verts[0]
        return a.cross(b).normalized()
    }
}
