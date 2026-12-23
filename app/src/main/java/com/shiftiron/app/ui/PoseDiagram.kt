package com.shiftiron.app.ui

import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.shiftiron.app.model.MUSCLE_LABEL
import com.shiftiron.app.ui.theme.ShiftColors
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

data class GearSpec(val type: String, val anchor: String? = null, val pad: String? = null)

data class PoseSpec(
    val torso: Float,
    val thighL: Float,
    val kneeL: Float,
    val thighR: Float,
    val kneeR: Float,
    val armL: Float,
    val elbowL: Float,
    val armR: Float,
    val elbowR: Float,
    val hipX: Float?,
    val hipY: Float?,
    val plant: String,
    val muscles: List<String>,
    val gear: GearSpec,
    val arc: String,
)

data class DiagramSpec(val id: String, val name: String, val start: PoseSpec, val end: PoseSpec)

object DiagramCatalog {
    private var cache: Map<String, DiagramSpec>? = null

    fun all(context: Context): List<DiagramSpec> = load(context).values.toList()

    fun get(context: Context, id: String): DiagramSpec {
        val map = load(context)
        return map[id] ?: map["generic"] ?: fallback()
    }

    private fun load(context: Context): Map<String, DiagramSpec> {
        cache?.let { return it }
        val parsed = runCatching {
            val text = context.assets.open("diagrams.json").bufferedReader().use { it.readText() }
            val array = JSONArray(text)
            List(array.length()) { index -> diagram(array.getJSONObject(index)) }.associateBy { it.id }
        }.getOrDefault(mapOf("generic" to fallback()))
        cache = parsed
        return parsed
    }

    private fun diagram(obj: JSONObject): DiagramSpec {
        return DiagramSpec(
            id = obj.getString("id"),
            name = obj.optString("name"),
            start = pose(obj.getJSONObject("start")),
            end = pose(obj.getJSONObject("end")),
        )
    }

    private fun pose(obj: JSONObject): PoseSpec {
        val gear = obj.getJSONObject("gear")
        return PoseSpec(
            torso = obj.num("torso"),
            thighL = obj.num("thighL", 6f),
            kneeL = obj.num("kneeL", 8f),
            thighR = obj.num("thighR", 4f),
            kneeR = obj.num("kneeR", 6f),
            armL = obj.num("armL", 12f),
            elbowL = obj.num("elbowL", 8f),
            armR = obj.num("armR", 12f),
            elbowR = obj.num("elbowR", 8f),
            hipX = obj.numOrNull("hipX"),
            hipY = obj.numOrNull("hipY"),
            plant = obj.optString("plant", "feet"),
            muscles = obj.optJSONArray("muscles")?.let { array ->
                List(array.length()) { array.optString(it) }
            } ?: emptyList(),
            gear = GearSpec(
                type = gear.optString("type", "dumbbell"),
                anchor = gear.optString("anchor").takeIf { it.isNotBlank() },
                pad = gear.optString("pad").takeIf { it.isNotBlank() },
            ),
            arc = obj.optString("arc", "knee"),
        )
    }

    private fun fallback(): DiagramSpec {
        val gear = GearSpec("dumbbell")
        val start = PoseSpec(0f, 6f, 8f, 4f, 6f, 12f, 8f, 12f, 8f, null, null, "feet", listOf("core"), gear, "knee")
        val end = start.copy(torso = 10f, thighL = 52f, kneeL = 70f, thighR = 46f, kneeR = 64f, muscles = listOf("core", "quads"))
        return DiagramSpec("generic", "General strength", start, end)
    }
}

private fun JSONObject.num(key: String, default: Float = 0f): Float {
    if (!has(key) || isNull(key)) return default
    return getDouble(key).toFloat()
}

private fun JSONObject.numOrNull(key: String): Float? {
    if (!has(key) || isNull(key)) return null
    return getDouble(key).toFloat()
}

private data class Pt(var x: Float, var y: Float)

private data class FigurePoints(
    val hip: Pt,
    val shoulder: Pt,
    val neck: Pt,
    val head: Pt,
    val kneeL: Pt,
    val ankleL: Pt,
    val kneeR: Pt,
    val ankleR: Pt,
    val elbowL: Pt,
    val handL: Pt,
    val elbowR: Pt,
    val handR: Pt,
) {
    fun all() = listOf(hip, shoulder, neck, head, kneeL, ankleL, kneeR, ankleR, elbowL, handL, elbowR, handR)
}

private data class FrameBox(
    val scale: Float,
    val tx: Float,
    val ty: Float,
    val floorY: Float,
)

private const val TORSO = 72f
private const val THIGH = 66f
private const val SHIN = 62f
private const val UPPER = 42f
private const val FORE = 38f

private fun lerp(a: Float, b: Float, t: Float): Float = a + (b - a) * t

private fun polar(origin: Pt, deg: Float, len: Float): Pt {
    val rad = Math.toRadians(deg.toDouble())
    return Pt(origin.x + sin(rad).toFloat() * len, origin.y + cos(rad).toFloat() * len)
}

private fun interpolatePose(start: PoseSpec, end: PoseSpec, t: Float): PoseSpec {
    return start.copy(
        torso = lerp(start.torso, end.torso, t),
        thighL = lerp(start.thighL, end.thighL, t),
        kneeL = lerp(start.kneeL, end.kneeL, t),
        thighR = lerp(start.thighR, end.thighR, t),
        kneeR = lerp(start.kneeR, end.kneeR, t),
        armL = lerp(start.armL, end.armL, t),
        elbowL = lerp(start.elbowL, end.elbowL, t),
        armR = lerp(start.armR, end.armR, t),
        elbowR = lerp(start.elbowR, end.elbowR, t),
        hipX = if (start.hipX != null || end.hipX != null) lerp(start.hipX ?: 140f, end.hipX ?: 140f, t) else null,
        hipY = if (start.hipY != null || end.hipY != null) lerp(start.hipY ?: 180f, end.hipY ?: 180f, t) else null,
    )
}

