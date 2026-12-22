package com.timelogger.studyday;

import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;

import static org.junit.jupiter.api.Assertions.*;

public class StudyDayServiceTest {

    @Test
    void sleepRecommendationMatchesAllReferenceExamples() {
        assertEquals(LocalTime.of(2, 0), StudyDayService.recommendBoundary(LocalTime.of(22, 0), LocalTime.of(6, 0)));
        assertEquals(LocalTime.of(4, 0), StudyDayService.recommendBoundary(LocalTime.of(0, 0), LocalTime.of(8, 0)));
        assertEquals(LocalTime.of(6, 0), StudyDayService.recommendBoundary(LocalTime.of(2, 0), LocalTime.of(10, 0)));
        assertEquals(LocalTime.of(7, 0), StudyDayService.recommendBoundary(LocalTime.of(3, 0), LocalTime.of(11, 0)));
        assertEquals(LocalTime.of(8, 0), StudyDayService.recommendBoundary(LocalTime.of(4, 0), LocalTime.of(12, 0)));
        assertEquals(LocalTime.of(12, 0), StudyDayService.recommendBoundary(LocalTime.of(8, 0), LocalTime.of(16, 0)));
        assertEquals(LocalTime.of(3, 30), StudyDayService.recommendBoundary(LocalTime.of(23, 30), LocalTime.of(7, 30)));
    }

    @Test
    void identicalBedtimeAndWakeTimeRejected() {
        assertThrows(IllegalArgumentException.class,
            () -> StudyDayService.recommendBoundary(LocalTime.of(3, 0), LocalTime.of(3, 0)));
    }

    @Test
    void boundaryMappingHalfOpenIntervalsAndCalendarTransitions() {
        LocalTime boundary = LocalTime.of(7, 0);

        // Immediately before 07:00 belongs to previous study day
        assertEquals(LocalDate.of(2026, 12, 21),
            StudyDayService.getStudyDate(LocalDateTime.of(2026, 12, 22, 6, 59, 59), boundary));
        // Exactly at 07:00 belongs to new study day
        assertEquals(LocalDate.of(2026, 12, 22),
            StudyDayService.getStudyDate(LocalDateTime.of(2026, 12, 22, 7, 0, 0), boundary));
        // Immediately after 07:00 belongs to new study day
        assertEquals(LocalDate.of(2026, 12, 22),
            StudyDayService.getStudyDate(LocalDateTime.of(2026, 12, 22, 7, 0, 1), boundary));

        // Minute-level custom boundary 05:37
        LocalTime minBoundary = LocalTime.of(5, 37);
        assertEquals(LocalDate.of(2026, 12, 31),
            StudyDayService.getStudyDate(LocalDateTime.of(2027, 1, 1, 5, 36), minBoundary));
        assertEquals(LocalDate.of(2027, 1, 1),
            StudyDayService.getStudyDate(LocalDateTime.of(2027, 1, 1, 5, 37), minBoundary));

        // Leap year transition (2024-02-29 -> 2024-03-01)
        assertEquals(LocalDate.of(2024, 2, 29),
            StudyDayService.getStudyDate(LocalDateTime.of(2024, 3, 1, 2, 15), boundary));
    }

    @Test
    void periodResolutionUsesLogicalStudyDate() {
        // 2026-12-23 02:00 IST -> still study date 2026-12-22 when boundary is 07:00
        ZoneId ist = ZoneId.of("Asia/Kolkata");
        Clock fixedClock = Clock.fixed(
            LocalDateTime.of(2026, 12, 23, 2, 0).atZone(ist).toInstant(),
            ist
        );
        StudyDayPreferences prefs = new StudyDayPreferences(
            1, StudyDayMode.ADAPTIVE, LocalTime.of(3, 0), LocalTime.of(11, 0), LocalTime.of(7, 0), true
        );
        StudyDayService sds = new StudyDayService(prefs, fixedClock);

        assertEquals(LocalDate.of(2026, 12, 22), sds.getCurrentStudyDate());

        StudyDayRange today = sds.resolvePeriod("Today");
        assertEquals(LocalDate.of(2026, 12, 22), today.getStartStudyDate());
        assertEquals(LocalDate.of(2026, 12, 22), today.getEndStudyDate());
        assertEquals(LocalDateTime.of(2026, 12, 22, 7, 0), today.getStartTimestamp());
        assertEquals(LocalDateTime.of(2026, 12, 23, 7, 0), today.getEndTimestamp());

        StudyDayRange prevWeek = sds.resolvePeriod("Previous Completed Week");
        // 2026-12-22 is Tuesday; previous completed week is Mon 2026-12-14 to Sun 2026-12-20
        assertEquals(LocalDate.of(2026, 12, 14), prevWeek.getStartStudyDate());
        assertEquals(LocalDate.of(2026, 12, 20), prevWeek.getEndStudyDate());
    }

    @Test
    void dstTransitionsAccountedForWhenZoneProvided() {
        ZoneId ny = ZoneId.of("America/New_York");
        // Spring forward 2026-03-08 02:00 -> 03:00 (23-hour day)
        long springSec = StudyDayService.getElapsedSeconds(
            LocalDateTime.of(2026, 3, 8, 7, 0),
            LocalDateTime.of(2026, 3, 9, 7, 0),
            ny
        );
        assertEquals(24 * 3600, springSec); // 07:00 is after 02:00 transition

        long acrossSpring = StudyDayService.getElapsedSeconds(
            LocalDateTime.of(2026, 3, 8, 0, 0),
            LocalDateTime.of(2026, 3, 9, 0, 0),
            ny
        );
        assertEquals(23 * 3600, acrossSpring);

        // Fall back 2026-11-01 02:00 -> 01:00 (25-hour day)
        long acrossFall = StudyDayService.getElapsedSeconds(
            LocalDateTime.of(2026, 11, 1, 0, 0),
            LocalDateTime.of(2026, 11, 2, 0, 0),
            ny
        );
        assertEquals(25 * 3600, acrossFall);
    }
}
