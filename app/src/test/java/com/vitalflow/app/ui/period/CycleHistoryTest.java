package com.vitalflow.app.ui.period;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

public class CycleHistoryTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 12, 27);

    /** Starts given oldest first; each lasts 5 days. Returned newest first, like CyclePrediction.cycles. */
    private static List<CyclePrediction.Cycle> cycles(LocalDate... starts) {
        List<CyclePrediction.Cycle> out = new ArrayList<>();
        for (int i = starts.length - 1; i >= 0; i--) {
            // As CyclePrediction: days since the previous start (0 for the first).
            int length = i > 0 ? (int) java.time.temporal.ChronoUnit.DAYS.between(starts[i - 1], starts[i]) : 0;
            out.add(new CyclePrediction.Cycle(starts[i], starts[i].plusDays(4), 5, length));
        }
        return out;
    }

    @Test
    public void hidden_untilTwoFullCycles() {
        CycleHistory one = CycleHistory.of(cycles(LocalDate.of(2026, 11, 25), LocalDate.of(2026, 12, 21)), TODAY);
        assertFalse(one.enough());
        assertEquals(1, one.finished().size());
        assertEquals(1, one.progress());

        CycleHistory two = CycleHistory.of(cycles(LocalDate.of(2026, 10, 28), LocalDate.of(2026, 11, 25),
                LocalDate.of(2026, 12, 21)), TODAY);
        assertTrue(two.enough());
        assertFalse("the trend needs three", two.trendReady());
    }

    @Test
    public void rows_newestFirst_withTheCurrentCycleOnTop() {
        CycleHistory h = CycleHistory.of(cycles(LocalDate.of(2026, 7, 31), LocalDate.of(2026, 9, 3),
                LocalDate.of(2026, 10, 1), LocalDate.of(2026, 10, 28), LocalDate.of(2026, 11, 25),
                LocalDate.of(2026, 12, 21)), TODAY);
        assertTrue(h.trendReady());
        assertNotNull(h.current());
        assertEquals(LocalDate.of(2026, 12, 21), h.current().start());
        assertEquals(7, h.current().day());

        List<CycleLengths.Bar> rows = h.newestFirst();
        assertEquals(LocalDate.of(2026, 11, 25), rows.get(0).start());
        assertEquals(26, rows.get(0).lengthDays());
        assertEquals(34, rows.get(rows.size() - 1).lengthDays());
        assertEquals(5, rows.get(0).periodDays());
    }

    @Test
    public void usualRange_andTheCyclesThatDiffer() {
        CycleHistory h = CycleHistory.of(cycles(LocalDate.of(2026, 7, 31), LocalDate.of(2026, 9, 3),
                LocalDate.of(2026, 10, 1), LocalDate.of(2026, 10, 28), LocalDate.of(2026, 11, 25),
                LocalDate.of(2026, 12, 21)), TODAY);
        // 34, 28, 27, 28, 26: without the shortest and longest, 27–28; average 29 (rounded).
        assertEquals(29, h.average());
        assertEquals(27, h.usualLow());
        assertEquals(28, h.usualHigh());
        assertTrue("34 days is well past the usual", h.differs(34));
        assertFalse("within two days of it", h.differs(30));
        assertFalse(h.differs(26));
    }

    @Test
    public void aFewCycles_useTheirFullSpread() {
        CycleHistory h = CycleHistory.of(cycles(LocalDate.of(2026, 10, 28), LocalDate.of(2026, 11, 25),
                LocalDate.of(2026, 12, 21)), TODAY);
        assertEquals(26, h.usualLow());
        assertEquals(28, h.usualHigh());
    }

    @Test
    public void nothingLogged_isEmpty() {
        CycleHistory h = CycleHistory.of(new ArrayList<>(), TODAY);
        assertFalse(h.enough());
        assertNull(h.current());
        assertEquals(0, h.progress());
    }
}
