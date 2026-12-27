package com.vitalflow.app.data;

import androidx.annotation.NonNull;
import androidx.room.migration.Migration;
import androidx.sqlite.db.SupportSQLiteDatabase;

/**
 * All Room database migrations for VitalFlow.
 *
 * <h3>Rules</h3>
 * <ol>
 *   <li>Every DB version bump MUST have a corresponding {@code Migration} constant here.</li>
 *   <li>Add the new constant to the {@code .addMigrations()} call in {@code DatabaseModule}.</li>
 *   <li>Bump {@code AppDatabase.version} AND commit the generated {@code app/schemas/} JSON before
 *       merging to main.</li>
 *   <li>{@code fallbackToDestructiveMigration(false)} is intentional — a missing migration
 *       crashes rather than silently wiping user data.</li>
 * </ol>
 *
 * <h3>Adding a migration (template)</h3>
 * <pre>{@code
 * static final Migration MIGRATION_9_10 = new Migration(9, 10) {
 *     \@Override
 *     public void migrate(\@NonNull SupportSQLiteDatabase db) {
 *         // Example: add a new table
 *         db.execSQL("CREATE TABLE IF NOT EXISTS `medication_history` ("
 *                 + "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, "
 *                 + "`medId` TEXT, "
 *                 + "`medName` TEXT, "
 *                 + "`action` TEXT, "
 *                 + "`timestamp` INTEGER NOT NULL)");
 *
 *         // Example: add a column to an existing table
 *         // db.execSQL("ALTER TABLE `medications` ADD COLUMN `refillDate` TEXT");
 *     }
 * };
 * }</pre>
 */
public final class Migrations {

    private Migrations() { /* no instances */ }

    // -------------------------------------------------------------------------
    // v8 → v9
    // -------------------------------------------------------------------------
    /**
     * Version 9 enabled {@code exportSchema = true} in {@link AppDatabase} so Room can generate
     * the JSON schema artefact at build time.  No table structures were changed; this migration
     * exists purely to let existing v8 installs upgrade without data loss.
     */
    public static final Migration MIGRATION_8_9 = new Migration(8, 9) {
        @Override
        public void migrate(@NonNull SupportSQLiteDatabase database) {
            // No structural changes — schema export enabled, tables unchanged.
        }
    };

    // -------------------------------------------------------------------------
    // v9 → v10  (template — uncomment when MedicationHistory entity is added)
    // -------------------------------------------------------------------------
    public static final Migration MIGRATION_9_10 = new Migration(9, 10) {
        @Override
        public void migrate(@NonNull SupportSQLiteDatabase database) {
            database.execSQL("CREATE TABLE IF NOT EXISTS `medication_history` ("
                    + "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, "
                    + "`medId` TEXT, "
                    + "`medName` TEXT, "
                    + "`action` TEXT, "
                    + "`timestamp` INTEGER NOT NULL)");
        }
    };

    // -------------------------------------------------------------------------
    // v10 → v11
    // -------------------------------------------------------------------------
    /**
     * Each dose of a medication gets its own time ({@code doseTimes}, minutes after midnight). Existing
     * rows get null; StoredDateRepairJob fills it from the old single time and the doses per day.
     */
    public static final Migration MIGRATION_10_11 = new Migration(10, 11) {
        @Override
        public void migrate(@NonNull SupportSQLiteDatabase database) {
            database.execSQL("ALTER TABLE `medications` ADD COLUMN `doseTimes` TEXT");
        }
    };

    // -------------------------------------------------------------------------
    // v11 → v12
    // -------------------------------------------------------------------------
    /** Medications can repeat every N days, every N weeks or monthly ({@code repeatRule}); null keeps the days of the week. */
    public static final Migration MIGRATION_11_12 = new Migration(11, 12) {
        @Override
        public void migrate(@NonNull SupportSQLiteDatabase database) {
            database.execSQL("ALTER TABLE `medications` ADD COLUMN `repeatRule` TEXT");
        }
    };

