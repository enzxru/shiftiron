package com.shiftiron.app.ui

import android.content.Context
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.Image
import com.shiftiron.app.model.MUSCLE_LABEL
import com.shiftiron.app.ui.theme.ShiftColors
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.abs
import kotlin.math.cos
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

private data class Figure(
    val hip: Pt,
    val shoulder: Pt,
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
    fun all() = listOf(hip, shoulder, head, kneeL, ankleL, kneeR, ankleR, elbowL, handL, elbowR, handR)
}

private fun polar(origin: Pt, deg: Float, len: Float): Pt {
    val rad = Math.toRadians(deg.toDouble())
    return Pt(origin.x + sin(rad).toFloat() * len, origin.y + cos(rad).toFloat() * len)
}

private fun buildFigure(pose: PoseSpec): Figure {
    val hip = Pt(pose.hipX ?: 140f, pose.hipY ?: 180f)
    val shoulder = polar(hip, 180f - pose.torso, 74f)
    val head = polar(shoulder, 180f - pose.torso, 26f)
    val kneeL = polar(hip, pose.thighL, 68f)
    val ankleL = polar(kneeL, pose.thighL - pose.kneeL, 64f)
    val kneeR = polar(hip, pose.thighR, 68f)
    val ankleR = polar(kneeR, pose.thighR - pose.kneeR, 64f)
    val elbowL = polar(shoulder, pose.armL, 44f)
    val handL = polar(elbowL, pose.armL + pose.elbowL, 40f)
    val elbowR = polar(shoulder, pose.armR, 44f)
    val handR = polar(elbowR, pose.armR + pose.elbowR, 40f)
    val figure = Figure(hip, shoulder, head, kneeL, ankleL, kneeR, ankleR, elbowL, handL, elbowR, handR)
    fit(figure, pose.plant)
    return figure
}

private fun shift(figure: Figure, dx: Float, dy: Float) {
    figure.all().forEach {
        it.x += dx
        it.y += dy
    }
}

private fun fit(figure: Figure, plant: String) {
    if (plant == "feet") shift(figure, 0f, 332f - max(figure.ankleL.y, figure.ankleR.y))
    fun bounds(): FloatArray {
        val points = figure.all()
        return floatArrayOf(
            points.minOf { it.x },
            points.maxOf { it.x },
            points.minOf { it.y },
            points.maxOf { it.y },
        )
    }
    var box = bounds()
    val pad = 28f
    val scale = min(
        1f,
        min((280f - pad * 2) / max(1f, box[1] - box[0]), (360f - pad) / max(1f, box[3] - box[2])),
    )
    if (scale < 0.999f) {
        val cx = (box[0] + box[1]) / 2f
        val cy = (box[2] + box[3]) / 2f
        figure.all().forEach {
            it.x = cx + (it.x - cx) * scale
            it.y = cy + (it.y - cy) * scale
        }
        if (plant == "feet") shift(figure, 0f, 332f - max(figure.ankleL.y, figure.ankleR.y))
    }
    box = bounds()
    var dx = 0f
    if (box[0] < pad) dx = pad - box[0]
    if (box[1] + dx > 280f - pad) dx = 280f - pad - box[1]
    var dy = 0f
    if (plant == "fixed") {
        if (box[2] < 20f) dy = 20f - box[2]
        if (box[3] + dy > 360f) dy = 360f - box[3]
    }
    shift(figure, dx, dy)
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

@Composable
fun PoseDiagram(
    start: PoseSpec,
    end: PoseSpec,
    muscles: List<String>,
    photo: ImageBitmap?,
    modifier: Modifier = Modifier,
) {
    val labels = muscles.map { MUSCLE_LABEL[it] ?: it }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(gearIcon(start.gear.type), contentDescription = start.gear.type, tint = Color.Unspecified, modifier = Modifier.size(22.dp))
            Text(
                if (labels.isEmpty()) "Working muscles" else labels.joinToString(" · "),
                color = ShiftColors.Steel,
            )
        }
        if (photo != null) {
            Image(
                bitmap = photo,
                contentDescription = "Custom demo photo",
                modifier = Modifier.fillMaxWidth().aspectRatio(1.4f),
                contentScale = ContentScale.Crop,
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FigureCanvas(start, muscles, "Start", Modifier.weight(1f))
            FigureCanvas(end, muscles, "Finish", Modifier.weight(1f))
        }
        Text(
            "Cyan marks ${labels.joinToString(" · ").ifBlank { "the working muscles" }}. The ring is the joint angle.",
            color = ShiftColors.Steel,
        )
    }
}