private fun rawPoints(pose: PoseSpec): FigurePoints {
    val hip = Pt(pose.hipX ?: 140f, pose.hipY ?: 180f)
    val upAngle = 180f - pose.torso
    val shoulder = polar(hip, upAngle, TORSO)
    val neck = polar(shoulder, upAngle, 10f)
    val head = polar(shoulder, upAngle, 25f)
    val kneeL = polar(hip, pose.thighL, THIGH)
    val ankleL = polar(kneeL, pose.thighL - pose.kneeL, SHIN)
    val kneeR = polar(hip, pose.thighR, THIGH)
    val ankleR = polar(kneeR, pose.thighR - pose.kneeR, SHIN)
    val elbowL = polar(shoulder, pose.armL, UPPER)
    val handL = polar(elbowL, pose.armL + pose.elbowL, FORE)
    val elbowR = polar(shoulder, pose.armR, UPPER)
    val handR = polar(elbowR, pose.armR + pose.elbowR, FORE)
    val fig = FigurePoints(hip, shoulder, neck, head, kneeL, ankleL, kneeR, ankleR, elbowL, handL, elbowR, handR)
    when {
        pose.gear.type == "pullup" -> {
            val barY = min(fig.handL.y, fig.handR.y)
            shift(fig, 0f, 56f - barY)
        }
        pose.plant == "feet" -> {
            val lowestFoot = max(fig.ankleL.y, fig.ankleR.y)
            shift(fig, 0f, 320f - lowestFoot)
        }
    }
    return fig
}

private fun shift(figure: FigurePoints, dx: Float, dy: Float) {
    figure.all().forEach {
        it.x += dx
        it.y += dy
    }
}

private fun cableOnRight(start: PoseSpec): Boolean {
    return start.gear.type == "cable" && start.armL >= 0f
}

private fun computeFrame(start: PoseSpec, end: PoseSpec, width: Float, height: Float): FrameBox {
    val samples = listOf(0f, 0.5f, 1f).map { rawPoints(interpolatePose(start, end, it)) }
    var minX = Float.POSITIVE_INFINITY
    var maxX = Float.NEGATIVE_INFINITY
    var minY = Float.POSITIVE_INFINITY
    var maxY = Float.NEGATIVE_INFINITY
    for (pts in samples) {
        for (p in pts.all()) {
            if (p.x < minX) minX = p.x
            if (p.x > maxX) maxX = p.x
            if (p.y < minY) minY = p.y
            if (p.y > maxY) maxY = p.y
        }
    }
    val cableRight = cableOnRight(start)
    val cableLeft = start.gear.type == "cable" && !cableRight
    minX -= if (cableLeft) 58f else 30f
    maxX += if (cableRight) 62f else 34f
    minY -= if (start.gear.type == "pullup") 36f else 32f
    maxY += 20f

    val floorRaw = when {
        start.gear.type == "pullup" -> maxY + 8f
        start.plant == "feet" -> 330f
        else -> maxY - 2f
    }
    if (floorRaw > maxY) maxY = floorRaw

    val padX = width * 0.06f
    val padTop = height * 0.14f
    val padBottom = height * 0.07f
    val availW = max(1f, width - padX * 2f)
    val availH = max(1f, height - padTop - padBottom)
    val spanW = max(1f, maxX - minX)
    val spanH = max(1f, maxY - minY)
    val scale = min(availW / spanW, availH / spanH)

    val cx = (minX + maxX) / 2f
    val tx = width / 2f - cx * scale
    val usedH = spanH * scale
    val ty = padTop + (availH - usedH) * 0.62f - minY * scale
    val floorY = floorRaw * scale + ty
    return FrameBox(scale, tx, ty, floorY)
}

private fun project(points: FigurePoints, frame: FrameBox): FigurePoints {
    fun Pt.m() = Pt(x * frame.scale + frame.tx, y * frame.scale + frame.ty)
    return FigurePoints(
        hip = points.hip.m(),
        shoulder = points.shoulder.m(),
        neck = points.neck.m(),
        head = points.head.m(),
        kneeL = points.kneeL.m(),
        ankleL = points.ankleL.m(),
        kneeR = points.kneeR.m(),
        ankleR = points.ankleR.m(),
        elbowL = points.elbowL.m(),
        handL = points.handL.m(),
        elbowR = points.elbowR.m(),
        handR = points.handR.m(),
    )
}

private fun Pt.o() = Offset(x, y)

private fun unitVec(a: Pt, b: Pt): Triple<Float, Float, Float> {
    val dx = b.x - a.x
    val dy = b.y - a.y
    val len = hypot(dx.toDouble(), dy.toDouble()).toFloat().coerceAtLeast(1f)
    return Triple(dx / len, dy / len, len)
}

private fun capsulePath(a: Pt, b: Pt, rA: Float, rB: Float): Path {
    val (dx, dy, _) = unitVec(a, b)
    val nx = -dy
    val ny = dx
    val a1 = Pt(a.x + nx * rA, a.y + ny * rA)
    val a2 = Pt(a.x - nx * rA, a.y - ny * rA)
    val b1 = Pt(b.x + nx * rB, b.y + ny * rB)
    val b2 = Pt(b.x - nx * rB, b.y - ny * rB)
    val bCap = Pt(b.x + dx * rB, b.y + dy * rB)
    val aCap = Pt(a.x - dx * rA, a.y - dy * rA)
    return Path().apply {
        moveTo(a1.x, a1.y)
        lineTo(b1.x, b1.y)
        quadraticTo(bCap.x + nx * rB * 0.55f, bCap.y + ny * rB * 0.55f, bCap.x, bCap.y)
        quadraticTo(bCap.x - nx * rB * 0.55f, bCap.y - ny * rB * 0.55f, b2.x, b2.y)
        lineTo(a2.x, a2.y)
        quadraticTo(aCap.x - nx * rA * 0.55f, aCap.y - ny * rA * 0.55f, aCap.x, aCap.y)
        quadraticTo(aCap.x + nx * rA * 0.55f, aCap.y + ny * rA * 0.55f, a1.x, a1.y)
        close()
    }
}

private fun muscleBellyPath(
    a: Pt,
    b: Pt,
    side: Float,
    tStart: Float,
    tEnd: Float,
    offset: Float,
    bulge: Float,
): Path {
    val (dx, dy, _) = unitVec(a, b)
    val nx = -dy * side
    val ny = dx * side
    val p0x = lerp(a.x, b.x, tStart) + nx * offset
    val p0y = lerp(a.y, b.y, tStart) + ny * offset
    val p1x = lerp(a.x, b.x, tEnd) + nx * offset
    val p1y = lerp(a.y, b.y, tEnd) + ny * offset
    val midT = (tStart + tEnd) / 2f
    val mx = lerp(a.x, b.x, midT)
    val my = lerp(a.y, b.y, midT)
    return Path().apply {
        moveTo(p0x, p0y)
        quadraticTo(mx + nx * (offset + bulge), my + ny * (offset + bulge), p1x, p1y)
        quadraticTo(mx + nx * (offset - bulge * 0.32f), my + ny * (offset - bulge * 0.32f), p0x, p0y)
        close()
    }
}

