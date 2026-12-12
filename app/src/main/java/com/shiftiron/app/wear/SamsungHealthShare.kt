package com.shiftiron.app.wear

import android.content.Context
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.ExerciseSessionRecord
import androidx.health.connect.client.records.HeartRateRecord
import androidx.health.connect.client.records.TotalCaloriesBurnedRecord
import androidx.health.connect.client.records.metadata.DataOrigin
import androidx.health.connect.client.records.metadata.Metadata
import androidx.health.connect.client.request.ReadRecordsRequest
import androidx.health.connect.client.time.TimeRangeFilter
import com.shiftiron.app.domain.trimNumber
import com.shiftiron.app.model.Session
import kotlin.math.roundToInt

data class HealthBits(
    val written: Boolean = false,
    val heartRateMin: Int? = null,
    val heartRateMax: Int? = null,
    val heartRateAvg: Int? = null,
    val caloriesKcal: Double? = null,
)

/**
 * Samsung Health shares exercise and heart rate with other apps through Health Connect,
 * in both directions. This writes the logged session and reads back only the heart rate
 * and calories Samsung Health already stored. Missing numbers stay null.
 */
object SamsungHealthShare {
    private val origins = setOf(
        DataOrigin("com.sec.android.app.shealth"),
        DataOrigin("com.samsung.android.wear.shealth"),
    )

    private const val PREFS = "shiftiron_wear"
    private const val PROMPTED = "health_prompted"

    fun permissions(): Set<String> = setOf(
        HealthPermission.getWritePermission(ExerciseSessionRecord::class),
        HealthPermission.getReadPermission(ExerciseSessionRecord::class),
        HealthPermission.getReadPermission(HeartRateRecord::class),
        HealthPermission.getReadPermission(TotalCaloriesBurnedRecord::class),
    )

    suspend fun missing(context: Context): Set<String> {
        val client = clientOrNull(context) ?: return emptySet()
        return runCatching {
            val granted = client.permissionController.getGrantedPermissions()
            permissions() - granted
        }.getOrDefault(emptySet())
    }

    fun prompted(context: Context): Boolean {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(PROMPTED, false)
    }

    fun markPrompted(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(PROMPTED, true).apply()
    }

    suspend fun delete(context: Context, sessionId: String) {
        val client = clientOrNull(context) ?: return
        runCatching {
            client.deleteRecords(
                recordType = ExerciseSessionRecord::class,
                recordIdsList = emptyList(),
                clientRecordIdsList = listOf(sessionId),
            )
        }
    }

    suspend fun sync(context: Context, session: Session, names: Map<String, String>, write: Boolean): HealthBits {
        val client = clientOrNull(context) ?: return HealthBits()
        val window = window(session) ?: return HealthBits()
        val (start, end) = window
        return runCatching {
            val granted = client.permissionController.getGrantedPermissions()
            val canWrite = write && granted.contains(HealthPermission.getWritePermission(ExerciseSessionRecord::class))
            val written = if (canWrite) writeSession(client, session, names, start, end) else false
            val heart = if (granted.contains(HealthPermission.getReadPermission(HeartRateRecord::class))) {
                readHeart(client, start, end)
            } else {
                null
            }
            val calories = if (granted.contains(HealthPermission.getReadPermission(TotalCaloriesBurnedRecord::class))) {
                readCalories(client, start, end)
            } else {
                null
            }
            HealthBits(
                written = written,
                heartRateMin = heart?.min,
                heartRateMax = heart?.max,
                heartRateAvg = heart?.avg,
                caloriesKcal = calories,
            )
        }.getOrDefault(HealthBits())
    }