@Composable
private fun FigureCanvas(pose: PoseSpec, muscles: List<String>, caption: String, modifier: Modifier) {
    val figure = remember(pose) { buildFigure(pose) }
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Canvas(
            Modifier
                .fillMaxWidth()
                .aspectRatio(280f / 390f)
                .semantics { contentDescription = "$caption position" },
        ) {
            drawFigure(figure, pose, muscles)
        }
        Text(caption.uppercase(), color = ShiftColors.Steel)
    }
}

private fun DrawScope.drawFigure(figure: Figure, pose: PoseSpec, muscles: List<String>) {
    val sx = size.width / 280f
    val sy = size.height / 390f
    fun Pt.o() = Offset(x * sx, y * sy)
    drawRoundRect(Color(0xFF10151C), cornerRadius = androidx.compose.ui.geometry.CornerRadius(18f * sx, 18f * sy))
    drawLine(ShiftColors.Line, Offset(24f * sx, 348f * sy), Offset(256f * sx, 348f * sy), 2f * sx, StrokeCap.Round)
    drawGear(pose, figure, sx, sy, behind = true)
    val lit = (if (muscles.isEmpty()) pose.muscles else muscles).toSet()
    limb(figure.hip.o(), figure.kneeR.o(), false, 9f * sx)
    limb(figure.kneeR.o(), figure.ankleR.o(), false, 8f * sx)
    limb(
        figure.hip.o(),
        figure.shoulder.o(),
        lit.any { it == "lats" || it == "chest" || it == "core" || it == "upper-back" },
        12f * sx,
    )
    limb(
        figure.hip.o(),
        figure.kneeL.o(),
        lit.any { it == "quads" || it == "hamstrings" || it == "glutes" || it == "adductors" || it == "abductors" },
        11f * sx,
    )
    limb(figure.kneeL.o(), figure.ankleL.o(), lit.contains("calves"), 9f * sx)
    limb(
        figure.shoulder.o(),
        figure.elbowL.o(),
        lit.any { it == "shoulders" || it == "biceps" || it == "triceps" },
        8f * sx,
    )
    limb(figure.elbowL.o(), figure.handL.o(), lit.any { it == "biceps" || it == "triceps" }, 7f * sx)
    limb(figure.shoulder.o(), figure.elbowR.o(), false, 7f * sx)
    limb(figure.elbowR.o(), figure.handR.o(), false, 6f * sx)
    drawLine(Color(0xFFD5DEE8), figure.shoulder.o(), figure.head.o(), 6f * sx, StrokeCap.Round)
    drawCircle(Color(0xFF1B222C), 16f * sx, figure.head.o())
    drawCircle(Color(0xFFD5DEE8), 16f * sx, figure.head.o(), style = Stroke(3f * sx))
    val nose = polar(figure.head, 90f - pose.torso, 18f)
    drawLine(ShiftColors.Cyan, figure.head.o(), nose.o(), 3f * sx, StrokeCap.Round)
    drawLine(Color(0xFFD5DEE8), figure.ankleL.o(), Offset(figure.ankleL.x * sx + 16f * sx, figure.ankleL.y * sy + 4f * sy), 4f * sx, StrokeCap.Round)
    drawLine(Color(0xFFD5DEE8), figure.ankleR.o(), Offset(figure.ankleR.x * sx + 16f * sx, figure.ankleR.y * sy + 4f * sy), 4f * sx, StrokeCap.Round)
    listOf(figure.hip, figure.shoulder, figure.kneeL, figure.ankleL, figure.elbowL).forEach {
        drawCircle(Color(0xFFF4F7FB), 4.5f * sx, it.o())
    }
    val angle = arcValue(pose)
    val anchor = when (angle.third) {
        "knee" -> figure.kneeL
        "hip" -> figure.hip
        "elbow" -> figure.elbowL
        else -> figure.shoulder
    }
    drawCircle(ShiftColors.Cyan, 11f * sx, anchor.o(), style = Stroke(2f * sx))
    drawIntoCanvas { canvas ->
        val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.parseColor("#00D4FF")
            textSize = 14f * sx
        }
        canvas.nativeCanvas.drawText("${angle.first} ${angle.second}°", 16f * sx, 26f * sy, paint)
    }
    drawGear(pose, figure, sx, sy, behind = false)
}

