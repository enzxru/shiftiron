package com.shiftiron.app

import android.content.Context
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.material.Text
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import org.json.JSONArray
import org.json.JSONObject

private data class WatchGearSpec(val type: String, val anchor: String? = null, val pad: String? = null)

private data class WatchPoseSpec(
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
    val gear: WatchGearSpec,
)

private data class WatchDiagramSpec(
    val id: String,
    val start: WatchPoseSpec,
    val end: WatchPoseSpec,
)

private object WatchDiagramCatalog {
    private var cache: Map<String, WatchDiagramSpec>? = null

    fun get(context: Context, id: String): WatchDiagramSpec {
        val map = load(context)
        return map[id] ?: map["generic"] ?: fallback()
    }

    private fun load(context: Context): Map<String, WatchDiagramSpec> {
        cache?.let { return it }
        val parsed = runCatching {
            val text = context.assets.open("diagrams.json").bufferedReader().use { it.readText() }
            val array = JSONArray(text)
            List(array.length()) { index ->
                val obj = array.getJSONObject(index)
                WatchDiagramSpec(
                    id = obj.getString("id"),
                    start = parsePose(obj.getJSONObject("start")),
                    end = parsePose(obj.getJSONObject("end")),
                )
            }.associateBy { it.id }
        }.getOrDefault(mapOf("generic" to fallback()))
        cache = parsed
        return parsed
    }

    private fun parsePose(obj: JSONObject): WatchPoseSpec {
        val gear = obj.getJSONObject("gear")
        return WatchPoseSpec(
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
            muscles = obj.optJSONArray("muscles")?.let { arr ->
                List(arr.length()) { arr.optString(it) }
            } ?: emptyList(),
            gear = WatchGearSpec(
                type = gear.optString("type", "dumbbell"),
                anchor = gear.optString("anchor").takeIf { it.isNotBlank() },
                pad = gear.optString("pad").takeIf { it.isNotBlank() },
            ),
        )
    }

    private fun fallback(): WatchDiagramSpec {
        val gear = WatchGearSpec("dumbbell")
        val start = WatchPoseSpec(0f, 6f, 8f, 4f, 6f, 12f, 8f, 12f, 8f, null, null, "feet", listOf("core"), gear)
        val end = start.copy(torso = 10f, thighL = 52f, kneeL = 70f, thighR = 46f, kneeR = 64f, muscles = listOf("core", "quads"))
        return WatchDiagramSpec("generic", start, end)
    }
}

private fun JSONObject.num(key: String, default: Float = 0f): Float {
    if (!has(key) || isNull(key)) return default
    val value = optDouble(key, default.toDouble())
    return if (value.isNaN()) default else value.toFloat()
}

private fun JSONObject.numOrNull(key: String): Float? {
    if (!has(key) || isNull(key)) return null
    val value = optDouble(key)
    return if (value.isNaN()) null else value.toFloat()
}

private const val W_HEAD_R = 11.5f
private const val W_TORSO = 52f
private const val W_THIGH = 42f
private const val W_SHIN = 42f
private const val W_UPPER_ARM = 32f
private const val W_FOREARM = 30f
private const val W_FLOOR_Y = 186f

private data class WatchPt(val x: Float, val y: Float)

private data class WatchJoints(
    val hip: WatchPt,
    val shoulder: WatchPt,
    val head: WatchPt,
    val kneeL: WatchPt,
    val footL: WatchPt,
    val kneeR: WatchPt,
    val footR: WatchPt,
    val elbowL: WatchPt,
    val handL: WatchPt,
    val elbowR: WatchPt,
    val handR: WatchPt,
)

private data class WatchBounds(val minX: Float, val maxX: Float, val minY: Float, val maxY: Float)

private fun wRad(deg: Float): Float = (deg * PI / 180.0).toFloat()
private fun wLerp(a: Float, b: Float, t: Float): Float = a + (b - a) * t
private fun wSeg(o: WatchPt, len: Float, rad: Float): WatchPt = WatchPt(o.x + sin(rad) * len, o.y - cos(rad) * len)
private fun wDown(o: WatchPt, len: Float, rad: Float): WatchPt = WatchPt(o.x + sin(rad) * len, o.y + cos(rad) * len)

