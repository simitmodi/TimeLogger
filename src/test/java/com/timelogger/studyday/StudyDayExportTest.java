package com.timelogger.studyday;

import com.timelogger.ExportService;
import com.timelogger.SessionRecord;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;
import java.util.zip.ZipFile;

import static org.junit.jupiter.api.Assertions.*;

public class StudyDayExportTest {

    @Test
    void xlsxExportContainsStudyDayMetadataAndConservesTotals(@TempDir Path tempDir) throws Exception {
        StudyDayPreferences prefs = new StudyDayPreferences(
            1, StudyDayMode.ADAPTIVE, LocalTime.of(3, 0), LocalTime.of(11, 0), LocalTime.of(7, 0), true
        );
        StudyDayService sds = new StudyDayService(prefs);
        StudyDayRange range = sds.resolveDateRange("Single Day", LocalDate.of(2026, 12, 22), LocalDate.of(2026, 12, 22));

        List<SessionRecord> sessions = List.of(
            new SessionRecord(SessionRecord.SessionType.STOPWATCH, "Algo",
                LocalDateTime.of(2026, 12, 23, 6, 30),
                LocalDateTime.of(2026, 12, 23, 7, 30),
                3600, "Questions: PYQ (Solved: 10)", 0, 10)
        );

        Path xlsx = tempDir.resolve("report.xlsx");
        new ExportService().exportReport(xlsx, sessions, prefs, range);

        try (ZipFile zip = new ZipFile(xlsx.toFile())) {
            assertNotNull(zip.getEntry("xl/worksheets/sheet1.xml"));
            assertNotNull(zip.getEntry("xl/worksheets/sheet2.xml"));

            String sheet1;
            try (InputStream is = zip.getInputStream(zip.getEntry("xl/worksheets/sheet1.xml"))) {
                sheet1 = new String(is.readAllBytes(), StandardCharsets.UTF_8);
            }
            String sheet2;
            try (InputStream is = zip.getInputStream(zip.getEntry("xl/worksheets/sheet2.xml"))) {
                sheet2 = new String(is.readAllBytes(), StandardCharsets.UTF_8);
            }

            assertTrue(sheet1.contains("Logical Study Date"));
            assertTrue(sheet1.contains("2026-12-22"));
            assertTrue(sheet1.contains("<v>1800</v>")); // Included duration = 1800s
            assertTrue(sheet2.contains("Adaptive"));
            assertTrue(sheet2.contains("07:00"));
            assertTrue(sheet2.contains("1800")); // Total duration = 1800s
        }
    }
}