private fun torsoPath(hip: Pt, shoulder: Pt, scale: Float): Path {
    val (dx, dy, len) = unitVec(hip, shoulder)
    val fx = -dy
    val fy = dx
    fun pt(t: Float, f: Float) = Pt(hip.x + dx * len * t + fx * f * scale, hip.y + dy * len * t + fy * f * scale)
    val pelvF = pt(0.02f, 10.5f)
    val waistF = pt(0.42f, 9f)
    val chestF = pt(0.84f, 13.5f)
    val chestTop = pt(0.98f, 12f)
    val neckF = pt(1.03f, 5.5f)
    val neckB = pt(1.02f, -6.5f)
    val trapB = pt(0.96f, -12.5f)
    val upperB = pt(0.82f, -13f)
    val lowB = pt(0.38f, -8.5f)
    val gluteB = pt(0.02f, -13.5f)
    val baseMid = pt(-0.08f, -2f)
    return Path().apply {
        moveTo(pelvF.x, pelvF.y)
        quadraticTo(waistF.x, waistF.y, chestF.x, chestF.y)
        quadraticTo(chestTop.x, chestTop.y, neckF.x, neckF.y)
        lineTo(neckB.x, neckB.y)
        quadraticTo(trapB.x, trapB.y, upperB.x, upperB.y)
        quadraticTo(lowB.x, lowB.y, gluteB.x, gluteB.y)
        quadraticTo(baseMid.x, baseMid.y, pelvF.x, pelvF.y)
        close()
    }
}

private fun arcValue(pose: PoseSpec): Triple<String, Int, String> {
    return when (pose.arc) {
        "knee" -> Triple("Knee", pose.kneeL.roundToInt(), "knee")
        "hip" -> {
            val value = if (pose.torso <= -60f) abs(pose.thighL + pose.torso) else abs(pose.thighL - pose.torso)
            Triple("Hip", value.roundToInt(), "hip")
        }
        "shoulder" -> Triple("Shoulder", abs(pose.armL).roundToInt(), "shoulder")
        else -> Triple("Elbow", pose.elbowL.roundToInt(), "elbow")
    }
}

private fun jointReading(pose: PoseSpec): String {
    val (label, n, at) = arcValue(pose)
    return when (at) {
        "knee" -> when {
            n < 20 -> "$label ${n}° · almost straight"
            n < 55 -> "$label ${n}° · soft bend"
            n < 95 -> "$label ${n}° · working bend"
            else -> "$label ${n}° · deep"
        }
        "hip" -> {
            val supine = pose.torso <= -60f
            when {
                n < 30 -> "$label ${n}° · ${if (supine) "extended" else "standing tall"}"
                n < 70 -> "$label ${n}° · ${if (supine) "hips low" else "hinging"}"
                else -> "$label ${n}° · folded"
            }
        }
        "shoulder" -> when {
            n < 25 -> "$label ${n}° · arm at side"
            n < 70 -> "$label ${n}° · arm rising"
            else -> "$label ${n}° · arm out"
        }
        else -> when {
            n < 20 -> "$label ${n}° · nearly straight"
            n < 70 -> "$label ${n}° · soft bend"
            else -> "$label ${n}° · bent"
        }
    }
}

private fun motionTrackPoint(pose: PoseSpec, points: FigurePoints): Pt {
    if (pose.gear.type in listOf("barbell", "dumbbell", "cable") && (pose.arc == "elbow" || pose.arc == "shoulder")) {
        return points.handL
    }
    return when (pose.arc) {
        "knee" -> if (pose.torso <= -60f) points.ankleL else points.hip
        "hip" -> if (pose.torso <= -60f) points.hip else points.shoulder
        else -> points.handL
    }
}

fun gearIcon(type: String): ImageVector {
    return rememberGear[type] ?: rememberGear.getValue("dumbbell")
}

private val rememberGear: Map<String, ImageVector> = mapOf(
    "barbell" to icon { bar(3f, 21f, 11f) },
    "dumbbell" to icon { bar(5f, 19f, 11f); plate(4f); plate(17f) },
    "cable" to icon {
        path(fill = SolidColor(ShiftColors.Steel)) { rect(4f, 3f, 3f, 18f) }
        path(stroke = SolidColor(ShiftColors.Cyan), strokeLineWidth = 1.6f) {
            moveTo(7f, 5f)
            lineTo(16f, 16f)
        }
    },
    "belt" to icon {
        path(fill = SolidColor(ShiftColors.Cyan)) { rect(4f, 12f, 16f, 3f) }
    },
    "pullup" to icon {
        path(fill = SolidColor(ShiftColors.Steel)) {
            rect(4f, 4f, 16f, 2f)
            rect(5f, 4f, 2f, 5f)
            rect(17f, 4f, 2f, 5f)
        }
    },
    "machine" to icon {
        path(fill = SolidColor(ShiftColors.Steel)) {
            rect(3f, 14f, 10f, 3f)
            rect(14f, 6f, 3f, 12f)
        }
    },
    "none" to icon {
        path(fill = SolidColor(ShiftColors.Steel)) { rect(3f, 16f, 18f, 3f) }
    },
)

private fun icon(block: ImageVector.Builder.() -> Unit): ImageVector {
    return ImageVector.Builder(
        name = "gear",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).apply(block).build()
}

private fun ImageVector.Builder.bar(from: Float, to: Float, y: Float) {
    path(fill = SolidColor(ShiftColors.Cyan)) { rect(from, y, to - from, 2f) }
}

private fun ImageVector.Builder.plate(x: Float) {
    path(fill = SolidColor(ShiftColors.Steel)) { rect(x, 8f, 3f, 8f) }
}