private fun solveWatchPose(spec: WatchPoseSpec, fixedBarY: Float? = null): WatchJoints {
    val rawHip = WatchPt(spec.hipX ?: 110f, spec.hipY ?: 98f)
    val shoulder = wSeg(rawHip, W_TORSO, wRad(spec.torso))
    val head = wSeg(shoulder, 18f, wRad(spec.torso - 5f))
    val kneeL = wDown(rawHip, W_THIGH, wRad(spec.thighL))
    val footL = wDown(kneeL, W_SHIN, wRad(spec.thighL - spec.kneeL))
    val kneeR = wDown(rawHip, W_THIGH, wRad(spec.thighR))
    val footR = wDown(kneeR, W_SHIN, wRad(spec.thighR - spec.kneeR))
    val elbowL = wDown(shoulder, W_UPPER_ARM, wRad(spec.armL))
    val handL = wDown(elbowL, W_FOREARM, wRad(spec.armL + spec.elbowL))
    val elbowR = wDown(shoulder, W_UPPER_ARM, wRad(spec.armR))
    val handR = wDown(elbowR, W_FOREARM, wRad(spec.armR + spec.elbowR))

    val shiftY = when {
        fixedBarY != null && spec.gear.type == "pullup-bar" -> fixedBarY - min(handL.y, handR.y)
        spec.plant == "feet" -> W_FLOOR_Y - max(footL.y, footR.y)
        spec.plant == "floor" -> {
            val lowest = listOf(footL.y, footR.y, rawHip.y + 8f, shoulder.y + 10f).max()
            W_FLOOR_Y - lowest
        }
        else -> 0f
    }

    fun shift(p: WatchPt) = WatchPt(p.x, p.y + shiftY)
    return WatchJoints(
        hip = shift(rawHip),
        shoulder = shift(shoulder),
        head = shift(head),
        kneeL = shift(kneeL),
        footL = shift(footL),
        kneeR = shift(kneeR),
        footR = shift(footR),
        elbowL = shift(elbowL),
        handL = shift(handL),
        elbowR = shift(elbowR),
        handR = shift(handR),
    )
}

private fun blendWatchSpec(a: WatchPoseSpec, b: WatchPoseSpec, t: Float): WatchPoseSpec = WatchPoseSpec(
    torso = wLerp(a.torso, b.torso, t),
    thighL = wLerp(a.thighL, b.thighL, t),
    kneeL = wLerp(a.kneeL, b.kneeL, t),
    thighR = wLerp(a.thighR, b.thighR, t),
    kneeR = wLerp(a.kneeR, b.kneeR, t),
    armL = wLerp(a.armL, b.armL, t),
    elbowL = wLerp(a.elbowL, b.elbowL, t),
    armR = wLerp(a.armR, b.armR, t),
    elbowR = wLerp(a.elbowR, b.elbowR, t),
    hipX = wLerp(a.hipX ?: 110f, b.hipX ?: 110f, t),
    hipY = wLerp(a.hipY ?: 98f, b.hipY ?: 98f, t),
    plant = a.plant,
    muscles = (a.muscles + b.muscles).distinct(),
    gear = a.gear,
)

private fun watchBounds(vararg list: WatchJoints, gear: WatchGearSpec): WatchBounds {
    val xs = mutableListOf<Float>()
    val ys = mutableListOf<Float>()
    list.forEach { j ->
        listOf(j.hip, j.shoulder, j.head, j.kneeL, j.footL, j.kneeR, j.footR, j.elbowL, j.handL, j.elbowR, j.handR).forEach {
            xs.add(it.x); ys.add(it.y)
        }
    }
    if (gear.type == "pullup-bar") ys.add(list.minOf { min(it.handL.y, it.handR.y) } - 12f)
    if (gear.type != "pullup-bar") ys.add(W_FLOOR_Y + 4f)
    return WatchBounds(
        minX = (xs.minOrNull() ?: 60f) - 24f,
        maxX = (xs.maxOrNull() ?: 160f) + 24f,
        minY = (ys.minOrNull() ?: 20f) - 20f,
        maxY = (ys.maxOrNull() ?: 190f) + 12f,
    )
}

