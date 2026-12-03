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
}