private fun androidx.compose.ui.graphics.vector.PathBuilder.rect(x: Float, y: Float, w: Float, h: Float) {
    moveTo(x, y)
    lineTo(x + w, y)
    lineTo(x + w, y + h)
    lineTo(x, y + h)
    close()
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PoseDiagram(
    start: PoseSpec,
    end: PoseSpec,
    muscles: List<String>,
    photo: ImageBitmap?,
    modifier: Modifier = Modifier,
) {
    val activeMuscles = muscles.ifEmpty { start.muscles }
    val labels = activeMuscles.map { MUSCLE_LABEL[it] ?: it }
    var showMotion by remember(start, end) { mutableStateOf(true) }
    var playing by remember(start, end) { mutableStateOf(true) }
    var progress by remember(start, end) { mutableFloatStateOf(0f) }

    LaunchedEffect(showMotion, playing, start, end) {
        if (!showMotion || !playing) return@LaunchedEffect
        var origin = 0L
        val cycleNs = 3_000_000_000L
        while (true) {
            withFrameNanos { frameTime ->
                if (origin == 0L) origin = frameTime
                val elapsed = (frameTime - origin) % cycleNs
                val phase = (elapsed.toDouble() / cycleNs.toDouble()) * PI * 2.0
                val raw = (0.5 - 0.5 * cos(phase)).toFloat()
                progress = when {
                    raw < 0.08f -> 0f
                    raw > 0.92f -> 1f
                    else -> (raw - 0.08f) / 0.84f
                }
            }
        }
    }

    val from = remember(start) { arcValue(start) }
    val to = remember(end) { arcValue(end) }
    val travel = if (abs(to.second - from.second) < 8) {
        "${from.first} stays near ${to.second}°"
    } else {
        "${from.first} moves from ${from.second}° to ${to.second}°"
    }
    val currentPose = remember(start, end, progress) { interpolatePose(start, end, progress) }
    val atFinish = progress >= 0.5f

    Column(modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        // Muscle chips + gear icon
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(
                gearIcon(start.gear.type),
                contentDescription = start.gear.type,
                tint = Color.Unspecified,
                modifier = Modifier.size(22.dp),
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                (if (labels.isEmpty()) listOf("Working muscles") else labels).forEach { label ->
                    Surface(
                        color = ShiftColors.Cyan.copy(alpha = 0.12f),
                        shape = CircleShape,
                        border = BorderStroke(1.dp, ShiftColors.Cyan.copy(alpha = 0.35f)),
                    ) {
                        Text(
                            label,
                            color = ShiftColors.Cyan,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        )
                    }
                }
            }
        }

        if (photo != null) {
            Image(
                bitmap = photo,
                contentDescription = "Custom demo photo",
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1.4f)
                    .clip(RoundedCornerShape(16.dp)),
                contentScale = ContentScale.Crop,
            )
        }

        // Travel summary + Motion / 2-Step switcher
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(travel, color = ShiftColors.Steel, fontSize = 12.sp, fontWeight = FontWeight.Medium)
            Row(
                Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .background(ShiftColors.Obsidian)
                    .border(1.dp, ShiftColors.Line, RoundedCornerShape(12.dp))
                    .padding(2.dp),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                ModePill("Motion", showMotion) { showMotion = true }
                ModePill("2-Step", !showMotion) { showMotion = false }
            }
        }

        if (showMotion) {
            Box(Modifier.fillMaxWidth()) {
                FigureStage(
                    pose = currentPose,
                    ghostPose = if (atFinish) start else end,
                    startPose = start,
                    endPose = end,
                    muscles = activeMuscles,
                    aspect = 320f / 230f,
                    description = "Animated demonstration from start to finish",
                    modifier = Modifier.fillMaxWidth(),
                )
                // Top-left live phase badge
                Surface(
                    color = ShiftColors.Obsidian.copy(alpha = 0.88f),
                    shape = CircleShape,
                    border = BorderStroke(1.dp, ShiftColors.Line),
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(10.dp),
                ) {
                    Text(
                        if (atFinish) "2 · FINISH" else "1 · START",
                        color = ShiftColors.Steel,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 0.8.sp,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                }
                // Top-right Play / Pause pill (never overlaps feet or floor mat)
                Surface(
                    color = ShiftColors.Obsidian.copy(alpha = 0.88f),
                    shape = CircleShape,
                    border = BorderStroke(1.dp, ShiftColors.Cyan.copy(alpha = 0.45f)),
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(10.dp)
                        .clip(CircleShape)
                        .clickable { playing = !playing },
                ) {
                    Text(
                        if (playing) "Pause" else "Play",
                        color = ShiftColors.Cyan,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                    )
                }
            }

            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StepCard(
                    title = "1 · START",
                    reading = jointReading(start),
                    active = !atFinish,
                    modifier = Modifier.weight(1f),
                    onClick = {
                        playing = false
                        progress = 0f
                    },
                )
                StepCard(
                    title = "2 · FINISH",
                    reading = jointReading(end),
                    active = atFinish,
                    modifier = Modifier.weight(1f),
                    onClick = {
                        playing = false
                        progress = 1f
                    },
                )
            }
        } else {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Box {
                        FigureStage(
                            pose = start,
                            ghostPose = null,
                            startPose = start,
                            endPose = end,
                            muscles = activeMuscles,
                            aspect = 240f / 230f,
                            description = "Start position",
                            modifier = Modifier.fillMaxWidth(),
                        )
                        BadgeChip("1 · START", Modifier.align(Alignment.TopStart).padding(8.dp))
                    }
                    Text(jointReading(start), color = ShiftColors.Steel, fontSize = 11.sp)
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Box {
                        FigureStage(
                            pose = end,
                            ghostPose = null,
                            startPose = start,
                            endPose = end,
                            muscles = activeMuscles,
                            aspect = 240f / 230f,
                            description = "Finish position",
                            modifier = Modifier.fillMaxWidth(),
                        )
                        BadgeChip("2 · FINISH", Modifier.align(Alignment.TopStart).padding(8.dp))
                    }
                    Text(jointReading(end), color = ShiftColors.Steel, fontSize = 11.sp)
                }
            }
        }

        Text(
            "Cyan glow marks ${labels.joinToString(" · ").ifBlank { "working muscles" }}. Dashed arrow traces the rep path.",
            color = ShiftColors.Muted,
            fontSize = 12.sp,
        )
    }
}

@Composable
private fun ModePill(label: String, selected: Boolean, onClick: () -> Unit) {
    Surface(
        color = if (selected) ShiftColors.Cyan else Color.Transparent,
        shape = RoundedCornerShape(9.dp),
        modifier = Modifier
            .clip(RoundedCornerShape(9.dp))
            .clickable(onClick = onClick),
    ) {
        Text(
            label,
            color = if (selected) ShiftColors.OnCyan else ShiftColors.Muted,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
        )
    }
}

@Composable
private fun BadgeChip(text: String, modifier: Modifier = Modifier) {
    Surface(
        color = ShiftColors.Obsidian.copy(alpha = 0.86f),
        shape = CircleShape,
        border = BorderStroke(1.dp, ShiftColors.Line),
        modifier = modifier,
    ) {
        Text(
            text,
            color = ShiftColors.Steel,
            fontSize = 10.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 0.6.sp,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
        )
    }
}

@Composable
private fun StepCard(
    title: String,
    reading: String,
    active: Boolean,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    Surface(
        color = if (active) Color(0xFF14323C).copy(alpha = 0.65f) else ShiftColors.Obsidian.copy(alpha = 0.7f),
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, if (active) ShiftColors.Cyan.copy(alpha = 0.6f) else ShiftColors.Line),
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick),
    ) {
        Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, color = ShiftColors.Cyan, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.6.sp)
            Text(reading, color = ShiftColors.Steel, fontSize = 12.sp)
        }
    }
}

