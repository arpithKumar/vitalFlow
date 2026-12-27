package com.vitalflow.app.data;

import com.vitalflow.app.data.people.Person;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import androidx.room.Room;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import com.vitalflow.app.data.dao.AppDao;
import com.vitalflow.app.data.entity.DailyHealth;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

/**
 * Health Connect updates only steps and sleep in today's row, in one statement each, so water,
 * mood or a goal saved while the import waited for Health Connect are never overwritten.
 */
@RunWith(AndroidJUnit4.class)
public class HealthConnectDayUpdateTest {

    private static final String DAY = "2026-12-04";

    private AppDatabase db;
    private AppDao dao;

    @Before
    public void open() {
        db = Room.inMemoryDatabaseBuilder(InstrumentationRegistry.getInstrumentation().getTargetContext(),
                AppDatabase.class).allowMainThreadQueries().build();
        dao = db.appDao();
    }

    @After
    public void close() {
        db.close();
    }

    private DailyHealth day() {
        return dao.getDailyHealthSync(Person.YOU, DAY).blockingGet();
    }

    @Test
    public void keepsWhatTheUserSaved_andChangesOnlyStepsAndSleep() {
        dao.insertDailyHealth(new DailyHealth(DAY, 500, 2500, 100, "0h 0m", 4)).blockingAwait();
        // Water logged while Health Connect was being read:
        DailyHealth meanwhile = day();
        meanwhile.setWaterIntakeMl(750);
        dao.insertDailyHealth(meanwhile).blockingAwait();

        dao.applyHealthConnect(DAY, 2000L, "7h 10m", 2000, 123_000L).blockingAwait();

        DailyHealth after = day();
        assertEquals(750, after.getWaterIntakeMl());
        assertEquals(2500, after.getWaterGoalMl());
        assertEquals(4, after.getMoodRating());
        assertEquals(2000, after.getStepCount());
        assertEquals("7h 10m", after.getSleepDuration());
        assertEquals(123_000L, after.getUpdatedAt());
        assertTrue(after.isPendingSync());
    }

    @Test
    public void stepsOnlyGoUp_andAnEmptySleepIsIgnored() {
        dao.insertDailyHealth(new DailyHealth(DAY, 0, 2000, 5000, "6h 0m", 0)).blockingAwait();
        dao.applyHealthConnect(DAY, 1200L, "0h 0m", 2000, 1L).blockingAwait();
        DailyHealth after = day();
        assertEquals(5000, after.getStepCount());
        assertEquals("6h 0m", after.getSleepDuration());
    }

    @Test
    public void noRowYet_oneIsCreated() {
        dao.applyHealthConnect(DAY, 300L, null, 2000, 5L).blockingAwait();
        DailyHealth after = day();
        assertEquals(300, after.getStepCount());
        assertEquals(0, after.getWaterIntakeMl());
        assertTrue(after.isPendingSync());
    }

    // --- Widget buttons: one statement each, so quick taps and other screens' saves add up ---

    @Test
    public void addWater_twoQuickTaps_bothCount_andTheRestIsKept() {
        dao.insertDailyHealth(new DailyHealth(DAY, 0, 2500, 800, "6h 0m", 2)).blockingAwait();
        dao.addWater(Person.YOU, DAY, 250, 2000, 1L).blockingAwait();
        dao.addWater(Person.YOU, DAY, 250, 2000, 2L).blockingAwait();
        DailyHealth after = day();
        assertEquals(500, after.getWaterIntakeMl());
        assertEquals(800, after.getStepCount());
        assertEquals(2, after.getMoodRating());
        assertEquals(2L, after.getUpdatedAt());
        assertTrue(after.isPendingSync());
    }

    @Test
    public void resetWater_andMood_changeOnlyTheirColumn() {
        dao.insertDailyHealth(new DailyHealth(DAY, 1000, 2000, 300, "7h 0m", 1)).blockingAwait();
        dao.resetWater(Person.YOU, DAY, 2000, 1L).blockingAwait();
        dao.setMood(Person.YOU, DAY, 5, 2000, 2L).blockingAwait();
        DailyHealth after = day();
        assertEquals(0, after.getWaterIntakeMl());
        assertEquals(5, after.getMoodRating());
        assertEquals(300, after.getStepCount());
        assertEquals("7h 0m", after.getSleepDuration());
    }

    @Test
    public void widgetButtons_onANewDay_createTheRow() {
        dao.addWater(Person.YOU, DAY, 250, 2000, 1L).blockingAwait();
        assertEquals(250, day().getWaterIntakeMl());
        assertEquals("0h 0m", day().getSleepDuration());
    }

    // --- Family members: their days share dates with yours but never mix ---

    @Test
    public void someoneElsesDay_isSeparate_andHealthConnectNeverTouchesIt() {
        dao.addWater(Person.YOU, DAY, 250, 2000, 1L).blockingAwait();
        dao.addWater("mum", DAY, 500, 1500, 2L).blockingAwait();
        dao.applyHealthConnect(DAY, 4000L, "7h 0m", 2000, 3L).blockingAwait();

        DailyHealth mine = day();
        DailyHealth hers = dao.getDailyHealthSync("mum", DAY).blockingGet();
        assertEquals(250, mine.getWaterIntakeMl());
        assertEquals(4000, mine.getStepCount());
        assertEquals(500, hers.getWaterIntakeMl());
        assertEquals(1500, hers.getWaterGoalMl());
        assertEquals("phone steps stay yours", 0, hers.getStepCount());
        assertEquals("0h 0m", hers.getSleepDuration());
    }
}
