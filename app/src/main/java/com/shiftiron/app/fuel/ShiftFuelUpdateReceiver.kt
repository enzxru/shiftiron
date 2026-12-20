package com.shiftiron.app.fuel

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.shiftiron.app.data.Repository
import com.shiftiron.app.data.ShiftIronDatabase
import com.shiftiron.app.domain.parseShiftType
import com.shiftiron.app.domain.todayIso
import com.shiftiron.app.model.FuelDay
import com.shiftiron.app.model.FuelTargets
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import java.time.Instant
import java.time.ZoneId
import kotlin.concurrent.thread

data class FuelBroadcast(val day: FuelDay, val explicitShift: String?)

class ShiftFuelUpdateReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (intent == null) return
        val action = intent.action
        if (action != null && action != ACTION) return
        val update = fromIntent(intent) ?: return
        val pending = goAsync()
        val app = context.applicationContext
        thread(name = "shiftfuel-update", isDaemon = false) {
            try {
                runBlocking(Dispatchers.IO) {
                    saveAndAck(app, update)
                }
            } catch (error: Exception) {
                Log.w(TAG, "ShiftFuel meal was not saved", error)
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        const val ACTION = "com.vesperasoftworks.ACTION_SHIFT_FUEL_UPDATE"
        const val ACK = "com.vesperasoftworks.ACTION_SHIFT_FUEL_ACK"
        private const val TAG = "ShiftIron"
        private const val SHIFT_FUEL_PACKAGE = "com.shiftfuel.app"
        private const val SHIFT_FUEL_ACK_RECEIVER = "com.shiftfuel.app.ShiftFuelAckReceiver"
        private val SHARE_URI = android.net.Uri.parse("content://com.shiftfuel.app.share/today")

        /**
         * Reads today's meal from ShiftFuel when the broadcast did not arrive.
         * Opening ShiftIron is enough for the meal to show and for the ack to go back.
         */
        fun pullLatest(context: Context) {
            val app = context.applicationContext
            val cursor = try {
                app.contentResolver.query(SHARE_URI, null, null, null, null)
            } catch (error: Exception) {
                Log.w(TAG, "ShiftFuel meal pull failed", error)
                null
            } ?: return
            cursor.use {
                if (!it.moveToFirst()) return
                val entries = it.intColumn("entry_count")
                if (entries <= 0) return
                val update = fromCursor(it) ?: return
                runBlocking(Dispatchers.IO) {
                    val repo = Repository(app, ShiftIronDatabase.get(app))
                    val prior = repo.fuelFor(update.day.date)
                    if (prior != null &&
                        prior.receivedAtEpoch > 0L &&
                        prior.receivedCalories == update.day.caloriesConsumed &&
                        prior.receivedProtein == update.day.proteinG &&
                        prior.receivedCarbs == update.day.carbsG &&
                        prior.receivedFat == update.day.fatG
                    ) {
                        acknowledge(app, update.day.date, prior.receivedAtEpoch)
                        return@runBlocking
                    }
                    saveAndAck(app, update)
                }
            }
        }

        private suspend fun saveAndAck(app: Context, update: FuelBroadcast) {
            val receivedAt = System.currentTimeMillis()
            val day = update.day.copy(
                receivedAtEpoch = receivedAt,
                receivedCalories = update.day.caloriesConsumed,
                receivedProtein = update.day.proteinG,
                receivedCarbs = update.day.carbsG,
                receivedFat = update.day.fatG,
            )
            val repo = Repository(app, ShiftIronDatabase.get(app))
            repo.saveFuel(day)
            acknowledge(app, day.date, receivedAt)
            repo.applyBroadcastShift(day.date, update.explicitShift)
        }

        fun acknowledge(context: Context, date: String, receivedAtEpoch: Long) {
            val intent = Intent(ACK)
            intent.setPackage(SHIFT_FUEL_PACKAGE)
            intent.setClassName(SHIFT_FUEL_PACKAGE, SHIFT_FUEL_ACK_RECEIVER)
            intent.addFlags(Intent.FLAG_INCLUDE_STOPPED_PACKAGES)
            intent.putExtra("date", date)
            intent.putExtra("received_at_epoch", receivedAtEpoch)
            context.sendBroadcast(intent)
        }

        private val extras = listOf(
            "date",
            "calories_consumed",
            "calorie_ceiling",
            "protein_g",
            "carbs_g",
            "fat_g",
            "fat_hard_cap_g",
            "steps_today",
            "updated_at_epoch",
            "shift_type",
        )

        fun fromIntent(intent: Intent): FuelBroadcast? {
            if (extras.none { intent.hasExtra(it) }) return null
            val epoch = normalizeEpoch(intent.epoch("updated_at_epoch"))
            val date = normalizeDate(intent.getStringExtra("date"))
                ?: dateFromEpoch(epoch)
                ?: todayIso()
            val day = FuelDay(
                date = date,
                caloriesConsumed = intent.whole("calories_consumed"),
                calorieCeiling = intent.optionalWhole("calorie_ceiling") ?: FuelTargets.KCAL,
                proteinG = intent.whole("protein_g"),
                carbsG = intent.whole("carbs_g"),
                fatG = intent.whole("fat_g"),
                fatHardCapG = intent.optionalWhole("fat_hard_cap_g") ?: FuelTargets.FAT_GUARDRAIL,
                stepsToday = intent.whole("steps_today"),
                updatedAtEpoch = epoch,
                source = FuelDay.SOURCE_BROADCAST,
            )
            return FuelBroadcast(day, parseShiftType(intent.getStringExtra("shift_type")))
        }

        private fun fromCursor(cursor: android.database.Cursor): FuelBroadcast? {
            val epoch = normalizeEpoch(cursor.longColumn("updated_at_epoch"))
            val date = normalizeDate(cursor.stringColumn("date"))
                ?: dateFromEpoch(epoch)
                ?: todayIso()
            val day = FuelDay(
                date = date,
                caloriesConsumed = cursor.intColumn("calories_consumed"),
                calorieCeiling = cursor.optionalIntColumn("calorie_ceiling") ?: FuelTargets.KCAL,
                proteinG = cursor.intColumn("protein_g"),
                carbsG = cursor.intColumn("carbs_g"),
                fatG = cursor.intColumn("fat_g"),
                fatHardCapG = cursor.optionalIntColumn("fat_hard_cap_g") ?: FuelTargets.FAT_GUARDRAIL,
                stepsToday = cursor.intColumn("steps_today"),
                updatedAtEpoch = epoch,
                source = FuelDay.SOURCE_BROADCAST,
            )
            return FuelBroadcast(day, parseShiftType(cursor.stringColumn("shift_type")))
        }

        private fun android.database.Cursor.stringColumn(name: String): String? {
            val index = getColumnIndex(name)
            if (index < 0 || isNull(index)) return null
            return getString(index)
        }

        private fun android.database.Cursor.intColumn(name: String): Int {
            val index = getColumnIndex(name)
            if (index < 0 || isNull(index)) return 0
            return getInt(index).coerceIn(0, 1_000_000)
        }

        private fun android.database.Cursor.optionalIntColumn(name: String): Int? {
            val index = getColumnIndex(name)
            if (index < 0 || isNull(index)) return null
            return getInt(index).coerceIn(0, 1_000_000)
        }

        private fun android.database.Cursor.longColumn(name: String): Long {
            val index = getColumnIndex(name)
            if (index < 0 || isNull(index)) return 0L
            return getLong(index).coerceAtLeast(0L)
        }

        private fun normalizeDate(raw: String?): String? {
            val trimmed = raw?.trim().orEmpty()
            if (trimmed.isEmpty()) return null
            val dated = Regex("""^(\d{4}-\d{2}-\d{2})""").find(trimmed)?.groupValues?.get(1)
            if (dated != null && runCatching { java.time.LocalDate.parse(dated) }.isSuccess) return dated
            return trimmed.toLongOrNull()?.let { dateFromEpoch(normalizeEpoch(it)) }
        }

        private fun dateFromEpoch(epochMillis: Long): String? {
            if (epochMillis <= 0L) return null
            return Instant.ofEpochMilli(epochMillis).atZone(ZoneId.systemDefault()).toLocalDate().toString()
        }

        private fun normalizeEpoch(raw: Long): Long {
            if (raw <= 0L) return System.currentTimeMillis()
            return if (raw < 10_000_000_000L) raw * 1000 else raw
        }

        private fun Intent.optionalWhole(name: String): Int? {
            if (!hasExtra(name)) return null
            return whole(name)
        }

        private fun Intent.whole(name: String): Int {
            val raw = extras?.get(name) ?: return 0
            val value = when (raw) {
                is Number -> raw.toDouble()
                is String -> raw.trim().toDoubleOrNull() ?: return 0
                else -> return 0
            }
            if (value.isNaN() || value.isInfinite() || value < 0) return 0
            return value.toInt().coerceAtMost(1_000_000)
        }

        private fun Intent.epoch(name: String): Long {
            val raw = extras?.get(name) ?: return 0L
            return when (raw) {
                is Number -> raw.toLong().coerceAtLeast(0L)
                is String -> raw.trim().toLongOrNull()?.coerceAtLeast(0L)
                    ?: raw.trim().toDoubleOrNull()?.toLong()?.coerceAtLeast(0L)
                    ?: 0L
                else -> 0L
            }
        }
    }
}