    // -------------------------------------------------------------------------
    // v12 → v13
    // -------------------------------------------------------------------------
    /** Tables whose records are synced; each gets {@code updatedAt}. */
    private static final String[] SYNCED_TABLES = {"medications", "vitals", "daily_health", "period_logs", "food_logs"};

    /**
     * Sync v2: every synced record gets {@code updatedAt} (when it last changed; the newer change wins)
     * and {@code pendingSync} (changed on this phone, not uploaded yet),
     * deletions waiting for upload go to {@code sync_deletions}, and queries that grow with time get
     * indexes. Existing records are stamped with the upgrade time, so they count as newer than the
     * backup they were uploaded to, as the phone's data effectively did before.
     */
    public static final Migration MIGRATION_12_13 = new Migration(12, 13) {
        @Override
        public void migrate(@NonNull SupportSQLiteDatabase database) {
            long now = System.currentTimeMillis();
            for (String table : SYNCED_TABLES) {
                database.execSQL("ALTER TABLE `" + table + "` ADD COLUMN `updatedAt` INTEGER NOT NULL DEFAULT 0");
                database.execSQL("ALTER TABLE `" + table + "` ADD COLUMN `pendingSync` INTEGER NOT NULL DEFAULT 0");
                // Everything already on the phone is uploaded once by the first sync after the upgrade.
                database.execSQL("UPDATE `" + table + "` SET `updatedAt` = " + now + ", `pendingSync` = 1");
            }
            database.execSQL("CREATE TABLE IF NOT EXISTS `sync_deletions` (`collection` TEXT NOT NULL, "
                    + "`docId` TEXT NOT NULL, `deletedAt` INTEGER NOT NULL, PRIMARY KEY(`collection`, `docId`))");
            database.execSQL("CREATE INDEX IF NOT EXISTS `index_vitals_type_timestamp` ON `vitals` (`type`, `timestamp`)");
            database.execSQL("CREATE INDEX IF NOT EXISTS `index_vitals_timestamp` ON `vitals` (`timestamp`)");
            database.execSQL("CREATE INDEX IF NOT EXISTS `index_food_logs_date` ON `food_logs` (`date`)");
            database.execSQL("CREATE INDEX IF NOT EXISTS `index_medication_history_medId` ON `medication_history` (`medId`)");
            database.execSQL("CREATE INDEX IF NOT EXISTS `index_medication_history_timestamp` ON `medication_history` (`timestamp`)");
        }
    };