@Composable
private fun FigureStage(
    pose: PoseSpec,
    ghostPose: PoseSpec?,
    startPose: PoseSpec,
    endPose: PoseSpec,
    muscles: List<String>,
    aspect: Float,
    description: String,
    modifier: Modifier = Modifier,
) {
    Canvas(
        modifier
            .aspectRatio(aspect)
            .clip(RoundedCornerShape(16.dp))
            .border(1.dp, ShiftColors.Line, RoundedCornerShape(16.dp))
            .semantics { contentDescription = description },
    ) {
        drawAnatomicalPose(pose, ghostPose, startPose, endPose, muscles)
    }
}

private fun DrawScope.drawAnatomicalPose(
    pose: PoseSpec,
    ghostPose: PoseSpec?,
    startPose: PoseSpec,
    endPose: PoseSpec,
    muscles: List<String>,
) {
    val frame = computeFrame(startPose, endPose, size.width, size.height)
    val points = project(rawPoints(pose), frame)
    val startPts = project(rawPoints(startPose), frame)
    val endPts = project(rawPoints(endPose), frame)
    val ghostPts = ghostPose?.let { project(rawPoints(it), frame) }
    val s = frame.scale
    val lit = (if (muscles.isEmpty()) pose.muscles else muscles).toSet()

    // Studio radial backdrop
    drawRect(
        brush = Brush.radialGradient(
            colors = listOf(Color(0xFF18222F), Color(0xFF0C1117)),
            center = Offset(size.width * 0.5f, size.height * 0.42f),
            radius = max(size.width, size.height) * 0.68f,
        ),
    )

    // Subtle measurement grid
    val gridColor = ShiftColors.Secondary.copy(alpha = 0.35f)
    drawLine(gridColor, Offset(0f, size.height * 0.28f), Offset(size.width, size.height * 0.28f), 1.5f)
    drawLine(gridColor, Offset(0f, size.height * 0.56f), Offset(size.width, size.height * 0.56f), 1.5f)
    drawLine(
        gridColor,
        Offset(size.width * 0.5f, 12f),
        Offset(size.width * 0.5f, frame.floorY),
        1.5f,
        pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 8f)),
    )

    // Ground plane & ambient shadow
    drawLine(Color(0xFF334355), Offset(size.width * 0.05f, frame.floorY), Offset(size.width * 0.95f, frame.floorY), 3f, StrokeCap.Round)
    if (pose.gear.type != "pullup") {
        val rx = max(24f, 52f * s)
        drawOval(
            color = Color(0xFF06090D).copy(alpha = 0.65f),
            topLeft = Offset(points.hip.x - rx, frame.floorY - 3f),
            size = Size(rx * 2f, 7f),
        )
    }

    // Subtle ghost reference silhouette of opposite phase
    if (ghostPts != null) {
        val ghostColor = Color(0xFF7AA0C4).copy(alpha = 0.16f)
        drawPath(torsoPath(ghostPts.hip, ghostPts.shoulder, s), ghostColor)
        drawPath(capsulePath(ghostPts.hip, ghostPts.kneeL, 10f * s, 7.5f * s), ghostColor)
        drawPath(capsulePath(ghostPts.kneeL, ghostPts.ankleL, 7f * s, 4.5f * s), ghostColor)
        drawPath(capsulePath(ghostPts.shoulder, ghostPts.elbowL, 7f * s, 5.5f * s), ghostColor)
        drawPath(capsulePath(ghostPts.elbowL, ghostPts.handL, 5f * s, 3.8f * s), ghostColor)
        drawCircle(ghostColor, 12.5f * s, ghostPts.head.o())
    }

    val rearBench = pose.plant == "feet" &&
        pose.gear.type != "pullup" &&
        pose.torso > -45f &&
        startPts.ankleR.y < frame.floorY - 20f * s

    drawEquipmentBehind(pose, points, startPts, frame, rearBench)

    val bodyFront = Brush.linearGradient(listOf(Color(0xFF46586D), Color(0xFF283545)))
    val bodyBack = Brush.linearGradient(listOf(Color(0xFF2C3948), Color(0xFF1C2530)))
    val outlineFront = Color(0xFF7A93AD)
    val outlineBack = Color(0xFF141C25)

    // Far-side limbs (3D depth separation)
    val backPaths = listOf(
        capsulePath(points.hip, points.kneeR, 10.5f * s, 7.2f * s),
        capsulePath(points.kneeR, points.ankleR, 7f * s, 4.4f * s),
        capsulePath(points.shoulder, points.elbowR, 6.8f * s, 5.2f * s),
        capsulePath(points.elbowR, points.handR, 5f * s, 3.6f * s),
    )
    backPaths.forEach { p ->
        drawPath(p, bodyBack)
        drawPath(p, outlineBack, style = Stroke(1.6f, join = StrokeJoin.Round))
    }
    drawShoe(points.ankleR, s, back = true)

    // Foreground torso + neck + anatomical head
    val torso = torsoPath(points.hip, points.shoulder, s)
    drawPath(torso, bodyFront)
    drawPath(torso, outlineFront, style = Stroke(1.8f, join = StrokeJoin.Round))
    drawPath(capsulePath(points.shoulder, points.neck, 6.5f * s, 5.2f * s), bodyFront)

    val headR = 13.5f * s
    drawCircle(bodyFront, headR, points.head.o())
    drawCircle(outlineFront, headR, points.head.o(), style = Stroke(1.8f))
    val forwardDeg = 90f - pose.torso
    val brow = polar(points.head, forwardDeg, headR * 0.85f)
    val chin = polar(points.head, forwardDeg - 36f, headR * 0.92f)
    drawLine(Color(0xFFB8CCE0), brow.o(), chin.o(), max(2f, 2.2f * s), StrokeCap.Round)

    // Foreground leg
    val thighFront = capsulePath(points.hip, points.kneeL, 11.5f * s, 7.8f * s)
    val shinFront = capsulePath(points.kneeL, points.ankleL, 7.5f * s, 4.6f * s)
    drawPath(thighFront, bodyFront)
    drawPath(thighFront, outlineFront, style = Stroke(1.8f, join = StrokeJoin.Round))
    drawPath(shinFront, bodyFront)
    drawPath(shinFront, outlineFront, style = Stroke(1.8f, join = StrokeJoin.Round))
    drawShoe(points.ankleL, s, back = false)

    // Target muscles (torso + legs)
    drawMuscleHighlights(points, s, lit, layerArms = false)

    // Foreground arm
    val upperFront = capsulePath(points.shoulder, points.elbowL, 7.4f * s, 5.6f * s)
    val foreFront = capsulePath(points.elbowL, points.handL, 5.4f * s, 3.8f * s)
    drawPath(upperFront, bodyFront)
    drawPath(upperFront, outlineFront, style = Stroke(1.8f, join = StrokeJoin.Round))
    drawPath(foreFront, bodyFront)
    drawPath(foreFront, outlineFront, style = Stroke(1.8f, join = StrokeJoin.Round))
    drawCircle(Color(0xFF53687E), 4.2f * s, points.handL.o())

    // Target muscles (shoulders + arms)
    drawMuscleHighlights(points, s, lit, layerArms = true)

    // Directional dashed motion arc
    val trackA = motionTrackPoint(startPose, startPts)
    val trackB = motionTrackPoint(endPose, endPts)
    val trackDist = hypot((trackB.x - trackA.x).toDouble(), (trackB.y - trackA.y).toDouble()).toFloat()
    if (trackDist > 18f) {
        val midX = (trackA.x + trackB.x) / 2f + (trackB.y - trackA.y) * 0.14f
        val midY = (trackA.y + trackB.y) / 2f - (trackB.x - trackA.x) * 0.14f
        val arc = Path().apply {
            moveTo(trackA.x, trackA.y)
            quadraticTo(midX, midY, trackB.x, trackB.y)
        }
        drawPath(
            arc,
            ShiftColors.Cyan.copy(alpha = 0.78f),
            style = Stroke(
                width = 2.6f,
                cap = StrokeCap.Round,
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f)),
            ),
        )
        // Arrowhead at trackB aligned with tangent from (midX, midY) -> trackB
        val angle = atan2((trackB.y - midY).toDouble(), (trackB.x - midX).toDouble())
        val tipLen = 10f
        val spread = 0.45
        val arrow = Path().apply {
            moveTo(trackB.x, trackB.y)
            lineTo(trackB.x - tipLen * cos(angle - spread).toFloat(), trackB.y - tipLen * sin(angle - spread).toFloat())
            lineTo(trackB.x - tipLen * cos(angle + spread).toFloat(), trackB.y - tipLen * sin(angle + spread).toFloat())
            close()
        }
        drawPath(arrow, ShiftColors.Cyan.copy(alpha = 0.9f))
    }

    drawEquipmentFront(pose, startPose, points, frame)
}

