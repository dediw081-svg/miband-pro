package com.bangunweb.mibandpro

import android.content.Context
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.ActiveCaloriesBurnedRecord
import androidx.health.connect.client.records.DistanceRecord
import androidx.health.connect.client.records.ExerciseSessionRecord
import androidx.health.connect.client.records.HeartRateRecord
import androidx.health.connect.client.records.OxygenSaturationRecord
import androidx.health.connect.client.records.SleepSessionRecord
import androidx.health.connect.client.records.StepsRecord
import androidx.health.connect.client.records.TotalCaloriesBurnedRecord
import androidx.health.connect.client.request.ReadRecordsRequest
import androidx.health.connect.client.time.TimeRangeFilter
import java.text.SimpleDateFormat
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.Date
import java.util.Locale

object HealthRepo {
    val permissions: Set<String> = setOf(
        HealthPermission.getReadPermission(StepsRecord::class),
        HealthPermission.getReadPermission(HeartRateRecord::class),
        HealthPermission.getReadPermission(SleepSessionRecord::class),
        HealthPermission.getReadPermission(TotalCaloriesBurnedRecord::class),
        HealthPermission.getReadPermission(ActiveCaloriesBurnedRecord::class),
        HealthPermission.getReadPermission(DistanceRecord::class),
        HealthPermission.getReadPermission(OxygenSaturationRecord::class),
        HealthPermission.getReadPermission(ExerciseSessionRecord::class)
    )

    fun isAvailable(ctx: Context): Boolean {
        return try {
            HealthConnectClient.getSdkStatus(ctx) == HealthConnectClient.SDK_AVAILABLE
        } catch (e: Exception) {
            false
        }
    }

    private fun client(ctx: Context): HealthConnectClient = HealthConnectClient.getOrCreate(ctx)

    data class Today(
        val steps: Long = 0,
        val calories: Double = 0.0,
        val activeKcal: Double = 0.0,
        val distanceM: Double = 0.0,
        val heart: Int? = null,
        val spo2: Double? = null,
        val sleepMin: Long = 0
    )

    data class DaySteps(val label: String, val steps: Long)

    data class WorkItem(
        val title: String,
        val startMs: Long,
        val durationSec: Long,
        val km: Double
    )

    suspend fun granted(ctx: Context): Set<String> {
        return try {
            client(ctx).permissionController.getGrantedPermissions()
        } catch (e: Exception) {
            emptySet()
        }
    }

    suspend fun today(ctx: Context): Today {
        return try {
            val c = client(ctx)
            val tz = ZoneId.systemDefault()
            val now = Instant.now()
            val start = LocalDate.now(tz).atStartOfDay(tz).toInstant()
            val filter = TimeRangeFilter.between(start, now)

            var steps = 0L
            c.readRecords(ReadRecordsRequest(StepsRecord::class, filter, pageSize = 5000)).records.forEach {
                steps += it.count
            }

            var kcal = 0.0
            c.readRecords(ReadRecordsRequest(TotalCaloriesBurnedRecord::class, filter, pageSize = 5000)).records.forEach {
                kcal += it.energy.inKilocalories
            }

            var active = 0.0
            c.readRecords(ReadRecordsRequest(ActiveCaloriesBurnedRecord::class, filter, pageSize = 5000)).records.forEach {
                active += it.energy.inKilocalories
            }

            var dist = 0.0
            c.readRecords(ReadRecordsRequest(DistanceRecord::class, filter, pageSize = 5000)).records.forEach {
                dist += it.distance.inMeters
            }

            var heart: Int? = null
            val hr = c.readRecords(ReadRecordsRequest(HeartRateRecord::class, filter, pageSize = 5000)).records
            hr.lastOrNull()?.samples?.lastOrNull()?.let { heart = it.beatsPerMinute.toInt() }

            var spo2: Double? = null
            val ox = c.readRecords(ReadRecordsRequest(OxygenSaturationRecord::class, filter, pageSize = 100)).records
            ox.lastOrNull()?.let { spo2 = it.percentage.value }

            var sleep = 0L
            val sleepStart = now.minus(Duration.ofHours(20))
            val sl = c.readRecords(ReadRecordsRequest(SleepSessionRecord::class, TimeRangeFilter.between(sleepStart, now), pageSize = 100)).records
            sl.forEach { s ->
                val d = Duration.between(s.startTime, s.endTime).toMinutes()
                if (d > 0) sleep += d
            }

            Today(
                steps = steps,
                calories = kcal,
                activeKcal = active,
                distanceM = dist,
                heart = heart,
                spo2 = spo2,
                sleepMin = sleep
            )
        } catch (e: Exception) {
            Today()
        }
    }

    suspend fun weekSteps(ctx: Context): List<DaySteps> {
        val out = mutableListOf<DaySteps>()
        val fmt = SimpleDateFormat("EEE", Locale("id", "ID"))
        try {
            val c = client(ctx)
            val tz = ZoneId.systemDefault()
            for (i in 6 downTo 0) {
                val day = LocalDate.now(tz).minusDays(i.toLong())
                val start = day.atStartOfDay(tz).toInstant()
                val end = day.plusDays(1).atStartOfDay(tz).toInstant()
                var sum = 0L
                c.readRecords(ReadRecordsRequest(StepsRecord::class, TimeRangeFilter.between(start, end), pageSize = 5000)).records.forEach {
                    sum += it.count
                }
                out.add(DaySteps(fmt.format(Date.from(start)), sum))
            }
        } catch (e: Exception) {
            // return what we have
        }
        return out
    }

    suspend fun workouts(ctx: Context): List<WorkItem> {
        return try {
            val c = client(ctx)
            val now = Instant.now()
            val from = now.minus(Duration.ofDays(30))
            val recs = c.readRecords(
                ReadRecordsRequest(ExerciseSessionRecord::class, TimeRangeFilter.between(from, now), pageSize = 100)
            ).records
            recs.sortedByDescending { it.startTime }.map { r ->
                val mins = Duration.between(r.startTime, r.endTime).toMinutes().coerceAtLeast(1)
                WorkItem(
                    title = workoutName(r.exerciseType),
                    startMs = r.startTime.toEpochMilli(),
                    durationSec = mins * 60,
                    km = 0.0
                )
            }
        } catch (e: Exception) {
            emptyList()
        }
    }

    private fun workoutName(type: Int): String {
        return when (type) {
            ExerciseSessionRecord.EXERCISE_TYPE_RUNNING -> "Lari"
            ExerciseSessionRecord.EXERCISE_TYPE_RUNNING_TREADMILL -> "Lari treadmill"
            ExerciseSessionRecord.EXERCISE_TYPE_WALKING -> "Jalan kaki"
            ExerciseSessionRecord.EXERCISE_TYPE_BIKING -> "Bersepeda"
            ExerciseSessionRecord.EXERCISE_TYPE_BIKING_STATIONARY -> "Sepeda statis"
            ExerciseSessionRecord.EXERCISE_TYPE_SWIMMING_POOL -> "Renang"
            ExerciseSessionRecord.EXERCISE_TYPE_HIKING -> "Hiking"
            ExerciseSessionRecord.EXERCISE_TYPE_YOGA -> "Yoga"
            ExerciseSessionRecord.EXERCISE_TYPE_STRENGTH_TRAINING -> "Angkat beban"
            ExerciseSessionRecord.EXERCISE_TYPE_ELLIPTICAL -> "Elliptical"
            ExerciseSessionRecord.EXERCISE_TYPE_ROWING_MACHINE -> "Dayung"
            else -> "Latihan"
        }
    }
}
