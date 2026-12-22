package com.timelogger.studyday;

import com.timelogger.SessionRecord;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * Derived allocation of a SessionRecord to a single logical study day.
 * Never mutates the underlying SessionRecord.
 */
public final class SessionAllocation {
    private final SessionRecord originalSession;
    private final LocalDate studyDate;
    private final LocalDateTime intervalStart;
    private final LocalDateTime intervalEnd;
    private final long allocatedActiveSeconds;
    private final long allocatedBreakSeconds;
    private final int attributedQuestionsSolved;
    private final boolean attributesDiscreteMetrics;
    private final boolean estimated;

    public SessionAllocation(
            SessionRecord originalSession,
            LocalDate studyDate,
            LocalDateTime intervalStart,
            LocalDateTime intervalEnd,
            long allocatedActiveSeconds,
            long allocatedBreakSeconds,
            int attributedQuestionsSolved,
            boolean attributesDiscreteMetrics,
            boolean estimated) {
        this.originalSession = originalSession;
        this.studyDate = studyDate;
        this.intervalStart = intervalStart;
        this.intervalEnd = intervalEnd;
        this.allocatedActiveSeconds = Math.max(0L, allocatedActiveSeconds);
        this.allocatedBreakSeconds = Math.max(0L, allocatedBreakSeconds);
        this.attributedQuestionsSolved = Math.max(0, attributedQuestionsSolved);
        this.attributesDiscreteMetrics = attributesDiscreteMetrics;
        this.estimated = estimated;
    }

    public SessionRecord getOriginalSession() {
        return originalSession;
    }

    public LocalDate getStudyDate() {
        return studyDate;
    }

    public LocalDateTime getIntervalStart() {
        return intervalStart;
    }

    public LocalDateTime getIntervalEnd() {
        return intervalEnd;
    }

    public long getAllocatedActiveSeconds() {
        return allocatedActiveSeconds;
    }

    public long getAllocatedBreakSeconds() {
        return allocatedBreakSeconds;
    }

    public int getAttributedQuestionsSolved() {
        return attributedQuestionsSolved;
    }

    public boolean isAttributesDiscreteMetrics() {
        return attributesDiscreteMetrics;
    }

    public boolean isEstimated() {
        return estimated;
    }

    public boolean differsFromCalendarStartDate() {
        if (originalSession == null || originalSession.getStartTime() == null || studyDate == null) {
            return false;
        }
        return !originalSession.getStartTime().toLocalDate().equals(studyDate);
    }
}
