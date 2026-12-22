package com.timelogger.studyday;

/**
 * Configurable logical study-day modes.
 */
public enum StudyDayMode {
    CALENDAR("Calendar Day"),
    ADAPTIVE("Adaptive"),
    CUSTOM("Custom");

    private final String displayName;

    StudyDayMode(String displayName) {
        this.displayName = displayName;
    }

    public String getDisplayName() {
        return displayName;
    }

    public static StudyDayMode fromString(String raw) {
        if (raw == null || raw.trim().isEmpty()) {
            return CALENDAR;
        }
        String norm = raw.trim().toUpperCase();
        for (StudyDayMode mode : values()) {
            if (mode.name().equals(norm)) {
                return mode;
            }
        }
        throw new IllegalArgumentException("Invalid study-day mode: " + raw);
    }
}