    private suspend fun writeSession(
        client: HealthConnectClient,
        session: Session,
        names: Map<String, String>,
        start: Instant,
        end: Instant,
    ): Boolean {
        val offset = ZoneId.systemDefault().rules.getOffset(start)
        val record = ExerciseSessionRecord(
            startTime = start,
            startZoneOffset = offset,
            endTime = end,
            endZoneOffset = offset,
            exerciseType = ExerciseSessionRecord.EXERCISE_TYPE_STRENGTH_TRAINING,
            title = session.dayName.ifBlank { "Strength" }.take(80),
            notes = notes(session, names).ifBlank { null },
            metadata = Metadata.manualEntry(
                clientRecordId = session.id,
                clientRecordVersion = System.currentTimeMillis(),
            ),
        )
        runCatching {
            client.deleteRecords(
                recordType = ExerciseSessionRecord::class,
                recordIdsList = emptyList(),
                clientRecordIdsList = listOf(session.id),
            )
        }
        client.insertRecords(listOf(record))
        return true
    }

    private suspend fun readHeart(client: HealthConnectClient, start: Instant, end: Instant): HeartSummary? {
        val samples = mutableListOf<Int>()
        var token: String? = null
        do {
            val response = client.readRecords(
                ReadRecordsRequest(
                    recordType = HeartRateRecord::class,
                    timeRangeFilter = TimeRangeFilter.between(start, end),
                    dataOriginFilter = origins,
                    pageToken = token,
                ),
            )
            response.records.forEach { record ->
                record.samples.forEach { sample ->
                    val bpm = sample.beatsPerMinute
                    if (bpm > 0 && !sample.time.isBefore(start) && !sample.time.isAfter(end)) {
                        samples.add(bpm.toInt())
                    }
                }
            }
            token = response.pageToken
        } while (token != null && samples.size < 5_000)
        if (samples.isEmpty()) return null
        return HeartSummary(
            min = samples.min(),
            max = samples.max(),
            avg = samples.average().roundToInt(),
        )
    }

    private suspend fun readCalories(client: HealthConnectClient, start: Instant, end: Instant): Double? {
        var token: String? = null
        var total = 0.0
        var found = false
        do {
            val response = client.readRecords(
                ReadRecordsRequest(
                    recordType = TotalCaloriesBurnedRecord::class,
                    timeRangeFilter = TimeRangeFilter.between(start, end),
                    dataOriginFilter = origins,
                    pageToken = token,
                ),
            )
            response.records.forEach { record ->
                if (record.startTime.isBefore(start) || record.startTime.isAfter(end)) return@forEach
                val kcal = record.energy.inKilocalories
                if (kcal > 0.0) {
                    total += kcal
                    found = true
                }
            }
            token = response.pageToken
        } while (token != null)
        return total.takeIf { found }
    }

    private fun clientOrNull(context: Context): HealthConnectClient? {
        return runCatching {
            if (HealthConnectClient.getSdkStatus(context) != HealthConnectClient.SDK_AVAILABLE) return null
            HealthConnectClient.getOrCreate(context)
        }.getOrNull()
    }

    private fun window(session: Session): Pair<Instant, Instant>? {
        val start = runCatching { Instant.parse(session.startedAt) }.getOrNull() ?: return null
        val finished = session.finishedAt?.let { runCatching { Instant.parse(it) }.getOrNull() }
        val end = when {
            finished != null && finished.isAfter(start) -> finished
            Instant.now().isAfter(start) -> Instant.now()
            else -> return null
        }
        if (Duration.between(start, end).isNegative || Duration.between(start, end).isZero) return null
        return start to end
    }

    private fun notes(session: Session, names: Map<String, String>): String {
        val lines = session.exercises.mapNotNull { block ->
            val done = block.sets.filter { it.completed }
            if (done.isEmpty()) return@mapNotNull null
            val title = names[block.exerciseId] ?: block.name
            val detail = done.joinToString(", ") { set ->
                val weight = set.weight?.let { trimNumber(it) }
                val reps = set.reps?.let { trimNumber(it) }
                when {
                    weight != null && reps != null -> "$weight x $reps"
                    reps != null -> "$reps reps"
                    weight != null -> weight
                    else -> "logged"
                }
            }
            "$title: $detail"
        }
        val header = session.programName.takeIf { it.isNotBlank() }
        return (listOfNotNull(header) + lines).joinToString("\n").take(1000)
    }

    private data class HeartSummary(val min: Int, val max: Int, val avg: Int)
}
