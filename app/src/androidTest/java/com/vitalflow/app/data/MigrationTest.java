package com.vitalflow.app.data;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.database.Cursor;

import androidx.room.testing.MigrationTestHelper;
import androidx.sqlite.db.SupportSQLiteDatabase;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;

/**
 * Upgrades a database created with an older schema and checks Room accepts the result (it compares
 * every table against the exported schema in app/schemas) and that existing rows survive.
 */
@RunWith(AndroidJUnit4.class)
public class MigrationTest {

    private static final String DB = "migration-test";

    @Rule
    public final MigrationTestHelper helper =
            new MigrationTestHelper(InstrumentationRegistry.getInstrumentation(), AppDatabase.class);

    @Test
    public void from10To11_keepsMedicationsAndAddsEmptyDoseTimes() throws Exception {
        try (SupportSQLiteDatabase db = helper.createDatabase(DB, 10)) {
            insertMedication(db);
        }

        SupportSQLiteDatabase db = helper.runMigrationsAndValidate(DB, 11, true, Migrations.MIGRATION_10_11);

        try (Cursor c = db.query("SELECT name, time, frequencyPerDay, doseTimes FROM medications WHERE id = 'm1'")) {
            assertTrue(c.moveToFirst());
            assertEquals("Metformin", c.getString(0));
            assertEquals("08:00 AM", c.getString(1));
            assertEquals(2, c.getInt(2));
            assertNull(c.getString(3)); // filled in later by StoredDateRepairJob
        }
    }

    @Test
    public void from11To12_addsAnEmptyRepeatRule() throws Exception {
        try (SupportSQLiteDatabase db = helper.createDatabase(DB, 11)) {
            insertMedication(db);
        }

        SupportSQLiteDatabase db = helper.runMigrationsAndValidate(DB, 12, true, Migrations.MIGRATION_11_12);

        try (Cursor c = db.query("SELECT name, repeatRule FROM medications WHERE id = 'm1'")) {
            assertTrue(c.moveToFirst());
            assertEquals("Metformin", c.getString(0));
            assertNull(c.getString(1)); // null: the days of the week decide, as before
        }
    }

    @Test
    public void from12To13_stampsExistingRecordsAndAddsTheDeletionLog() throws Exception {
        long before = System.currentTimeMillis();
        try (SupportSQLiteDatabase db = helper.createDatabase(DB, 12)) {
            insertMedication(db);
            db.execSQL("INSERT INTO daily_health (date, waterIntakeMl, waterGoalMl, stepCount, sleepDuration, moodRating) "
                    + "VALUES ('2026-12-01', 750, 2000, 1234, '7h 0m', 3)");
        }

        SupportSQLiteDatabase db = helper.runMigrationsAndValidate(DB, 13, true, Migrations.MIGRATION_12_13);

        try (Cursor c = db.query("SELECT updatedAt, pendingSync FROM medications WHERE id = 'm1'")) {
            assertTrue(c.moveToFirst());
            assertTrue("existing records count as changed at the upgrade", c.getLong(0) >= before);
            assertEquals("and are uploaded by the first sync", 1, c.getInt(1));
        }
        try (Cursor c = db.query("SELECT waterIntakeMl, updatedAt FROM daily_health WHERE date = '2026-12-01'")) {
            assertTrue(c.moveToFirst());
            assertEquals(750, c.getInt(0));
            assertTrue(c.getLong(1) >= before);
        }
        try (Cursor c = db.query("SELECT COUNT(*) FROM sync_deletions")) {
            assertTrue(c.moveToFirst());
            assertEquals(0, c.getInt(0));
        }
    }

    @Test
    public void from13To14_givesDoseHistoryBackupIds() throws Exception {
        try (SupportSQLiteDatabase db = helper.createDatabase(DB, 13)) {
            db.execSQL("INSERT INTO medication_history (id, medId, medName, action, timestamp) "
                    + "VALUES (1, 'm1', 'Metformin', 'TAKEN', 1000), (2, 'm1', 'Metformin', 'SKIPPED', 2000)");
        }

        SupportSQLiteDatabase db = helper.runMigrationsAndValidate(DB, 14, true, Migrations.MIGRATION_13_14);

        try (Cursor c = db.query("SELECT syncId, updatedAt, pendingSync FROM medication_history ORDER BY id")) {
            assertTrue(c.moveToFirst());
            assertEquals("h1-1000", c.getString(0));
            assertEquals(1000, c.getLong(1));
            assertEquals("uploaded by the next backup", 1, c.getInt(2));
            assertTrue(c.moveToNext());
            assertEquals("h2-2000", c.getString(0));
        }
    }

    @Test
    public void from14To15_keepsDaysAndAddsSleepTimes() throws Exception {
        try (SupportSQLiteDatabase db = helper.createDatabase(DB, 14)) {
            db.execSQL("INSERT INTO daily_health (date, waterIntakeMl, waterGoalMl, stepCount, sleepDuration, moodRating, "
                    + "updatedAt, pendingSync) VALUES ('2026-12-26', 500, 2500, 6400, '7h 30m', 4, 1, 0)");
        }

        SupportSQLiteDatabase db = helper.runMigrationsAndValidate(DB, 15, true, Migrations.MIGRATION_14_15);

        try (Cursor c = db.query("SELECT sleepDuration, sleepStart, sleepEnd, sleepByUser FROM daily_health")) {
            assertTrue(c.moveToFirst());
            assertEquals("7h 30m", c.getString(0));
            assertTrue(c.isNull(1));
            assertTrue(c.isNull(2));
            assertEquals("Health Connect may still update it", 0, c.getInt(3));
        }
    }

    @Test
    public void from9To15_runsEveryStep() throws Exception {
        try (SupportSQLiteDatabase db = helper.createDatabase(DB, 9)) {
            insertMedication(db);
        }

        SupportSQLiteDatabase db = helper.runMigrationsAndValidate(DB, 15, true,
                Migrations.MIGRATION_9_10, Migrations.MIGRATION_10_11, Migrations.MIGRATION_11_12,
                Migrations.MIGRATION_12_13, Migrations.MIGRATION_13_14, Migrations.MIGRATION_14_15);

        try (Cursor c = db.query("SELECT COUNT(*) FROM medications")) {
            assertTrue(c.moveToFirst());
            assertEquals(1, c.getInt(0));
        }
    }

    private static void insertMedication(SupportSQLiteDatabase db) {
        db.execSQL("INSERT INTO medications (id, name, dosage, type, time, frequencyPerDay, timesTakenToday, "
                + "startDate, endDate, selectedDays, pillsLeft, status, lastActionDate) VALUES "
                + "('m1', 'Metformin', '500mg', 'Pill', '08:00 AM', 2, 0, '2026-11-01', 'Forever', "
                + "'Everyday', 30, 'PENDING', '2026-12-01')");
    }
}