@Composable
fun WatchPoseDiagram(
    diagramId: String,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val spec = remember(diagramId) { WatchDiagramCatalog.get(context, diagramId) }
    var playing by remember(diagramId) { mutableStateOf(true) }
    var phase by remember(diagramId) { mutableFloatStateOf(0f) }

    LaunchedEffect(diagramId, playing) {
        if (!playing) return@LaunchedEffect
        var startNs = 0L
        while (true) {
            withFrameNanos { now ->
                if (startNs == 0L) startNs = now
                val elapsed = (now - startNs) / 1_000_000_000f
                phase = (0.5f - 0.5f * cos(elapsed * (2f * PI.toFloat() / 3.0f))).coerceIn(0f, 1f)
            }
        }
    }

    val pullupBarY = remember(spec) {
        if (spec.start.gear.type == "pullup-bar") {
            val s = solveWatchPose(spec.start)
            min(s.handL.y, s.handR.y)
        } else {
            null
        }
    }
    val startJoints = remember(spec, pullupBarY) { solveWatchPose(spec.start, pullupBarY) }
    val endJoints = remember(spec, pullupBarY) { solveWatchPose(spec.end, pullupBarY) }
    val bounds = remember(startJoints, endJoints, spec) { watchBounds(startJoints, endJoints, gear = spec.start.gear) }
    val cableOnRight = spec.start.armL >= 0f

    val blended = remember(spec, phase) { blendWatchSpec(spec.start, spec.end, phase) }
    val joints = remember(blended, pullupBarY) { solveWatchPose(blended, pullupBarY) }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(1.35f)
            .clip(RoundedCornerShape(16.dp))
            .background(Color(0xFF0A0D12))
            .border(1.dp, Color(0xFF232C3B), RoundedCornerShape(16.dp))
            .clickable { playing = !playing },
    ) {
        Canvas(modifier = Modifier.matchParentSize()) {
            val padX = size.width * 0.08f
            val padY = size.height * 0.08f
            val bw = max(1f, bounds.maxX - bounds.minX)
            val bh = max(1f, bounds.maxY - bounds.minY)
            val scale = min((size.width - padX * 2f) / bw, (size.height - padY * 2f) / bh)
            val ox = (size.width - bw * scale) * 0.5f - bounds.minX * scale
            val oy = (size.height - bh * scale) * 0.5f - bounds.minY * scale

            fun px(p: WatchPt) = Offset(ox + p.x * scale, oy + p.y * scale)
            fun pxy(x: Float, y: Float) = Offset(ox + x * scale, oy + y * scale)

            // Subtle spotlight & floor
            drawRect(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0x1E00D4FF), Color.Transparent),
                    center = Offset(size.width * 0.5f, size.height * 0.45f),
                    radius = size.width * 0.65f,
                ),
            )
            if (blended.gear.type != "pullup-bar") {
                val fy = oy + W_FLOOR_Y * scale
                drawLine(
                    color = Color(0xFF2A3444),
                    start = Offset(size.width * 0.08f, fy),
                    end = Offset(size.width * 0.92f, fy),
                    strokeWidth = 1.5f * scale.coerceIn(0.6f, 1.5f),
                    cap = StrokeCap.Round,
                )
            }

            // Apparatus behind figure
            drawWatchApparatusBehind(
                gear = blended.gear,
                joints = joints,
                scale = scale,
                px = ::px,
                pxy = ::pxy,
                cableOnRight = cableOnRight,
                pullupBarY = pullupBarY,
            )

            // Back limbs (darker slate)
            val backLimb = Color(0xFF4F5E72)
            val frontLimb = Color(0xFFC2CFDE)
            val torsoFill = Color(0xFF9FB0C4)
            val muscles = blended.muscles.toSet()

            drawTaperedLimb(px(joints.hip), px(joints.kneeR), 7.4f * scale, 5.4f * scale, backLimb)
            drawTaperedLimb(px(joints.kneeR), px(joints.footR), 5.2f * scale, 3.6f * scale, backLimb)
            drawTaperedLimb(px(joints.shoulder), px(joints.elbowR), 5.4f * scale, 4.2f * scale, backLimb)
            drawTaperedLimb(px(joints.elbowR), px(joints.handR), 4.0f * scale, 3.0f * scale, backLimb)

            // Torso
            drawTaperedLimb(px(joints.hip), px(joints.shoulder), 9.2f * scale, 11.4f * scale, torsoFill)

            // Head
            val headPos = px(joints.head)
            drawCircle(color = frontLimb, radius = W_HEAD_R * scale * 0.88f, center = headPos)

            // Front limbs
            drawTaperedLimb(px(joints.hip), px(joints.kneeL), 8.2f * scale, 5.8f * scale, frontLimb)
            drawTaperedLimb(px(joints.kneeL), px(joints.footL), 5.6f * scale, 3.8f * scale, frontLimb)
            drawTaperedLimb(px(joints.shoulder), px(joints.elbowL), 6.0f * scale, 4.6f * scale, frontLimb)
            drawTaperedLimb(px(joints.elbowL), px(joints.handL), 4.4f * scale, 3.3f * scale, frontLimb)

            // Glowing Cyan targeted muscles
            drawWatchMuscles(joints, muscles, scale, ::px)

            // Handheld gear in front
            drawWatchGearFront(blended.gear, joints, scale, ::px)
        }

        val label = when {
            !playing -> "PAUSED"
            phase < 0.48f -> "START"
            else -> "FINISH"
        }
        Text(
            text = label,
            color = if (playing) Color(0xFF00D4FF) else Color(0xFF93A1B2),
            fontSize = 9.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(6.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(Color(0xBB0E1116))
                .padding(horizontal = 5.dp, vertical = 2.dp),
        )
    }
}