private fun DrawScope.drawShoe(at: Pt, s: Float, back: Boolean) {
    val w = 17f * s
    val h = 6.5f * s
    val path = Path().apply {
        moveTo(at.x - 4f * s, at.y - 1.5f * s)
        lineTo(at.x + w * 0.72f, at.y - 0.5f * s)
        quadraticTo(at.x + w, at.y + h * 0.4f, at.x + w * 0.92f, at.y + h)
        lineTo(at.x - 5f * s, at.y + h)
        quadraticTo(at.x - 6.5f * s, at.y + h * 0.4f, at.x - 4f * s, at.y - 1.5f * s)
        close()
    }
    drawPath(path, if (back) Color(0xFF19222D) else Color(0xFF222E3D))
    drawPath(path, if (back) Color(0xFF111820) else Color(0xFF6C849D), style = Stroke(1.4f))
}

private fun DrawScope.drawMuscleHighlights(
    points: FigurePoints,
    s: Float,
    lit: Set<String>,
    layerArms: Boolean,
) {
    val paths = mutableListOf<Path>()
    if (!layerArms) {
        if ("chest" in lit) paths += muscleBellyPath(points.hip, points.shoulder, 1f, 0.56f, 0.92f, 5.2f * s, 8.5f * s)
        if ("core" in lit) paths += muscleBellyPath(points.hip, points.shoulder, 1f, 0.14f, 0.54f, 4.2f * s, 5.8f * s)
        if ("lats" in lit) paths += muscleBellyPath(points.hip, points.shoulder, -1f, 0.34f, 0.84f, 4.5f * s, 8.2f * s)
        if ("upper-back" in lit) paths += muscleBellyPath(points.hip, points.shoulder, -1f, 0.62f, 0.96f, 5.0f * s, 8.0f * s)
        if ("glutes" in lit) paths += muscleBellyPath(points.hip, points.shoulder, -1f, -0.05f, 0.25f, 5.2f * s, 9.8f * s)
        if ("quads" in lit) paths += muscleBellyPath(points.hip, points.kneeL, -1f, 0.16f, 0.88f, 3.2f * s, 7.6f * s)
        if ("hamstrings" in lit) paths += muscleBellyPath(points.hip, points.kneeL, 1f, 0.16f, 0.86f, 3.2f * s, 7.2f * s)
        if ("adductors" in lit || "abductors" in lit) {
            paths += muscleBellyPath(points.hip, points.kneeL, -1f, 0.08f, 0.62f, 1.0f * s, 6.2f * s)
            paths += muscleBellyPath(points.hip, points.kneeL, 1f, 0.08f, 0.62f, 1.0f * s, 5.4f * s)
        }
        if ("calves" in lit) paths += muscleBellyPath(points.kneeL, points.ankleL, 1f, 0.14f, 0.72f, 2.2f * s, 6.0f * s)
    } else {
        if ("biceps" in lit) paths += muscleBellyPath(points.shoulder, points.elbowL, -1f, 0.18f, 0.84f, 2.0f * s, 5.2f * s)
        if ("triceps" in lit) paths += muscleBellyPath(points.shoulder, points.elbowL, 1f, 0.18f, 0.84f, 2.0f * s, 5.2f * s)
    }

    val muscleBrush = Brush.linearGradient(listOf(Color(0xFF5CE6FF), Color(0xFF00B8E6)))
    val haloColor = ShiftColors.Cyan.copy(alpha = 0.30f)

    paths.forEach { p ->
        drawPath(p, haloColor, style = Stroke(width = 8f * s, join = StrokeJoin.Round))
        drawPath(p, muscleBrush, alpha = 0.94f)
    }
    if (layerArms && "shoulders" in lit) {
        drawCircle(haloColor, 13.5f * s, points.shoulder.o())
        drawCircle(muscleBrush, 9.0f * s, points.shoulder.o(), alpha = 0.94f)
    }
}

