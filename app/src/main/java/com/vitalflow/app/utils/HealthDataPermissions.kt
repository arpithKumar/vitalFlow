package com.vitalflow.app.utils

import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.ActiveCaloriesBurnedRecord
import androidx.health.connect.client.records.HeartRateRecord
import androidx.health.connect.client.records.SleepSessionRecord
import androidx.health.connect.client.records.StepsRecord

/** The Health Connect permissions VitalFlow asks for. It only reads, and nothing is written back. */
object HealthDataPermissions {
    /** Needed to show the data on Home and Vitals. */
    @JvmField
    val READ: Set<String> =
        setOf(
            HealthPermission.getReadPermission(StepsRecord::class),
            HealthPermission.getReadPermission(HeartRateRecord::class),
            HealthPermission.getReadPermission(SleepSessionRecord::class),
            HealthPermission.getReadPermission(ActiveCaloriesBurnedRecord::class),
        )

    /**
     * What to ask for: [READ], plus reading in the background (the periodic HealthSyncWorker) where
     * Health Connect supports it. That one is optional: the app works without it.
     */
    @JvmStatic
    fun toRequest(backgroundSupported: Boolean): Set<String> =
        if (backgroundSupported) READ + HealthPermission.PERMISSION_READ_HEALTH_DATA_IN_BACKGROUND else READ
}