private fun DrawScope.drawTaperedLimb(a: Offset, b: Offset, rA: Float, rB: Float, color: Color) {
    val dx = b.x - a.x
    val dy = b.y - a.y
    val dist = hypot(dx, dy)
    if (dist < 0.5f) {
        drawCircle(color = color, radius = max(rA, rB), center = a)
        return
    }
    val nx = -dy / dist
    val ny = dx / dist
    val path = Path().apply {
        moveTo(a.x + nx * rA, a.y + ny * rA)
        lineTo(b.x + nx * rB, b.y + ny * rB)
        lineTo(b.x - nx * rB, b.y - ny * rB)
        lineTo(a.x - nx * rA, a.y - ny * rA)
        close()
    }
    drawPath(path, color = color)
    drawCircle(color = color, radius = rA, center = a)
    drawCircle(color = color, radius = rB, center = b)
}

private fun DrawScope.drawMuscleGlow(a: Offset, b: Offset, radius: Float, sideOffset: Float = 0f) {
    val mx = (a.x + b.x) * 0.5f
    val my = (a.y + b.y) * 0.5f
    val dx = b.x - a.x
    val dy = b.y - a.y
    val dist = max(1f, hypot(dx, dy))
    val nx = -dy / dist
    val ny = dx / dist
    val cx = mx + nx * sideOffset
    val cy = my + ny * sideOffset
    val pA = Offset(wLerp(a.x, b.x, 0.2f) + nx * sideOffset, wLerp(a.y, b.y, 0.2f) + ny * sideOffset)
    val pB = Offset(wLerp(a.x, b.x, 0.8f) + nx * sideOffset, wLerp(a.y, b.y, 0.8f) + ny * sideOffset)
    drawLine(
        color = Color(0x5500D4FF),
        start = pA,
        end = pB,
        strokeWidth = radius * 2.4f,
        cap = StrokeCap.Round,
    )
    drawLine(
        color = Color(0xFF00D4FF),
        start = pA,
        end = pB,
        strokeWidth = radius * 1.15f,
        cap = StrokeCap.Round,
    )
    drawCircle(color = Color(0x6600D4FF), radius = radius * 0.9f, center = Offset(cx, cy))
}