private fun DrawScope.drawEquipmentBehind(
    pose: PoseSpec,
    points: FigurePoints,
    startPts: FigurePoints,
    frame: FrameBox,
    rearBench: Boolean,
) {
    val s = frame.scale
    val gear = pose.gear
    val padFill = Color(0xFF253344)
    val padStroke = Color(0xFF475C74)
    val legStroke = Color(0xFF364657)

    if (rearBench) {
        val bx = startPts.ankleR.x - 16f * s
        val by = startPts.ankleR.y + 5f * s
        drawRoundRect(padFill, Offset(bx, by), Size(44f * s, 9f * s), CornerRadius(4f * s, 4f * s))
        drawRoundRect(padStroke, Offset(bx, by), Size(44f * s, 9f * s), CornerRadius(4f * s, 4f * s), style = Stroke(1.6f))
        drawLine(legStroke, Offset(bx + 8f * s, by + 9f * s), Offset(bx + 8f * s, frame.floorY), 4f * s, StrokeCap.Round)
        drawLine(legStroke, Offset(bx + 36f * s, by + 9f * s), Offset(bx + 36f * s, frame.floorY), 4f * s, StrokeCap.Round)
        return
    }

    if (gear.type != "machine" && pose.torso <= -42f) {
        // Gym floor mat for supine floor exercises (glute bridge, hamstring walkout)
        if (pose.plant == "feet" && pose.torso <= -85f) {
            val left = min(startPts.head.x, points.head.x) - 18f * s
            val right = max(startPts.ankleL.x, points.ankleL.x) + 24f * s
            val w = max(80f, right - left)
            drawRoundRect(Color(0xFF223142), Offset(left, frame.floorY - 6f * s), Size(w, 6f * s), CornerRadius(3f * s, 3f * s))
            drawRoundRect(Color(0xFF3B5169), Offset(left, frame.floorY - 6f * s), Size(w, 6f * s), CornerRadius(3f * s, 3f * s), style = Stroke(1.4f))
            return
        }
        // Flat bench (bench press)
        if (pose.torso <= -80f) {
            val left = min(points.head.x, points.hip.x) - 14f * s
            val right = max(points.head.x, points.hip.x) + 18f * s
            val padY = max(points.hip.y, points.shoulder.y) + 10f * s
            val w = max(60f, right - left)
            drawRoundRect(padFill, Offset(left, padY), Size(w, 11f * s), CornerRadius(5f * s, 5f * s))
            drawRoundRect(padStroke, Offset(left, padY), Size(w, 11f * s), CornerRadius(5f * s, 5f * s), style = Stroke(1.6f))
            drawLine(legStroke, Offset(left + 14f * s, padY + 11f * s), Offset(left + 14f * s, frame.floorY), 5f * s)
            drawLine(legStroke, Offset(left + w - 14f * s, padY + 11f * s), Offset(left + w - 14f * s, frame.floorY), 5f * s)
            return
        }
        // Incline bench (~30°)
        val seatY = points.hip.y + 11f * s
        drawLine(padFill, Offset(points.shoulder.x - 10f * s, points.shoulder.y + 8f * s), Offset(points.hip.x - 2f * s, seatY), 12f * s, StrokeCap.Round)
        drawRoundRect(padFill, Offset(points.hip.x - 6f * s, seatY - 4f * s), Size(34f * s, 9f * s), CornerRadius(4f * s, 4f * s))
        drawLine(legStroke, Offset(points.hip.x + 8f * s, seatY + 5f * s), Offset(points.hip.x + 8f * s, frame.floorY), 5f * s)
        drawLine(legStroke, Offset(points.shoulder.x - 4f * s, points.shoulder.y + 14f * s), Offset(points.shoulder.x - 4f * s, frame.floorY), 4.5f * s)
        return
    }

    if (gear.type != "machine" && pose.plant == "fixed" && pose.torso > -42f) {
        val seatY = points.hip.y + 11f * s
        drawRoundRect(padFill, Offset(points.hip.x - 22f * s, seatY), Size(52f * s, 10f * s), CornerRadius(4.5f * s, 4.5f * s))
        drawRoundRect(padStroke, Offset(points.hip.x - 22f * s, seatY), Size(52f * s, 10f * s), CornerRadius(4.5f * s, 4.5f * s), style = Stroke(1.6f))
        drawLine(legStroke, Offset(points.hip.x, seatY + 10f * s), Offset(points.hip.x, frame.floorY), 5f * s)
        if (gear.type == "dumbbell") {
            val backH = max(40f * s, seatY - points.shoulder.y + 10f * s)
            drawRoundRect(padFill, Offset(points.shoulder.x - 19f * s, points.shoulder.y - 6f * s), Size(11f * s, backH), CornerRadius(5f * s, 5f * s))
            drawRoundRect(padStroke, Offset(points.shoulder.x - 19f * s, points.shoulder.y - 6f * s), Size(11f * s, backH), CornerRadius(5f * s, 5f * s), style = Stroke(1.6f))
        }
        return
    }

    if (gear.type == "machine") {
        when (gear.pad) {
            "legpress" -> {
                val plate = Offset(points.ankleL.x + 12f * s, points.ankleL.y - 2f * s)
                drawLine(Color(0xFF2C3B4C), Offset(points.hip.x - 24f * s, frame.floorY), Offset(plate.x + 18f * s, plate.y - 24f * s), 5f * s, StrokeCap.Round)
                drawLine(padFill, Offset(points.shoulder.x - 10f * s, points.shoulder.y + 8f * s), Offset(points.hip.x - 8f * s, points.hip.y + 10f * s), 14f * s, StrokeCap.Round)
                drawRoundRect(padFill, Offset(points.hip.x - 12f * s, points.hip.y + 6f * s), Size(32f * s, 10f * s), CornerRadius(4f * s, 4f * s))
                rotate(-32f, pivot = plate) {
                    drawRoundRect(Color(0xFF2B3A4B), Offset(plate.x - 8f * s, plate.y - 34f * s), Size(14f * s, 68f * s), CornerRadius(5f * s, 5f * s))
                    drawRoundRect(Color(0xFF5A7490), Offset(plate.x - 8f * s, plate.y - 34f * s), Size(14f * s, 68f * s), CornerRadius(5f * s, 5f * s), style = Stroke(1.8f))
                }
            }
            "ghd", "reverse-hyper" -> {
                val padY = points.hip.y + 2f * s
                drawRoundRect(padFill, Offset(points.hip.x - 36f * s, padY - 8f * s), Size(72f * s, 16f * s), CornerRadius(7f * s, 7f * s))
                drawRoundRect(padStroke, Offset(points.hip.x - 36f * s, padY - 8f * s), Size(72f * s, 16f * s), CornerRadius(7f * s, 7f * s), style = Stroke(1.6f))
                drawLine(legStroke, Offset(points.hip.x - 22f * s, padY + 8f * s), Offset(points.hip.x - 26f * s, frame.floorY), 5f * s)
                drawLine(legStroke, Offset(points.hip.x + 22f * s, padY + 8f * s), Offset(points.hip.x + 26f * s, frame.floorY), 5f * s)
            }
            else -> {
                val seatY = points.hip.y + 10f * s
                val backH = max(44f * s, seatY - points.shoulder.y + 12f * s)
                drawRoundRect(padFill, Offset(points.hip.x - 24f * s, seatY), Size(54f * s, 11f * s), CornerRadius(5f * s, 5f * s))
                drawRoundRect(padFill, Offset(points.shoulder.x - 20f * s, points.shoulder.y - 6f * s), Size(12f * s, backH), CornerRadius(5f * s, 5f * s))
                drawLine(legStroke, Offset(points.hip.x, seatY + 11f * s), Offset(points.hip.x, frame.floorY), 5f * s)
                drawCircle(Color(0xFF2D3E52), 7f * s, Offset(points.kneeL.x - 6f * s, points.kneeL.y))
                drawCircle(Color(0xFF627B97), 7f * s, Offset(points.kneeL.x - 6f * s, points.kneeL.y), style = Stroke(1.8f))
            }
        }
    }
}

