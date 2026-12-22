package com.timelogger.studyday;

import com.timelogger.SessionRecord;

import java.time.Clock;
import java.time.DayOfWeek;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Centralised, deterministic engine for Adaptive Study Day calculations,
 * reporting period resolution, and cross-boundary session allocation.
 */
public class StudyDayService {
    private static final DateTimeFormatter AM_PM_FMT = DateTimeFormatter.ofPattern("hh:mm a", Locale.US);

    private final Clock clock;
    private volatile StudyDayPreferences preferences;

    public StudyDayService() {
        this(StudyDayPreferences.defaults(), Clock.systemDefaultZone());
    }

    public StudyDayService(StudyDayPreferences preferences) {
        this(preferences, Clock.systemDefaultZone());
    }

    public StudyDayService(StudyDayPreferences preferences, Clock clock) {
        this.preferences = preferences != null ? preferences : StudyDayPreferences.defaults();
        this.clock = clock != null ? clock : Clock.systemDefaultZone();
    }

    public StudyDayPreferences getPreferences() {
        return preferences;
    }

    public void setPreferences(StudyDayPreferences preferences) {
        this.preferences = preferences != null ? preferences : StudyDayPreferences.defaults();
    }

    public Clock getClock() {
        return clock;
    }

    public ZoneId getZone() {
        return clock.getZone();
    }

    public LocalTime getEffectiveBoundary() {
        return preferences.getEffectiveBoundary();
    }

    /**
     * Calculates recommended boundary as the midpoint of the sleep window.
     */
    public static LocalTime recommendBoundary(LocalTime bedtime, LocalTime wakeTime) {
        if (bedtime == null || wakeTime == null) {
            throw new IllegalArgumentException("Bedtime and wake-up time are required.");
        }
        int bedMin = bedtime.getHour() * 60 + bedtime.getMinute();
        int wakeMin = wakeTime.getHour() * 60 + wakeTime.getMinute();
        if (bedMin == wakeMin) {
            throw new IllegalArgumentException("Bedtime and wake-up time cannot be identical.");
        }
        int sleepDuration = (wakeMin - bedMin + 1440) % 1440;
        int boundaryMin = (bedMin + (sleepDuration / 2)) % 1440;
        return LocalTime.of(boundaryMin / 60, boundaryMin % 60);
    }

    public static int toMinutes(LocalTime time) {
        if (time == null) return 0;
        return time.getHour() * 60 + time.getMinute();
    }

    public LocalDate getStudyDate(LocalDateTime timestamp) {
        return getStudyDate(timestamp, getEffectiveBoundary());
    }

    public static LocalDate getStudyDate(LocalDateTime timestamp, LocalTime boundary) {
        if (timestamp == null) {
            return LocalDate.now();
        }
        int boundaryMinutes = toMinutes(boundary);
        return timestamp.minusMinutes(boundaryMinutes).toLocalDate();
    }

    public LocalDate getCurrentStudyDate() {
        return getStudyDate(LocalDateTime.now(clock), getEffectiveBoundary());
    }

    public LocalDate getCurrentStudyDate(LocalTime boundary) {
        return getStudyDate(LocalDateTime.now(clock), boundary);
    }

    public LocalDateTime getDayStart(LocalDate studyDate) {
        return getDayStart(studyDate, getEffectiveBoundary());
    }

    public static LocalDateTime getDayStart(LocalDate studyDate, LocalTime boundary) {
        LocalTime b = boundary != null ? boundary : LocalTime.MIDNIGHT;
        return studyDate.atTime(b);
    }

    public LocalDateTime getDayEnd(LocalDate studyDate) {
        return getDayEnd(studyDate, getEffectiveBoundary());
    }

    public static LocalDateTime getDayEnd(LocalDate studyDate, LocalTime boundary) {
        LocalTime b = boundary != null ? boundary : LocalTime.MIDNIGHT;
        return studyDate.plusDays(1).atTime(b);
    }

    /**
     * Computes actual elapsed seconds between two local timestamps in a given ZoneId,
     * accounting for DST transitions when zone rules apply.
     */
    public static long getElapsedSeconds(LocalDateTime start, LocalDateTime end, ZoneId zone) {
        if (start == null || end == null || !end.isAfter(start)) {
            return 0L;
        }
        ZoneId z = zone != null ? zone : ZoneId.systemDefault();
        ZonedDateTime zs = start.atZone(z);
        ZonedDateTime ze = end.atZone(z);
        long sec = Duration.between(zs, ze).getSeconds();
        return Math.max(0L, sec);
    }

    public StudyDayRange resolveSingleDay(LocalDate studyDate) {
        LocalTime b = getEffectiveBoundary();
        return new StudyDayRange(
            studyDate.toString(),
            studyDate,
            studyDate,
            getDayStart(studyDate, b),
            getDayEnd(studyDate, b),
            b,
            false
        );
    }