private fun DrawScope.drawWatchMuscles(
    j: WatchJoints,
    muscles: Set<String>,
    scale: Float,
    px: (WatchPt) -> Offset,
) {
    val hip = px(j.hip)
    val shoulder = px(j.shoulder)
    val kneeL = px(j.kneeL)
    val footL = px(j.footL)
    val elbowL = px(j.elbowL)

    if ("quads" in muscles) drawMuscleGlow(hip, kneeL, 4.4f * scale, sideOffset = 2.2f * scale)
    if ("hamstrings" in muscles) drawMuscleGlow(hip, kneeL, 4.2f * scale, sideOffset = -2.4f * scale)
    if ("glutes" in muscles || "adductors" in muscles || "abductors" in muscles) {
        drawCircle(color = Color(0x5500D4FF), radius = 10.5f * scale, center = hip)
        drawCircle(color = Color(0xFF00D4FF), radius = 6.2f * scale, center = hip)
    }
    if ("calves" in muscles) drawMuscleGlow(kneeL, footL, 3.6f * scale, sideOffset = -2.0f * scale)
    if ("chest" in muscles) {
        val chest = Offset(wLerp(hip.x, shoulder.x, 0.72f), wLerp(hip.y, shoulder.y, 0.72f))
        drawCircle(color = Color(0x5500D4FF), radius = 9.5f * scale, center = chest)
        drawCircle(color = Color(0xFF00D4FF), radius = 5.4f * scale, center = chest)
    }
    if ("lats" in muscles || "upper-back" in muscles) {
        drawMuscleGlow(hip, shoulder, 4.6f * scale, sideOffset = -3.4f * scale)
    }
    if ("core" in muscles) {
        drawMuscleGlow(hip, shoulder, 4.2f * scale, sideOffset = 3.0f * scale)
    }
    if ("shoulders" in muscles) {
        drawCircle(color = Color(0x5500D4FF), radius = 8.4f * scale, center = shoulder)
        drawCircle(color = Color(0xFF00D4FF), radius = 4.6f * scale, center = shoulder)
    }
    if ("biceps" in muscles) drawMuscleGlow(shoulder, elbowL, 3.5f * scale, sideOffset = 1.8f * scale)
    if ("triceps" in muscles) drawMuscleGlow(shoulder, elbowL, 3.5f * scale, sideOffset = -1.8f * scale)
}