private fun arcValue(pose: PoseSpec): Triple<String, Int, String> {
    return when (pose.arc) {
        "knee" -> Triple("knee", pose.kneeL.roundToInt(), "knee")
        "hip" -> Triple("hip", abs(pose.thighL - pose.torso).roundToInt(), "hip")
        "shoulder" -> Triple("shoulder", abs(pose.armL).roundToInt(), "shoulder")
        else -> Triple("elbow", pose.elbowL.roundToInt(), "elbow")
    }
}

private fun DrawScope.limb(a: Offset, b: Offset, hot: Boolean, width: Float) {
    if (hot) drawLine(ShiftColors.Cyan.copy(alpha = 0.45f), a, b, width + 8f, StrokeCap.Round)
    drawLine(if (hot) Color(0xFFE7EEF5) else Color(0xFF9AABBC), a, b, width, StrokeCap.Round)
}

private fun DrawScope.drawGear(pose: PoseSpec, figure: Figure, sx: Float, sy: Float, behind: Boolean) {
    val gear = pose.gear
    fun x(v: Float) = v * sx
    fun y(v: Float) = v * sy
    if (behind && gear.type == "machine") {
        when (gear.pad) {
            "legpress" -> {
                drawRoundRect(ShiftColors.Secondary, topLeft = Offset(x(36f), figure.hip.y * sy - 20f * sy), size = androidx.compose.ui.geometry.Size(x(70f), y(18f)), cornerRadius = androidx.compose.ui.geometry.CornerRadius(6f * sx, 6f * sy))
            }
            "ghd", "reverse-hyper" -> {
                drawRoundRect(ShiftColors.Secondary, topLeft = Offset(figure.hip.x * sx - 46f * sx, figure.hip.y * sy - 8f * sy), size = androidx.compose.ui.geometry.Size(x(92f), y(16f)), cornerRadius = androidx.compose.ui.geometry.CornerRadius(6f * sx, 6f * sy))
            }
            else -> {
                drawRoundRect(ShiftColors.Secondary, topLeft = Offset(figure.hip.x * sx - 70f * sx, figure.hip.y * sy + 6f * sy), size = androidx.compose.ui.geometry.Size(x(78f), y(16f)), cornerRadius = androidx.compose.ui.geometry.CornerRadius(6f * sx, 6f * sy))
                drawRoundRect(ShiftColors.Secondary, topLeft = Offset(figure.shoulder.x * sx - 18f * sx, figure.shoulder.y * sy - 10f * sy), size = androidx.compose.ui.geometry.Size(x(16f), y(70f)), cornerRadius = androidx.compose.ui.geometry.CornerRadius(6f * sx, 6f * sy))
            }
        }
        if (pose.torso <= -60f) {
            val left = min(figure.head.x, figure.hip.x) - 8f
            val width = abs(figure.hip.x - figure.head.x) + 36f
            val top = max(figure.hip.y, figure.shoulder.y) + 8f
            drawRoundRect(ShiftColors.Secondary, topLeft = Offset(left * sx, top * sy), size = androidx.compose.ui.geometry.Size(width * sx, 12f * sy), cornerRadius = androidx.compose.ui.geometry.CornerRadius(4f * sx, 4f * sy))
        }
        return
    }
    if (behind) return
    when (gear.type) {
        "barbell" -> {
            val hand = if (figure.handL.y < figure.handR.y) figure.handL else figure.handR
            val toward = if (hand.x > 150f) -1f else 1f
            val plate = Offset((hand.x + toward * 18f) * sx, hand.y * sy)
            drawLine(Color(0xFFC5D0DC), Offset(hand.x * sx, hand.y * sy), plate, 4f * sx, StrokeCap.Round)
            drawCircle(ShiftColors.Charcoal, 13f * sx, plate)
            drawCircle(ShiftColors.Steel, 13f * sx, plate, style = Stroke(4f * sx))
            drawCircle(ShiftColors.Steel, 4f * sx, plate)
        }
        "dumbbell" -> {
            listOf(figure.handL, figure.handR).forEach { hand ->
                drawLine(Color(0xFFC5D0DC), Offset(hand.x * sx - 12f * sx, hand.y * sy), Offset(hand.x * sx + 12f * sx, hand.y * sy), 3f * sx, StrokeCap.Round)
                drawRect(ShiftColors.Cyan, Offset(hand.x * sx - 18f * sx, hand.y * sy - 7f * sy), androidx.compose.ui.geometry.Size(7f * sx, 14f * sy))
                drawRect(ShiftColors.Cyan, Offset(hand.x * sx + 11f * sx, hand.y * sy - 7f * sy), androidx.compose.ui.geometry.Size(7f * sx, 14f * sy))
            }
        }
        "cable" -> {
            val anchor = when (gear.anchor) {
                "high" -> Offset(34f, 36f)
                "mid" -> Offset(34f, 150f)
                else -> Offset(34f, 300f)
            }
            val hand = if (figure.handL.x <= figure.handR.x) figure.handL else figure.handR
            drawRoundRect(ShiftColors.Secondary, Offset(18f * sx, 24f * sy), androidx.compose.ui.geometry.Size(16f * sx, 300f * sy), androidx.compose.ui.geometry.CornerRadius(4f * sx, 4f * sy))
            drawCircle(ShiftColors.Steel, 5f * sx, Offset(anchor.x * sx, anchor.y * sy))
            drawLine(ShiftColors.Cyan, Offset(anchor.x * sx, anchor.y * sy), Offset(hand.x * sx, hand.y * sy), 2f * sx, StrokeCap.Round, pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(4f * sx, 3f * sx)))
        }
        "belt" -> {
            drawOval(
                color = ShiftColors.Cyan,
                topLeft = Offset(figure.hip.x * sx - 22f * sx, figure.hip.y * sy + 8f * sy - 10f * sy),
                size = androidx.compose.ui.geometry.Size(44f * sx, 20f * sy),
                style = Stroke(3f * sx),
            )
        }
        "pullup" -> {
            val bar = min(figure.handL.y, figure.handR.y) - 10f
            drawLine(ShiftColors.Steel, Offset(70f * sx, bar * sy), Offset(210f * sx, bar * sy), 6f * sx, StrokeCap.Round)
            drawLine(ShiftColors.Steel, Offset(78f * sx, bar * sy), Offset(78f * sx, (bar - 28f) * sy), 4f * sx, StrokeCap.Round)
            drawLine(ShiftColors.Steel, Offset(202f * sx, bar * sy), Offset(202f * sx, (bar - 28f) * sy), 4f * sx, StrokeCap.Round)
        }
    }
}