    public StudyDayRange resolveDateRange(String label, LocalDate startStudyDate, LocalDate endStudyDate) {
        LocalTime b = getEffectiveBoundary();
        if (startStudyDate == null || endStudyDate == null) {
            return new StudyDayRange(label != null ? label : "All Time", null, null, null, null, b, true);
        }
        LocalDate s = startStudyDate.isAfter(endStudyDate) ? endStudyDate : startStudyDate;
        LocalDate e = startStudyDate.isAfter(endStudyDate) ? startStudyDate : endStudyDate;
        return new StudyDayRange(
            label != null ? label : "Custom",
            s,
            e,
            getDayStart(s, b),
            getDayEnd(e, b),
            b,
            false
        );
    }

    public StudyDayRange resolvePeriod(String period) {
        return resolvePeriod(period, null, null);
    }

    public StudyDayRange resolvePeriod(String period, LocalDate customStart, LocalDate customEnd) {
        LocalDate today = getCurrentStudyDate();
        LocalTime b = getEffectiveBoundary();
        String p = period != null ? period.trim() : "Today";

        switch (p) {
            case "Today":
                return resolveDateRange("Today", today, today);
            case "Yesterday":
                LocalDate yest = today.minusDays(1);
                return resolveDateRange("Yesterday", yest, yest);
            case "This Week":
                LocalDate mon = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
                return resolveDateRange("This Week", mon, today);
            case "Last 7 Days":
                return resolveDateRange("Last 7 Days", today.minusDays(6), today);
            case "Previous Completed Week":
            case "Completed Week":
                LocalDate thisMonday = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
                LocalDate prevMonday = thisMonday.minusWeeks(1);
                LocalDate prevSunday = thisMonday.minusDays(1);
                return resolveDateRange("Previous Completed Week", prevMonday, prevSunday);
            case "This Month":
                return resolveDateRange("This Month", today.withDayOfMonth(1), today);
            case "Last 30 Days":
                return resolveDateRange("Last 30 Days", today.minusDays(29), today);
            case "Previous Completed Month":
            case "Completed Month":
                LocalDate firstOfThisMonth = today.withDayOfMonth(1);
                LocalDate lastOfPrevMonth = firstOfThisMonth.minusDays(1);
                LocalDate firstOfPrevMonth = lastOfPrevMonth.withDayOfMonth(1);
                return resolveDateRange("Previous Completed Month", firstOfPrevMonth, lastOfPrevMonth);
            case "Custom":
            case "Custom Range":
            case "Custom Range...":
                LocalDate s = customStart != null ? customStart : today.minusDays(6);
                LocalDate e = customEnd != null ? customEnd : today;
                return resolveDateRange("Custom", s, e);
            case "All Time":
                return new StudyDayRange("All Time", null, null, null, null, b, true);
            default:
                return resolveDateRange(p, today, today);
        }
    }

    /**
     * Splits a SessionRecord across logical study days without modifying the original record.
     * Uses deterministic proportional wall-clock allocation with Hamilton largest-remainder
     * integer distribution so the sum of allocated active seconds equals the original duration.
     * Discrete metrics (questions, tests, pauses) are attributed exclusively to the final non-empty slice.
     */
    public List<SessionAllocation> allocateSession(SessionRecord session) {
        return allocateSession(session, getEffectiveBoundary());
    }

    public static List<SessionAllocation> allocateSession(SessionRecord session, LocalTime boundary) {
        if (session == null) {
            return Collections.emptyList();
        }
        LocalTime b = boundary != null ? boundary : LocalTime.MIDNIGHT;
        LocalDateTime start = session.getStartTime();
        LocalDateTime end = session.getEndTime();
        long activeSeconds = Math.max(0L, session.getDurationSeconds());
        int questions = Math.max(0, session.getQuestionsSolved());

        if (start == null) {
            return Collections.emptyList();
        }

        // Handle zero-duration or malformed/reversed timestamps safely
        if (end == null || !end.isAfter(start)) {
            LocalDate sd = getStudyDate(start, b);
            boolean estimated = activeSeconds > 0 && (end == null || end.isBefore(start));
            return Collections.singletonList(new SessionAllocation(
                session, sd, start, end != null ? end : start,
                activeSeconds, 0L, questions, true, estimated
            ));
        }

        LocalDate firstDate = getStudyDate(start, b);
        LocalDate lastDate = getStudyDate(end.minusNanos(1), b);

        // Entire session fits within one logical study day
        if (firstDate.equals(lastDate)) {
            long wallSeconds = Math.max(0L, Duration.between(start, end).getSeconds());
            long breakSeconds = Math.max(0L, wallSeconds - activeSeconds);
            return Collections.singletonList(new SessionAllocation(
                session, firstDate, start, end,
                activeSeconds, breakSeconds, questions, true, false
            ));
        }

        // Cross-boundary or multi-day session
        List<SliceWindow> slices = new ArrayList<>();
        LocalDate cursor = firstDate;
        while (!cursor.isAfter(lastDate)) {
            LocalDateTime dayStart = getDayStart(cursor, b);
            LocalDateTime dayEnd = getDayEnd(cursor, b);
            LocalDateTime sliceStart = start.isAfter(dayStart) ? start : dayStart;
            LocalDateTime sliceEnd = end.isBefore(dayEnd) ? end : dayEnd;
            if (sliceEnd.isAfter(sliceStart)) {
                long wallMillis = Duration.between(sliceStart, sliceEnd).toMillis();
                if (wallMillis > 0) {
                    slices.add(new SliceWindow(cursor, sliceStart, sliceEnd, wallMillis));
                }
            }
            cursor = cursor.plusDays(1);
        }

        if (slices.isEmpty()) {
            return Collections.singletonList(new SessionAllocation(
                session, firstDate, start, end,
                activeSeconds, 0L, questions, true, true
            ));
        }

        long totalWallMillis = 0L;
        for (SliceWindow sw : slices) {
            totalWallMillis += sw.wallMillis;
        }
        long totalWallSeconds = Math.max(0L, totalWallMillis / 1000L);
        long totalBreakSeconds = Math.max(0L, totalWallSeconds - activeSeconds);

        long[] allocActive = distributeProportionally(activeSeconds, slices, totalWallMillis);
        long[] allocBreak = distributeProportionally(totalBreakSeconds, slices, totalWallMillis);

        List<SessionAllocation> result = new ArrayList<>(slices.size());
        int lastIndex = slices.size() - 1;
        for (int i = 0; i < slices.size(); i++) {
            SliceWindow sw = slices.get(i);
            boolean isFinalSlice = (i == lastIndex);
            result.add(new SessionAllocation(
                session,
                sw.studyDate,
                sw.start,
                sw.end,
                allocActive[i],
                allocBreak[i],
                isFinalSlice ? questions : 0,
                isFinalSlice,
                true
            ));
        }
        return result;
    }

