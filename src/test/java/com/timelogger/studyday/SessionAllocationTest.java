package com.timelogger.studyday;

import com.timelogger.SessionRecord;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

public class SessionAllocationTest {

    @Test
    void manualAcceptanceScenarioProducesExactTotals() {
        LocalTime boundary = StudyDayService.recommendBoundary(LocalTime.of(3, 0), LocalTime.of(11, 0));
        assertEquals(LocalTime.of(7, 0), boundary);

        List<SessionRecord> sessions = List.of(
            new SessionRecord(SessionRecord.SessionType.STOPWATCH, "Math",
                LocalDateTime.of(2026, 12, 22, 0, 0), LocalDateTime.of(2026, 12, 22, 2, 0), 7200),
            new SessionRecord(SessionRecord.SessionType.STOPWATCH, "OS",
                LocalDateTime.of(2026, 12, 22, 10, 0), LocalDateTime.of(2026, 12, 22, 12, 0), 7200),
            new SessionRecord(SessionRecord.SessionType.STOPWATCH, "DBMS",
                LocalDateTime.of(2026, 12, 22, 18, 0), LocalDateTime.of(2026, 12, 22, 20, 0), 7200),
            new SessionRecord(SessionRecord.SessionType.STOPWATCH, "CN",
                LocalDateTime.of(2026, 12, 22, 23, 0), LocalDateTime.of(2026, 12, 22, 23, 30), 1800),
            new SessionRecord(SessionRecord.SessionType.STOPWATCH, "COA",
                LocalDateTime.of(2026, 12, 23, 1, 0), LocalDateTime.of(2026, 12, 23, 3, 0), 7200),
            new SessionRecord(SessionRecord.SessionType.STOPWATCH, "Algo",
                LocalDateTime.of(2026, 12, 23, 6, 30), LocalDateTime.of(2026, 12, 23, 7, 30), 3600)
        );

        Map<LocalDate, Long> adaptiveTotals = StudyDayService.aggregateByStudyDay(sessions, boundary);
        assertEquals(2 * 3600L, adaptiveTotals.get(LocalDate.of(2026, 12, 21)));
        assertEquals(7 * 3600L, adaptiveTotals.get(LocalDate.of(2026, 12, 22)));
        assertEquals(30 * 60L, adaptiveTotals.get(LocalDate.of(2026, 12, 23)));

        // Switch back to Calendar Day (00:00): original sessions regrouped, total duration conserved
        Map<LocalDate, Long> calendarTotals = StudyDayService.aggregateByStudyDay(sessions, LocalTime.MIDNIGHT);
        assertEquals(23400L, calendarTotals.get(LocalDate.of(2026, 12, 22)));
        assertEquals(10800L, calendarTotals.get(LocalDate.of(2026, 12, 23)));
        assertEquals(34200L, calendarTotals.values().stream().mapToLong(Long::longValue).sum());
    }

    @Test
    void proportionalAllocationConservesActiveSecondsAndDoesNotDuplicateQuestions() {
        // 06:30 to 07:30 wall (60 min), 40 min active (2400s), 15 questions solved
        SessionRecord pausedCross = new SessionRecord(
            SessionRecord.SessionType.STOPWATCH,
            "Algo",
            LocalDateTime.of(2026, 12, 23, 6, 30),
            LocalDateTime.of(2026, 12, 23, 7, 30),
            2400,
            "Questions: PYQ (Solved: 15)",
            2,
            15
        );

        List<SessionAllocation> allocs = StudyDayService.allocateSession(pausedCross, LocalTime.of(7, 0));
        assertEquals(2, allocs.size());

        assertEquals(LocalDate.of(2026, 12, 22), allocs.get(0).getStudyDate());
        assertEquals(1200L, allocs.get(0).getAllocatedActiveSeconds());
        assertTrue(allocs.get(0).isEstimated());
        assertFalse(allocs.get(0).isAttributesDiscreteMetrics());
        assertEquals(0, allocs.get(0).getAttributedQuestionsSolved());

        assertEquals(LocalDate.of(2026, 12, 23), allocs.get(1).getStudyDate());
        assertEquals(1200L, allocs.get(1).getAllocatedActiveSeconds());
        assertTrue(allocs.get(1).isEstimated());
        assertTrue(allocs.get(1).isAttributesDiscreteMetrics());
        assertEquals(15, allocs.get(1).getAttributedQuestionsSolved());
    }

    @Test
    void oddSecondRemainderAndMultiDayConservation() {
        // 101 seconds across 3 study days -> sum must remain 101
        SessionRecord multi = new SessionRecord(
            SessionRecord.SessionType.STOPWATCH,
            "Math",
            LocalDateTime.of(2026, 12, 20, 23, 0),
            LocalDateTime.of(2026, 12, 22, 8, 0),
            101
        );
        List<SessionAllocation> allocs = StudyDayService.allocateSession(multi, LocalTime.of(7, 0));
        assertEquals(3, allocs.size());
        long sum = allocs.stream().mapToLong(SessionAllocation::getAllocatedActiveSeconds).sum();
        assertEquals(101L, sum);
    }
}