    // -------------------------------------------------------------------------
    // v13 → v14
    // -------------------------------------------------------------------------
    /**
     * Dose history joins the cloud backup: each entry gets {@code syncId} (its id in the backup, the
     * same on every phone), {@code updatedAt} and {@code pendingSync}. Entries already on the phone
     * get an id made from their row and time, and are uploaded by the next backup.
     */
    public static final Migration MIGRATION_13_14 = new Migration(13, 14) {
        @Override
        public void migrate(@NonNull SupportSQLiteDatabase database) {
            database.execSQL("ALTER TABLE `medication_history` ADD COLUMN `syncId` TEXT NOT NULL DEFAULT ''");
            database.execSQL("ALTER TABLE `medication_history` ADD COLUMN `updatedAt` INTEGER NOT NULL DEFAULT 0");
            database.execSQL("ALTER TABLE `medication_history` ADD COLUMN `pendingSync` INTEGER NOT NULL DEFAULT 0");
            database.execSQL("UPDATE `medication_history` SET `syncId` = 'h' || `id` || '-' || `timestamp`, "
                    + "`updatedAt` = `timestamp`, `pendingSync` = 1");
            database.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_medication_history_syncId` "
                    + "ON `medication_history` (`syncId`)");
        }
    };

    /** A night's bedtime and wake-up time, and whether the person logged it themselves. */
    public static final Migration MIGRATION_14_15 = new Migration(14, 15) {
        @Override
        public void migrate(@NonNull SupportSQLiteDatabase database) {
            database.execSQL("ALTER TABLE `daily_health` ADD COLUMN `sleepStart` TEXT");
            database.execSQL("ALTER TABLE `daily_health` ADD COLUMN `sleepEnd` TEXT");
            database.execSQL("ALTER TABLE `daily_health` ADD COLUMN `sleepByUser` INTEGER NOT NULL DEFAULT 0");
        }
    };

    /**
     * Family members: a {@code people} table, and every health record says whose it is
     * ({@code personId}, empty for you, so everything already here stays yours). Day and cycle rows
     * were keyed by the date alone; they are rebuilt keyed by person and date, so someone else can
     * have the same day. Rows keep their sync state, so nothing is uploaded again.
     */
    public static final Migration MIGRATION_15_16 = new Migration(15, 16) {
        @Override
        public void migrate(@NonNull SupportSQLiteDatabase database) {
            for (String table : new String[]{"medications", "vitals", "medication_history"}) {
                database.execSQL("ALTER TABLE `" + table + "` ADD COLUMN `personId` TEXT NOT NULL DEFAULT ''");
            }
            database.execSQL("CREATE INDEX IF NOT EXISTS `index_medications_personId` ON `medications` (`personId`)");
            database.execSQL("CREATE INDEX IF NOT EXISTS `index_vitals_personId` ON `vitals` (`personId`)");

            database.execSQL("CREATE TABLE IF NOT EXISTS `daily_health_new` (`personId` TEXT NOT NULL DEFAULT '', "
                    + "`date` TEXT NOT NULL, `waterIntakeMl` INTEGER NOT NULL, `waterGoalMl` INTEGER NOT NULL, "
                    + "`stepCount` INTEGER NOT NULL, `sleepDuration` TEXT, `moodRating` INTEGER NOT NULL, "
                    + "`sleepStart` TEXT, `sleepEnd` TEXT, `sleepByUser` INTEGER NOT NULL DEFAULT 0, "
                    + "`updatedAt` INTEGER NOT NULL DEFAULT 0, `pendingSync` INTEGER NOT NULL DEFAULT 0, "
                    + "PRIMARY KEY(`personId`, `date`))");
            database.execSQL("INSERT INTO `daily_health_new` (`personId`, `date`, `waterIntakeMl`, `waterGoalMl`, "
                    + "`stepCount`, `sleepDuration`, `moodRating`, `sleepStart`, `sleepEnd`, `sleepByUser`, "
                    + "`updatedAt`, `pendingSync`) SELECT '', `date`, `waterIntakeMl`, `waterGoalMl`, `stepCount`, "
                    + "`sleepDuration`, `moodRating`, `sleepStart`, `sleepEnd`, `sleepByUser`, `updatedAt`, "
                    + "`pendingSync` FROM `daily_health`");
            database.execSQL("DROP TABLE `daily_health`");
            database.execSQL("ALTER TABLE `daily_health_new` RENAME TO `daily_health`");

            database.execSQL("CREATE TABLE IF NOT EXISTS `period_logs_new` (`personId` TEXT NOT NULL DEFAULT '', "
                    + "`date` TEXT NOT NULL, `isFlow` INTEGER NOT NULL, `flowIntensity` INTEGER NOT NULL, "
                    + "`symptoms` TEXT, `updatedAt` INTEGER NOT NULL DEFAULT 0, "
                    + "`pendingSync` INTEGER NOT NULL DEFAULT 0, PRIMARY KEY(`personId`, `date`))");
            database.execSQL("INSERT INTO `period_logs_new` (`personId`, `date`, `isFlow`, `flowIntensity`, "
                    + "`symptoms`, `updatedAt`, `pendingSync`) SELECT '', `date`, `isFlow`, `flowIntensity`, "
                    + "`symptoms`, `updatedAt`, `pendingSync` FROM `period_logs`");
            database.execSQL("DROP TABLE `period_logs`");
            database.execSQL("ALTER TABLE `period_logs_new` RENAME TO `period_logs`");

            database.execSQL("CREATE TABLE IF NOT EXISTS `people` (`id` TEXT NOT NULL, `name` TEXT NOT NULL, "
                    + "`relation` TEXT NOT NULL, `birthYear` INTEGER NOT NULL, `hue` TEXT NOT NULL, "
                    + "`tracks` TEXT NOT NULL DEFAULT 'Medicines,Water,Readings', "
                    + "`waterGoalMl` INTEGER NOT NULL DEFAULT 2000, `createdAt` INTEGER NOT NULL DEFAULT 0, `updatedAt` INTEGER NOT NULL DEFAULT 0, "
                    + "`pendingSync` INTEGER NOT NULL DEFAULT 0, PRIMARY KEY(`id`))");
        }
    };

    /** Fitness: workouts (gym and Health Connect), their sets, routines and your own exercises. */
    public static final Migration MIGRATION_16_17 = new Migration(16, 17) {
        @Override
        public void migrate(@NonNull SupportSQLiteDatabase database) {
            database.execSQL("CREATE TABLE IF NOT EXISTS `workouts` (`id` TEXT NOT NULL, `personId` TEXT NOT NULL DEFAULT '', "
                    + "`routineId` TEXT, `name` TEXT NOT NULL, `startedAt` INTEGER NOT NULL, `endedAt` INTEGER NOT NULL, "
                    + "`note` TEXT, `source` TEXT NOT NULL DEFAULT 'app', `activity` TEXT, `distanceM` REAL NOT NULL, "
                    + "`updatedAt` INTEGER NOT NULL DEFAULT 0, `pendingSync` INTEGER NOT NULL DEFAULT 0, PRIMARY KEY(`id`))");
            database.execSQL("CREATE INDEX IF NOT EXISTS `index_workouts_personId` ON `workouts` (`personId`)");
            database.execSQL("CREATE INDEX IF NOT EXISTS `index_workouts_startedAt` ON `workouts` (`startedAt`)");
            database.execSQL("CREATE TABLE IF NOT EXISTS `workout_sets` (`id` TEXT NOT NULL, `workoutId` TEXT NOT NULL, "
                    + "`personId` TEXT NOT NULL DEFAULT '', `exerciseId` TEXT NOT NULL, `exerciseName` TEXT NOT NULL, "
                    + "`position` INTEGER NOT NULL, `setIndex` INTEGER NOT NULL, `reps` INTEGER NOT NULL, `weightKg` REAL NOT NULL, "
                    + "`warmup` INTEGER NOT NULL, `done` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL DEFAULT 0, "
                    + "`pendingSync` INTEGER NOT NULL DEFAULT 0, PRIMARY KEY(`id`))");
            database.execSQL("CREATE INDEX IF NOT EXISTS `index_workout_sets_workoutId` ON `workout_sets` (`workoutId`)");
            database.execSQL("CREATE INDEX IF NOT EXISTS `index_workout_sets_exerciseId` ON `workout_sets` (`exerciseId`)");
            database.execSQL("CREATE INDEX IF NOT EXISTS `index_workout_sets_personId` ON `workout_sets` (`personId`)");
            database.execSQL("CREATE TABLE IF NOT EXISTS `routines` (`id` TEXT NOT NULL, `personId` TEXT NOT NULL DEFAULT '', "
                    + "`name` TEXT NOT NULL, `steps` TEXT NOT NULL DEFAULT '', `createdAt` INTEGER NOT NULL DEFAULT 0, "
                    + "`updatedAt` INTEGER NOT NULL DEFAULT 0, `pendingSync` INTEGER NOT NULL DEFAULT 0, PRIMARY KEY(`id`))");
            database.execSQL("CREATE INDEX IF NOT EXISTS `index_routines_personId` ON `routines` (`personId`)");
            database.execSQL("CREATE TABLE IF NOT EXISTS `exercises` (`id` TEXT NOT NULL, `name` TEXT NOT NULL, "
                    + "`muscle` TEXT NOT NULL, `equipment` TEXT NOT NULL DEFAULT 'Other', `updatedAt` INTEGER NOT NULL DEFAULT 0, "
                    + "`pendingSync` INTEGER NOT NULL DEFAULT 0, PRIMARY KEY(`id`))");
        }
    };
}
