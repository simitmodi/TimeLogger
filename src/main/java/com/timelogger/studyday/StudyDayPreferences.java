package com.timelogger.studyday;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.Objects;
import java.util.Properties;

/**
 * Immutable preferences for Adaptive Study Day configuration.
 */
public final class StudyDayPreferences {
    public static final int CURRENT_VERSION = 1;
    public static final LocalTime DEFAULT_BEDTIME = LocalTime.of(3, 0);
    public static final LocalTime DEFAULT_WAKE_TIME = LocalTime.of(11, 0);
    public static final LocalTime DEFAULT_CUSTOM_BOUNDARY = LocalTime.of(7, 0);

    private static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern("HH:mm");

    private final int version;
    private final StudyDayMode mode;
    private final LocalTime bedtime;
    private final LocalTime wakeTime;
    private final LocalTime customBoundary;
    private final boolean onboardingCompleted;

    public StudyDayPreferences(
            int version,
            StudyDayMode mode,
            LocalTime bedtime,
            LocalTime wakeTime,
            LocalTime customBoundary,
            boolean onboardingCompleted) {
        this.version = version > 0 ? version : CURRENT_VERSION;
        this.mode = mode != null ? mode : StudyDayMode.CALENDAR;
        this.bedtime = normalizeTime(bedtime != null ? bedtime : DEFAULT_BEDTIME);
        this.wakeTime = normalizeTime(wakeTime != null ? wakeTime : DEFAULT_WAKE_TIME);
        this.customBoundary = normalizeTime(customBoundary != null ? customBoundary : DEFAULT_CUSTOM_BOUNDARY);
        this.onboardingCompleted = onboardingCompleted;
        validate();
    }

    public static StudyDayPreferences defaults() {
        return new StudyDayPreferences(
            CURRENT_VERSION,
            StudyDayMode.CALENDAR,
            DEFAULT_BEDTIME,
            DEFAULT_WAKE_TIME,
            DEFAULT_CUSTOM_BOUNDARY,
            false
        );
    }

    private static LocalTime normalizeTime(LocalTime time) {
        return time.withSecond(0).withNano(0);
    }

    public void validate() {
        if (mode == StudyDayMode.ADAPTIVE && bedtime.equals(wakeTime)) {
            throw new IllegalArgumentException("Bedtime and wake-up time cannot be identical in Adaptive mode.");
        }
    }

    public int getVersion() {
        return version;
    }

    public StudyDayMode getMode() {
        return mode;
    }

    public LocalTime getBedtime() {
        return bedtime;
    }

    public LocalTime getWakeTime() {
        return wakeTime;
    }

    public LocalTime getCustomBoundary() {
        return customBoundary;
    }

    public boolean isOnboardingCompleted() {
        return onboardingCompleted;
    }

    public LocalTime getRecommendedBoundary() {
        return StudyDayService.recommendBoundary(bedtime, wakeTime);
    }

    public LocalTime getEffectiveBoundary() {
        switch (mode) {
            case ADAPTIVE:
                return getRecommendedBoundary();
            case CUSTOM:
                return customBoundary;
            case CALENDAR:
            default:
                return LocalTime.MIDNIGHT;
        }
    }

    public int getEffectiveBoundaryMinutes() {
        LocalTime boundary = getEffectiveBoundary();
        return boundary.getHour() * 60 + boundary.getMinute();
    }

    public StudyDayPreferences withOnboardingCompleted(boolean completed) {
        return new StudyDayPreferences(version, mode, bedtime, wakeTime, customBoundary, completed);
    }

    public Properties toProperties() {
        Properties props = new Properties();
        props.setProperty("version", String.valueOf(version));
        props.setProperty("mode", mode.name());
        props.setProperty("bedtime", bedtime.format(TIME_FMT));
        props.setProperty("wakeTime", wakeTime.format(TIME_FMT));
        props.setProperty("customBoundary", customBoundary.format(TIME_FMT));
        props.setProperty("effectiveBoundary", getEffectiveBoundary().format(TIME_FMT));
        props.setProperty("onboardingCompleted", String.valueOf(onboardingCompleted));
        return props;
    }

    public static StudyDayPreferences fromProperties(Properties props) {
        if (props == null || props.isEmpty()) {
            return defaults();
        }
        int version = CURRENT_VERSION;
        try {
            String verStr = props.getProperty("version");
            if (verStr != null && !verStr.trim().isEmpty()) {
                int parsed = Integer.parseInt(verStr.trim());
                if (parsed > 0) version = parsed;
            }
        } catch (Exception ignored) {
        }

        StudyDayMode mode = StudyDayMode.CALENDAR;
        try {
            mode = StudyDayMode.fromString(props.getProperty("mode", "CALENDAR"));
        } catch (Exception ignored) {
            mode = StudyDayMode.CALENDAR;
        }

        LocalTime bedtime = parseTimeOrDefault(props.getProperty("bedtime"), DEFAULT_BEDTIME);
        LocalTime wakeTime = parseTimeOrDefault(props.getProperty("wakeTime"), DEFAULT_WAKE_TIME);
        LocalTime customBoundary = parseTimeOrDefault(props.getProperty("customBoundary"), DEFAULT_CUSTOM_BOUNDARY);
        boolean onboardingCompleted = Boolean.parseBoolean(props.getProperty("onboardingCompleted", "false"));

        if (mode == StudyDayMode.ADAPTIVE && bedtime.equals(wakeTime)) {
            // Fall back safely on corrupted contradictory properties
            mode = StudyDayMode.CALENDAR;
            bedtime = DEFAULT_BEDTIME;
            wakeTime = DEFAULT_WAKE_TIME;
        }

        return new StudyDayPreferences(version, mode, bedtime, wakeTime, customBoundary, onboardingCompleted);
    }

    public static LocalTime parseTimeStrict(String raw) {
        if (raw == null || raw.trim().isEmpty()) {
            throw new IllegalArgumentException("Time value is required.");
        }
        String trimmed = raw.trim();
        if (!trimmed.matches("^([01]\\d|2[0-3]):[0-5]\\d$")) {
            throw new IllegalArgumentException("Invalid time format (expected HH:mm): " + raw);
        }
        return LocalTime.parse(trimmed, TIME_FMT);
    }

    private static LocalTime parseTimeOrDefault(String raw, LocalTime fallback) {
        try {
            return parseTimeStrict(raw);
        } catch (Exception e) {
            return fallback;
        }
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof StudyDayPreferences)) return false;
        StudyDayPreferences that = (StudyDayPreferences) o;
        return version == that.version
            && onboardingCompleted == that.onboardingCompleted
            && mode == that.mode
            && Objects.equals(bedtime, that.bedtime)
            && Objects.equals(wakeTime, that.wakeTime)
            && Objects.equals(customBoundary, that.customBoundary);
    }

    @Override
    public int hashCode() {
        return Objects.hash(version, mode, bedtime, wakeTime, customBoundary, onboardingCompleted);
    }
}
