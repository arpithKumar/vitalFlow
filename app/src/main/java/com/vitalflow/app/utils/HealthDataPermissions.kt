package com.vitalflow.app.utils

import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.ActiveCaloriesBurnedRecord
import androidx.health.connect.client.records.BloodPressureRecord
import androidx.health.connect.client.records.ExerciseSessionRecord
import androidx.health.connect.client.records.HeartRateRecord
import androidx.health.connect.client.records.OxygenSaturationRecord
import androidx.health.connect.client.records.SleepSessionRecord
import androidx.health.connect.client.records.StepsRecord
import androidx.health.connect.client.records.WeightRecord

/** The Health Connect permissions VitalFlow asks for. It only reads, and nothing is written back. */
object HealthDataPermissions {
    /** Day stats for Home, readings from cuffs, oximeters and scales for Vitals, and workouts for Fitness. */
    @JvmField
    val READ: Set<String> =
        setOf(
            HealthPermission.getReadPermission(StepsRecord::class),
            HealthPermission.getReadPermission(HeartRateRecord::class),
            HealthPermission.getReadPermission(SleepSessionRecord::class),
            HealthPermission.getReadPermission(BloodPressureRecord::class),
            HealthPermission.getReadPermission(OxygenSaturationRecord::class),
            HealthPermission.getReadPermission(WeightRecord::class),
            // Runs, rides and other sessions recorded by other apps, for Fitness (Fitness settings can turn it off).
            HealthPermission.getReadPermission(ExerciseSessionRecord::class),
        )

    /**
     * What versions before the vitals import asked for, on phones that only stored "asked: yes"
     * (active calories was asked for then, though never used; it is no longer asked for).
     */
    @JvmField
    val ASKED_BEFORE_VITALS: Set<String> =
        setOf(
            HealthPermission.getReadPermission(StepsRecord::class),
            HealthPermission.getReadPermission(HeartRateRecord::class),
            HealthPermission.getReadPermission(SleepSessionRecord::class),
            HealthPermission.getReadPermission(ActiveCaloriesBurnedRecord::class),
            HealthPermission.PERMISSION_READ_HEALTH_DATA_IN_BACKGROUND,
        )

    /**
     * What to ask for: [READ], plus reading in the background (the periodic HealthSyncWorker) where
     * Health Connect supports it. That one is optional: the app works without it.
     */
    @JvmStatic
    fun toRequest(backgroundSupported: Boolean): Set<String> =
        if (backgroundSupported) READ + HealthPermission.PERMISSION_READ_HEALTH_DATA_IN_BACKGROUND else READ

    /** Missing permissions the user has not been asked about yet. */
    @JvmStatic
    fun notYetAsked(
        wanted: Set<String>,
        granted: Set<String>,
        askedBefore: Set<String>,
    ): Set<String> = wanted - granted - askedBefore
}