private fun DrawScope.drawWatchApparatusBehind(
    gear: WatchGearSpec,
    joints: WatchJoints,
    scale: Float,
    px: (WatchPt) -> Offset,
    pxy: (Float, Float) -> Offset,
    cableOnRight: Boolean,
    pullupBarY: Float?,
) {
    val metal = Color(0xFF3E4B5E)
    val pad = Color(0xFF283344)
    val floorY = pxy(0f, W_FLOOR_Y).y

    when (gear.type) {
        "mat" -> {
            drawRoundRect(
                color = Color(0xFF223042),
                topLeft = Offset(size.width * 0.12f, floorY - 3.5f * scale),
                size = Size(size.width * 0.76f, 4.5f * scale),
                cornerRadius = CornerRadius(3f * scale, 3f * scale),
            )
        }
        "bench", "bench-flat", "bench-incline", "bench-seated" -> {
            val hip = px(joints.hip)
            val sh = px(joints.shoulder)
            val isFlat = gear.type == "bench-flat" || (gear.type == "bench" && abs(joints.hip.y - joints.shoulder.y) < 18f)
            if (isFlat) {
                val topY = max(hip.y, sh.y) + 6f * scale
                val left = min(hip.x, sh.x) - 14f * scale
                val right = max(hip.x, sh.x) + 14f * scale
                drawLine(pad, Offset(left, topY), Offset(right, topY), strokeWidth = 7f * scale, cap = StrokeCap.Round)
                drawLine(metal, Offset(left + 6f * scale, topY + 2f * scale), Offset(left + 6f * scale, floorY), strokeWidth = 3f * scale)
                drawLine(metal, Offset(right - 6f * scale, topY + 2f * scale), Offset(right - 6f * scale, floorY), strokeWidth = 3f * scale)
            } else {
                val seatY = hip.y + 7f * scale
                drawLine(pad, Offset(hip.x - 16f * scale, seatY), Offset(hip.x + 14f * scale, seatY), strokeWidth = 6.5f * scale, cap = StrokeCap.Round)
                drawLine(pad, Offset(hip.x - 8f * scale, seatY), Offset(sh.x - 10f * scale, sh.y + 2f * scale), strokeWidth = 6.5f * scale, cap = StrokeCap.Round)
                drawLine(metal, Offset(hip.x, seatY + 2f * scale), Offset(hip.x, floorY), strokeWidth = 3f * scale)
            }
        }
        "pullup-bar" -> {
            val by = pullupBarY?.let { pxy(0f, it).y } ?: (min(px(joints.handL).y, px(joints.handR).y))
            drawLine(metal, Offset(size.width * 0.14f, by), Offset(size.width * 0.86f, by), strokeWidth = 4.5f * scale, cap = StrokeCap.Round)
        }
        "cable" -> {
            val towerX = if (cableOnRight) size.width * 0.88f else size.width * 0.12f
            drawLine(metal, Offset(towerX, size.height * 0.12f), Offset(towerX, floorY), strokeWidth = 4f * scale, cap = StrokeCap.Round)
            val anchorY = when (gear.anchor) {
                "high" -> size.height * 0.16f
                "low" -> floorY - 12f * scale
                else -> (px(joints.shoulder).y + px(joints.hip).y) * 0.5f
            }
            val hand = px(joints.handL)
            drawLine(Color(0xFF7D93AE), Offset(towerX, anchorY), hand, strokeWidth = 1.6f * scale)
        }
        "machine-sled" -> {
            val foot = px(joints.footL)
            drawLine(pad, Offset(foot.x + 4f * scale, foot.y - 16f * scale), Offset(foot.x + 4f * scale, foot.y + 16f * scale), strokeWidth = 6f * scale, cap = StrokeCap.Round)
            val hip = px(joints.hip)
            val sh = px(joints.shoulder)
            drawLine(pad, Offset(hip.x - 10f * scale, hip.y + 8f * scale), Offset(sh.x - 10f * scale, sh.y + 6f * scale), strokeWidth = 6f * scale, cap = StrokeCap.Round)
        }
    }
}

private fun DrawScope.drawWatchGearFront(
    gear: WatchGearSpec,
    joints: WatchJoints,
    scale: Float,
    px: (WatchPt) -> Offset,
) {
    val steel = Color(0xFF64748B)
    val rim = Color(0xFF94A3B8)
    when (gear.type) {
        "barbell" -> {
            val hand = px(joints.handL)
            drawCircle(color = steel, radius = 9.5f * scale, center = hand)
            drawCircle(color = rim, radius = 9.5f * scale, center = hand, style = Stroke(width = 1.6f * scale))
            drawCircle(color = Color(0xFF0E1116), radius = 2.6f * scale, center = hand)
        }
        "dumbbell" -> {
            val hand = px(joints.handL)
            drawRoundRect(
                color = steel,
                topLeft = Offset(hand.x - 7f * scale, hand.y - 4.5f * scale),
                size = Size(14f * scale, 9f * scale),
                cornerRadius = CornerRadius(3f * scale, 3f * scale),
            )
            drawRoundRect(
                color = rim,
                topLeft = Offset(hand.x - 7f * scale, hand.y - 4.5f * scale),
                size = Size(14f * scale, 9f * scale),
                cornerRadius = CornerRadius(3f * scale, 3f * scale),
                style = Stroke(width = 1.2f * scale, join = StrokeJoin.Round),
            )
        }
    }
}
