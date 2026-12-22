package com.timelogger.studyday;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;

/**
 * Resolved logical study-day reporting range.
 */
public final class StudyDayRange {
    private final String label;
    private final LocalDate startStudyDate;
    private final LocalDate endStudyDate;
    private final LocalDateTime startTimestamp;
    private final LocalDateTime endTimestamp;
    private final LocalTime effectiveBoundary;
    private final boolean allTime;

    public StudyDayRange(
            String label,
            LocalDate startStudyDate,
            LocalDate endStudyDate,
            LocalDateTime startTimestamp,
            LocalDateTime endTimestamp,
            LocalTime effectiveBoundary,
            boolean allTime) {
        this.label = label;
        this.startStudyDate = startStudyDate;
        this.endStudyDate = endStudyDate;
        this.startTimestamp = startTimestamp;
        this.endTimestamp = endTimestamp;
        this.effectiveBoundary = effectiveBoundary != null ? effectiveBoundary : LocalTime.MIDNIGHT;
        this.allTime = allTime;
    }

    public String getLabel() {
        return label;
    }

    public LocalDate getStartStudyDate() {
        return startStudyDate;
    }

    public LocalDate getEndStudyDate() {
        return endStudyDate;
    }

    public LocalDateTime getStartTimestamp() {
        return startTimestamp;
    }

    public LocalDateTime getEndTimestamp() {
        return endTimestamp;
    }

    public LocalTime getEffectiveBoundary() {
        return effectiveBoundary;
    }

    public boolean isAllTime() {
        return allTime;
    }

    public boolean containsStudyDate(LocalDate studyDate) {
        if (allTime) {
            return true;
        }
        if (studyDate == null || startStudyDate == null || endStudyDate == null) {
            return false;
        }
        return !studyDate.isBefore(startStudyDate) && !studyDate.isAfter(endStudyDate);
    }
}