    private static long[] distributeProportionally(long totalSeconds, List<SliceWindow> slices, long totalWallMillis) {
        int n = slices.size();
        long[] allocated = new long[n];
        if (totalSeconds <= 0 || totalWallMillis <= 0 || n == 0) {
            return allocated;
        }
        double[] remainders = new double[n];
        long sumFloors = 0L;
        for (int i = 0; i < n; i++) {
            double exact = ((double) totalSeconds * (double) slices.get(i).wallMillis) / (double) totalWallMillis;
            long floorVal = (long) Math.floor(exact);
            allocated[i] = floorVal;
            remainders[i] = exact - floorVal;
            sumFloors += floorVal;
        }
        long left = totalSeconds - sumFloors;
        if (left > 0) {
            List<Integer> indices = new ArrayList<>(n);
            for (int i = 0; i < n; i++) {
                indices.add(i);
            }
            indices.sort((a, b) -> {
                int cmp = Double.compare(remainders[b], remainders[a]);
                if (cmp != 0) return cmp;
                return Integer.compare(a, b);
            });
            for (int k = 0; k < left && k < indices.size(); k++) {
                allocated[indices.get(k)]++;
            }
        }
        return allocated;
    }

    public List<SessionAllocation> allocateSessions(List<SessionRecord> sessions, StudyDayRange range) {
        if (sessions == null || sessions.isEmpty()) {
            return Collections.emptyList();
        }
        LocalTime b = range != null ? range.getEffectiveBoundary() : getEffectiveBoundary();
        List<SessionAllocation> out = new ArrayList<>();
        for (SessionRecord s : sessions) {
            for (SessionAllocation alloc : allocateSession(s, b)) {
                if (range == null || range.containsStudyDate(alloc.getStudyDate())) {
                    out.add(alloc);
                }
            }
        }
        return out;
    }

    public Map<LocalDate, Long> aggregateByStudyDay(List<SessionRecord> sessions) {
        return aggregateByStudyDay(sessions, getEffectiveBoundary());
    }

    public static Map<LocalDate, Long> aggregateByStudyDay(List<SessionRecord> sessions, LocalTime boundary) {
        Map<LocalDate, Long> map = new LinkedHashMap<>();
        if (sessions == null) return map;
        for (SessionRecord s : sessions) {
            for (SessionAllocation alloc : allocateSession(s, boundary)) {
                map.merge(alloc.getStudyDate(), alloc.getAllocatedActiveSeconds(), Long::sum);
            }
        }
        return map;
    }

    public static String formatBoundaryAmPm(LocalTime time) {
        LocalTime t = time != null ? time : LocalTime.MIDNIGHT;
        return t.format(AM_PM_FMT);
    }

    public static String formatWindowDescription(LocalTime boundary) {
        String bStr = formatBoundaryAmPm(boundary);
        return bStr + " \u2013 " + bStr + " (next day)";
    }

    private static final class SliceWindow {
        final LocalDate studyDate;
        final LocalDateTime start;
        final LocalDateTime end;
        final long wallMillis;

        SliceWindow(LocalDate studyDate, LocalDateTime start, LocalDateTime end, long wallMillis) {
            this.studyDate = studyDate;
            this.start = start;
            this.end = end;
            this.wallMillis = wallMillis;
        }
    }
}
