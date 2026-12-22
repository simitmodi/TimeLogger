package com.timelogger.studyday;

import com.timelogger.StorageService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalTime;
import java.util.Properties;

import static org.junit.jupiter.api.Assertions.*;

public class StudyDayPreferencesTest {

    @Test
    void missingConfigDefaultsToCalendarMode(@TempDir Path tempDir) {
        StorageService storage = new StorageService(tempDir);
        StudyDayPreferences prefs = storage.loadStudyDayPreferences();
        assertEquals(StudyDayMode.CALENDAR, prefs.getMode());
        assertEquals(LocalTime.MIDNIGHT, prefs.getEffectiveBoundary());
        assertFalse(prefs.isOnboardingCompleted());
    }

    @Test
    void persistenceAndModeSwitchingPreserveCustomBoundary(@TempDir Path tempDir) {
        StorageService storage = new StorageService(tempDir);
        StudyDayPreferences custom = new StudyDayPreferences(
            1, StudyDayMode.CUSTOM, LocalTime.of(2, 0), LocalTime.of(10, 0), LocalTime.of(5, 45), true
        );
        storage.saveStudyDayPreferences(custom);

        StudyDayPreferences reloaded = storage.loadStudyDayPreferences();
        assertEquals(StudyDayMode.CUSTOM, reloaded.getMode());
        assertEquals(LocalTime.of(5, 45), reloaded.getEffectiveBoundary());
        assertTrue(reloaded.isOnboardingCompleted());

        // Switch back to CALENDAR while preserving customBoundary
        StudyDayPreferences calendar = new StudyDayPreferences(
            1, StudyDayMode.CALENDAR, reloaded.getBedtime(), reloaded.getWakeTime(), reloaded.getCustomBoundary(), true
        );
        storage.saveStudyDayPreferences(calendar);

        StudyDayPreferences afterSwitch = storage.loadStudyDayPreferences();
        assertEquals(StudyDayMode.CALENDAR, afterSwitch.getMode());
        assertEquals(LocalTime.MIDNIGHT, afterSwitch.getEffectiveBoundary());
        assertEquals(LocalTime.of(5, 45), afterSwitch.getCustomBoundary());
    }

    @Test
    void corruptedPropertiesFallBackSafely(@TempDir Path tempDir) throws Exception {
        StorageService storage = new StorageService(tempDir);
        Path propsFile = tempDir.resolve("study_day.properties");
        Files.writeString(propsFile, "mode=BOGUS\nbedtime=not_a_time\nwakeTime=99:99\n", StandardCharsets.UTF_8);

        StudyDayPreferences prefs = storage.loadStudyDayPreferences();
        assertEquals(StudyDayMode.CALENDAR, prefs.getMode());
        assertEquals(LocalTime.MIDNIGHT, prefs.getEffectiveBoundary());

        // Identical bedtime/wakeTime in ADAPTIVE falls back to CALENDAR
        Properties p = new Properties();
        p.setProperty("mode", "ADAPTIVE");
        p.setProperty("bedtime", "03:00");
        p.setProperty("wakeTime", "03:00");
        StudyDayPreferences fallback = StudyDayPreferences.fromProperties(p);
        assertEquals(StudyDayMode.CALENDAR, fallback.getMode());
    }

    @Test
    void invalidAdaptivePreferencesThrowOnSave(@TempDir Path tempDir) {
        StorageService storage = new StorageService(tempDir);
        assertThrows(IllegalArgumentException.class, () -> new StudyDayPreferences(
            1, StudyDayMode.ADAPTIVE, LocalTime.of(4, 0), LocalTime.of(4, 0), LocalTime.of(7, 0), true
        ));
    }
}
