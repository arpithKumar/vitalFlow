package com.vitalflow.app.utils

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Handler
import android.os.Looper
import androidx.annotation.WorkerThread
import androidx.core.content.edit
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.HealthConnectFeatures
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.BloodPressureRecord
import androidx.health.connect.client.records.ExerciseSessionRecord
import androidx.health.connect.client.records.HeartRateRecord
import androidx.health.connect.client.records.OxygenSaturationRecord
import androidx.health.connect.client.records.Record
import androidx.health.connect.client.records.SleepSessionRecord
import androidx.health.connect.client.records.StepsRecord
import androidx.health.connect.client.records.WeightRecord
import androidx.health.connect.client.request.AggregateGroupByDurationRequest
import androidx.health.connect.client.request.AggregateRequest
import androidx.health.connect.client.request.ReadRecordsRequest
import androidx.health.connect.client.time.TimeRangeFilter
import com.vitalflow.app.data.fitness.HealthConnectWorkouts
import com.vitalflow.app.data.fitness.Workout
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import com.vitalflow.app.data.entity.Vital
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.reflect.KClass

class HealthConnectManager(
    private val context: Context,
) {
    private val client: HealthConnectClient? by lazy {
        if (HealthConnectClient.getSdkStatus(context) == HealthConnectClient.SDK_AVAILABLE) {
            HealthConnectClient.getOrCreate(context)
        } else {
            null
        }
    }

    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())

    // --- SHARED PREFS FOR SENSOR FALLBACK ---
    companion object {
        private const val PREFS_NAME = "vital_step_prefs"
        private const val KEY_BASELINE = "baseline_steps"
        private const val KEY_LAST_DATE = "last_step_date"
        private const val KEY_LAST_SENSOR_VAL = "last_sensor_value"

        /** How far back the first import looks. */
        private val VITALS_LOOKBACK: Duration = Duration.ofDays(30)
    }

    fun isAvailable(): Boolean = client != null || hasStepSensor()

    /** True when Health Connect itself can be used; [isAvailable] also counts the phone's step sensor. */
    fun hasHealthConnect(): Boolean = client != null

    private fun hasStepSensor(): Boolean {
        val sm = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
        return sm.getDefaultSensor(Sensor.TYPE_STEP_COUNTER) != null
    }

    /** The permissions to ask for on this phone; see [HealthDataPermissions]. */
    fun getPermissionsToRequest(): Set<String> = HealthDataPermissions.toRequest(isBackgroundReadingSupported())

    private fun isBackgroundReadingSupported(): Boolean =
        client?.features?.getFeatureStatus(HealthConnectFeatures.FEATURE_READ_HEALTH_DATA_IN_BACKGROUND) ==
            HealthConnectFeatures.FEATURE_STATUS_AVAILABLE

    suspend fun checkPermissions(): Set<String> = client?.permissionController?.getGrantedPermissions() ?: emptySet()

    // --- 1. READ STEPS (Hybrid: Health Connect -> Fallback to Sensor) ---
    fun readTodaySteps(callback: (Long) -> Unit) {
        scope.launch {
            var steps: Long? = null

            // Try Health Connect
            if (client != null) {
                try {
                    val start = LocalDate.now().atStartOfDay(ZoneId.systemDefault()).toInstant()
                    val end = Instant.now()

                    val response =
                        client!!.aggregate(
                            AggregateRequest(
                                metrics = setOf(StepsRecord.COUNT_TOTAL),
                                timeRangeFilter = TimeRangeFilter.between(start, end),
                            ),
                        )
                    steps = response[StepsRecord.COUNT_TOTAL]
                } catch (e: Exception) {
                    AppLog.error("HealthConnect", "Steps not read", e)
                }
            }

            // If found, return. If not (or 0), try Sensor.
            if (steps != null && steps > 0) {
                withContext(Dispatchers.Main) { callback(steps) }
            } else {
                readFromPhoneSensor(callback)
            }
        }
    }

    private fun readFromPhoneSensor(callback: (Long) -> Unit) {
        val sm = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
        val stepSensor = sm.getDefaultSensor(Sensor.TYPE_STEP_COUNTER)

        if (stepSensor == null) {
            callback(0)
            return
        }

        val handler = Handler(Looper.getMainLooper())
        handler.post {
            val listener =
                object : SensorEventListener {
                    override fun onSensorChanged(event: SensorEvent?) {
                        event?.let {
                            val raw = it.values[0].toLong()
                            val daily = calculateDailySteps(raw)
                            callback(daily)
                        }
                        sm.unregisterListener(this)
                    }

                    override fun onAccuracyChanged(
                        sensor: Sensor?,
                        accuracy: Int,
                    ) {
                    }
                }
            sm.registerListener(listener, stepSensor, SensorManager.SENSOR_DELAY_NORMAL)
        }
    }

    private fun calculateDailySteps(raw: Long): Long {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val today = LocalDate.now().toString()
        val savedDate = prefs.getString(KEY_LAST_DATE, "")
        var baseline = prefs.getLong(KEY_BASELINE, -1)
        val lastVal = prefs.getLong(KEY_LAST_SENSOR_VAL, -1)

        val rebooted = raw < lastVal

        if (today != savedDate) {
            // New Day
            baseline = if (!rebooted && lastVal > 0) lastVal else raw
            prefs
                .edit {
                    putString(KEY_LAST_DATE, today)
                        .putLong(KEY_BASELINE, baseline)
                }
        } else if (rebooted) {
            baseline = 0
            prefs.edit { putLong(KEY_BASELINE, 0) }
        }

        prefs.edit { putLong(KEY_LAST_SENSOR_VAL, raw) }
        return (raw - baseline).coerceAtLeast(0)
    }

    // --- 2. READ HEART RATE ---
    /**
     * Average heart rate between two times (a workout you just finished), 0 when there's none, Health
     * Connect isn't there or heart rate isn't allowed. Called back on the main thread.
     */
    fun readAvgHeartRateBetween(
        startMs: Long,
        endMs: Long,
        callback: (Long) -> Unit,
    ) {
        scope.launch {
            val bpm =
                try {
                    client
                        ?.aggregate(
                            AggregateRequest(
                                metrics = setOf(HeartRateRecord.BPM_AVG),
                                timeRangeFilter =
                                    TimeRangeFilter.between(Instant.ofEpochMilli(startMs), Instant.ofEpochMilli(endMs)),
                            ),
                        )?.get(HeartRateRecord.BPM_AVG) ?: 0L
                } catch (e: Exception) {
                    0L
                }
            withContext(Dispatchers.Main) { callback(bpm) }
        }
    }

    fun readAvgHeartRate(callback: (Long) -> Unit) {
        scope.launch {
            if (client == null) {
                withContext(Dispatchers.Main) { callback(0) }
                return@launch
            }
            try {
                val start = LocalDate.now().atStartOfDay(ZoneId.systemDefault()).toInstant()
                val end = Instant.now()

                val response =
                    client!!.aggregate(
                        AggregateRequest(
                            metrics = setOf(HeartRateRecord.BPM_AVG),
                            timeRangeFilter = TimeRangeFilter.between(start, end),
                        ),
                    )
                val bpm = response[HeartRateRecord.BPM_AVG] ?: 0L
                withContext(Dispatchers.Main) { callback(bpm) }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) { callback(0) }
            }
        }
    }

    // --- 3. READ SLEEP ---
    /** Sleep in the last 24 hours as "7h 30m" ("0h 0m" when none or not allowed). */
    fun readSleep(callback: (String) -> Unit) {
        scope.launch {
            if (client == null) {
                withContext(Dispatchers.Main) { callback("0h 0m") }
                return@launch
            }
            try {
                val start = Instant.now().minus(java.time.Duration.ofDays(1))
                val end = Instant.now()
                val range = TimeRangeFilter.between(start, end)

                // Sleep (Raw Read)
                val sleepResponse =
                    client!!.readRecords(
                        ReadRecordsRequest(
                            recordType = SleepSessionRecord::class,
                            timeRangeFilter = range,
                        ),
                    )

                var totalMins = 0L
                for (session in sleepResponse.records) {
                    val duration =
                        java.time.Duration
                            .between(session.startTime, session.endTime)
                            .toMinutes()
                    totalMins += duration
                }

                val sleepStr = "${totalMins / 60}h ${totalMins % 60}m"

                withContext(Dispatchers.Main) { callback(sleepStr) }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) { callback("0h 0m") }
            }
        }
    }

    /**
     * Steps in each hour of a day (24 values, midnight first), or null without Health Connect or
     * its steps permission (the phone's own counter keeps only a daily total).
     */
    fun readStepsByHour(
        date: LocalDate,
        callback: (LongArray?) -> Unit,
    ) {
        scope.launch {
            val hours = readStepsByHourOrNull(date)
            withContext(Dispatchers.Main) { callback(hours) }
        }
    }

    private suspend fun readStepsByHourOrNull(date: LocalDate): LongArray? {
        val c = client ?: return null
        return try {
            val allowed = c.permissionController.getGrantedPermissions()
            if (HealthPermission.getReadPermission(StepsRecord::class) !in allowed) return null
            val zone = ZoneId.systemDefault()
            val start = date.atStartOfDay(zone).toInstant()
            val end = date.plusDays(1).atStartOfDay(zone).toInstant()
            val groups =
                c.aggregateGroupByDuration(
                    AggregateGroupByDurationRequest(
                        metrics = setOf(StepsRecord.COUNT_TOTAL),
                        timeRangeFilter = TimeRangeFilter.between(start, end),
                        timeRangeSlicer = Duration.ofHours(1),
                    ),
                )
            val hours = LongArray(24)
            for (group in groups) {
                val hour = group.startTime.atZone(zone).hour
                hours[hour] += group.result[StepsRecord.COUNT_TOTAL] ?: 0L
            }
            hours
        } catch (e: Exception) {
            AppLog.error("HealthConnect", "Hourly steps not read", e)
            null
        }
    }

    /**
     * Minutes of sleep Health Connect has between two moments, or null without Health Connect, its
     * sleep permission, or on an error. For background checks only (blocks).
     */
    @WorkerThread
    fun readSleepMinutesBlocking(
        start: Instant,
        end: Instant,
    ): Long? {
        val c = client ?: return null
        return runBlocking {
            try {
                val allowed = c.permissionController.getGrantedPermissions()
                if (HealthPermission.getReadPermission(SleepSessionRecord::class) !in allowed) return@runBlocking null
                val records =
                    c.readRecords(
                        ReadRecordsRequest(
                            recordType = SleepSessionRecord::class,
                            timeRangeFilter = TimeRangeFilter.between(start, end),
                        ),
                    ).records
                records.sumOf { Duration.between(it.startTime, it.endTime).toMinutes() }
            } catch (e: Exception) {
                AppLog.warn("HealthConnect", "Sleep not read for the reminder")
                null
            }
        }
    }

    fun checkPermissions(callback: (Set<String>) -> Unit) {
        scope.launch {
            val granted = client?.permissionController?.getGrantedPermissions() ?: emptySet()
            withContext(Dispatchers.Main) {
                callback(granted)
            }
        }
    }

    // --- 4. READINGS FOR VITALS (blood pressure, SpO2, weight) ---

    /**
     * Readings from the last 30 days that were added or changed after [changedAfter], as Vitals
     * entries. Types the user has not allowed are skipped. Blocks: call it off the main thread.
     *
     * @throws Exception when Health Connect could not be read, so the caller keeps its place and tries again
     */
    @WorkerThread
    @Throws(Exception::class)
    fun readNewVitalsBlocking(changedAfter: Instant): List<Vital> =
        runBlocking {
            val c = client ?: return@runBlocking emptyList()
            val granted = c.permissionController.getGrantedPermissions()
            val range = TimeRangeFilter.after(Instant.now().minus(VITALS_LOOKBACK))
            val vitals = HealthConnectVitals(ZoneId.systemDefault())
            val out = mutableListOf<Vital>()

            if (HealthPermission.getReadPermission(BloodPressureRecord::class) in granted) {
                readChanged(c, BloodPressureRecord::class, range, changedAfter).mapTo(out) {
                    vitals.bloodPressure(
                        it.metadata.id,
                        it.time,
                        it.systolic.inMillimetersOfMercury,
                        it.diastolic.inMillimetersOfMercury,
                    )
                }
            }
            if (HealthPermission.getReadPermission(OxygenSaturationRecord::class) in granted) {
                readChanged(c, OxygenSaturationRecord::class, range, changedAfter).mapTo(out) {
                    vitals.oxygen(it.metadata.id, it.time, it.percentage.value)
                }
            }
            if (HealthPermission.getReadPermission(WeightRecord::class) in granted) {
                readChanged(c, WeightRecord::class, range, changedAfter).mapTo(out) {
                    vitals.weight(it.metadata.id, it.time, it.weight.inKilograms)
                }
            }
            out
        }

    /**
     * Exercise sessions recorded by other apps (runs, rides, yoga…) that are new or changed since
     * [changedAfter], as your workouts ([HealthConnectWorkouts]). VitalFlow's own workouts are never
     * written to Health Connect, so nothing read here is one of ours.
     *
     * @throws Exception when Health Connect could not be read, so the caller keeps its place and tries again
     */
    @WorkerThread
    @Throws(Exception::class)
    fun readNewWorkoutsBlocking(changedAfter: Instant): List<Workout> =
        runBlocking {
            val c = client ?: return@runBlocking emptyList()
            if (HealthPermission.getReadPermission(ExerciseSessionRecord::class) !in c.permissionController.getGrantedPermissions()) {
                return@runBlocking emptyList()
            }
            val range = TimeRangeFilter.after(Instant.now().minus(VITALS_LOOKBACK))
            readChanged(c, ExerciseSessionRecord::class, range, changedAfter).map {
                HealthConnectWorkouts.of(
                    it.metadata.id,
                    it.startTime.toEpochMilli(),
                    it.endTime.toEpochMilli(),
                    activityName(it.exerciseType),
                    it.title,
                    it.metadata.lastModifiedTime.toEpochMilli(),
                )
            }
        }

    /** The activity's English name (stored, never shown as is in other languages). */
    private fun activityName(type: Int): String =
        when (type) {
            ExerciseSessionRecord.EXERCISE_TYPE_RUNNING -> "Running"
            ExerciseSessionRecord.EXERCISE_TYPE_RUNNING_TREADMILL -> "Running on a treadmill"
            ExerciseSessionRecord.EXERCISE_TYPE_WALKING -> "Walking"
            ExerciseSessionRecord.EXERCISE_TYPE_HIKING -> "Hiking"
            ExerciseSessionRecord.EXERCISE_TYPE_BIKING -> "Biking"
            ExerciseSessionRecord.EXERCISE_TYPE_BIKING_STATIONARY -> "Stationary biking"
            ExerciseSessionRecord.EXERCISE_TYPE_SWIMMING_POOL,
            ExerciseSessionRecord.EXERCISE_TYPE_SWIMMING_OPEN_WATER -> "Swimming"
            ExerciseSessionRecord.EXERCISE_TYPE_YOGA -> "Yoga"
            ExerciseSessionRecord.EXERCISE_TYPE_PILATES -> "Pilates"
            ExerciseSessionRecord.EXERCISE_TYPE_STRETCHING -> "Stretching"
            ExerciseSessionRecord.EXERCISE_TYPE_WEIGHTLIFTING -> "Weightlifting"
            ExerciseSessionRecord.EXERCISE_TYPE_STRENGTH_TRAINING -> "Strength training"
            ExerciseSessionRecord.EXERCISE_TYPE_ROWING_MACHINE -> "Rowing"
            ExerciseSessionRecord.EXERCISE_TYPE_ELLIPTICAL -> "Elliptical"
            ExerciseSessionRecord.EXERCISE_TYPE_HIGH_INTENSITY_INTERVAL_TRAINING -> "HIIT"
            ExerciseSessionRecord.EXERCISE_TYPE_DANCING -> "Dancing"
            else -> "Workout"
        }

    private suspend fun <T : Record> readChanged(
        c: HealthConnectClient,
        type: KClass<T>,
        range: TimeRangeFilter,
        changedAfter: Instant,
    ): List<T> {
        val records = mutableListOf<T>()
        var pageToken: String? = null
        do {
            val response = c.readRecords(ReadRecordsRequest(type, range, pageToken = pageToken))
            response.records.filterTo(records) { it.metadata.lastModifiedTime.isAfter(changedAfter) }
            pageToken = response.pageToken
        } while (pageToken != null)
        return records
    }
}