private fun DrawScope.drawEquipmentFront(
    pose: PoseSpec,
    startPose: PoseSpec,
    points: FigurePoints,
    frame: FrameBox,
) {
    val s = frame.scale
    val gear = pose.gear
    when (gear.type) {
        "barbell" -> {
            val hand = points.handL.o()
            drawCircle(Color(0xFF141C26), 16f * s, hand)
            drawCircle(Color(0xFF9DB4CC), 16f * s, hand, style = Stroke(3.2f * s))
            drawCircle(Color(0xFF475D75), 9f * s, hand, style = Stroke(1.4f * s))
            drawCircle(Color(0xFFC8D8E8), 4f * s, hand)
        }
        "dumbbell" -> {
            drawDumbbell(points.handR, s, back = true)
            drawDumbbell(points.handL, s, back = false)
        }
        "cable" -> {
            val onRight = cableOnRight(startPose)
            val colX = if (onRight) size.width - 28f else 28f
            val topY = size.height * 0.16f
            val anchorY = when (gear.anchor) {
                "high" -> topY + 12f
                "mid" -> (topY + frame.floorY) / 2f
                else -> frame.floorY - 24f
            }
            val pulleyX = if (onRight) colX - 12f else colX + 12f
            val cableStartX = if (onRight) colX - 16f else colX + 16f
            val hand = if (onRight) {
                if (points.handL.x >= points.handR.x) points.handL else points.handR
            } else {
                if (points.handL.x <= points.handR.x) points.handL else points.handR
            }
            val towerH = max(40f, frame.floorY - topY)
            drawRoundRect(Color(0xFF1E2A37), Offset(colX - 9f, topY), Size(18f, towerH), CornerRadius(5f, 5f))
            drawRoundRect(Color(0xFF3C4F63), Offset(colX - 9f, topY), Size(18f, towerH), CornerRadius(5f, 5f), style = Stroke(1.6f))
            listOf(0.42f, 0.50f, 0.58f, 0.66f, 0.74f).forEach { ratio ->
                val y = topY + towerH * ratio
                drawLine(Color(0xFF4E657D), Offset(colX - 6f, y), Offset(colX + 6f, y), 2.5f)
            }
            drawCircle(Color(0xFF273647), 6.5f, Offset(pulleyX, anchorY))
            drawCircle(Color(0xFF9DB4CC), 6.5f, Offset(pulleyX, anchorY), style = Stroke(2f))
            drawLine(
                Color(0xFF9DB4CC),
                Offset(cableStartX, anchorY),
                hand.o(),
                2.4f,
                StrokeCap.Round,
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 5f)),
            )
            drawCircle(Color(0xFFCBD5E1), 4.5f * s, hand.o())
        }
        "belt" -> {
            drawOval(
                color = Color(0xFF9DB4CC),
                topLeft = Offset(points.hip.x - 18f * s, points.hip.y - 3.5f * s),
                size = Size(36f * s, 15f * s),
                style = Stroke(3.2f * s),
            )
            drawLine(
                Color(0xFF6B849F),
                Offset(points.hip.x, points.hip.y + 11f * s),
                Offset(points.hip.x, frame.floorY - 12f * s),
                2.2f * s,
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(7f, 5f)),
            )
            drawRoundRect(
                Color(0xFF22303F),
                Offset(points.hip.x - 14f * s, frame.floorY - 14f * s),
                Size(28f * s, 12f * s),
                CornerRadius(3f * s, 3f * s),
            )
        }
        "pullup" -> {
            val barY = min(points.handL.y, points.handR.y) - 4f * s
            drawLine(Color(0xFF9DB4CC), Offset(points.handL.x - 56f * s, barY), Offset(points.handL.x + 56f * s, barY), 5f * s, StrokeCap.Round)
            drawLine(Color(0xFF546B84), Offset(points.handL.x - 48f * s, barY), Offset(points.handL.x - 48f * s, max(10f, barY - 22f * s)), 3.5f * s)
            drawLine(Color(0xFF546B84), Offset(points.handL.x + 48f * s, barY), Offset(points.handL.x + 48f * s, max(10f, barY - 22f * s)), 3.5f * s)
        }
    }
}

private fun DrawScope.drawDumbbell(at: Pt, s: Float, back: Boolean) {
    val alpha = if (back) 0.72f else 1f
    val plateFill = if (back) Color(0xFF4C6178) else Color(0xFF9DB4CC)
    val plateStroke = if (back) Color(0xFF263342) else Color(0xFFDCE7F2)
    drawLine(
        Color(0xFFCBD5E1).copy(alpha = alpha),
        Offset(at.x - 11f * s, at.y),
        Offset(at.x + 11f * s, at.y),
        3.2f * s,
        StrokeCap.Round,
    )
    drawRoundRect(plateFill.copy(alpha = alpha), Offset(at.x - 16.5f * s, at.y - 7f * s), Size(6.5f * s, 14f * s), CornerRadius(2f * s, 2f * s))
    drawRoundRect(plateStroke.copy(alpha = alpha), Offset(at.x - 16.5f * s, at.y - 7f * s), Size(6.5f * s, 14f * s), CornerRadius(2f * s, 2f * s), style = Stroke(1.2f))
    drawRoundRect(plateFill.copy(alpha = alpha), Offset(at.x + 10f * s, at.y - 7f * s), Size(6.5f * s, 14f * s), CornerRadius(2f * s, 2f * s))
    drawRoundRect(plateStroke.copy(alpha = alpha), Offset(at.x + 10f * s, at.y - 7f * s), Size(6.5f * s, 14f * s), CornerRadius(2f * s, 2f * s), style = Stroke(1.2f))
}
