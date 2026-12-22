package com.timelogger;

import com.timelogger.studyday.SessionAllocation;
import com.timelogger.studyday.StudyDayPreferences;
import com.timelogger.studyday.StudyDayRange;
import com.timelogger.studyday.StudyDayService;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

public class ExportService {
    private static final DateTimeFormatter DATE_TIME_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    public void exportReport(Path outputFile, List<SessionRecord> sessions) {
        exportReport(outputFile, sessions, "All Data");
    }

    public void exportReport(Path outputFile, List<SessionRecord> sessions, String reportPeriod) {
        StudyDayPreferences prefs = StudyDayPreferences.defaults();
        StudyDayService service = new StudyDayService(prefs);
        StudyDayRange range = service.resolvePeriod("All Time");
        exportReport(outputFile, sessions, prefs, range, reportPeriod);
    }

    public void exportReport(Path outputFile, List<SessionRecord> allSessions, StudyDayPreferences prefs, StudyDayRange range) {
        String periodLabel = range != null ? range.getLabel() : "All Time";
        if (range != null && !range.isAllTime() && range.getStartStudyDate() != null && range.getEndStudyDate() != null) {
            periodLabel = range.getLabel() + " (" + range.getStartStudyDate() + " to " + range.getEndStudyDate() + ")";
        }
        exportReport(outputFile, allSessions, prefs, range, periodLabel);
    }

    public void exportReport(Path outputFile, List<SessionRecord> allSessions, StudyDayPreferences prefs, StudyDayRange range, String reportPeriod) {
        StudyDayPreferences effectivePrefs = prefs != null ? prefs : StudyDayPreferences.defaults();
        StudyDayService service = new StudyDayService(effectivePrefs);
        StudyDayRange effectiveRange = range != null ? range : service.resolvePeriod("All Time");
        List<SessionAllocation> allocations = service.allocateSessions(allSessions, effectiveRange);

        try (ZipOutputStream zip = new ZipOutputStream(Files.newOutputStream(outputFile))) {
            writeEntry(zip, "[Content_Types].xml", contentTypesXml());
            writeEntry(zip, "_rels/.rels", rootRelsXml());
            writeEntry(zip, "xl/workbook.xml", workbookXml());
            writeEntry(zip, "xl/_rels/workbook.xml.rels", workbookRelsXml());
            writeEntry(zip, "xl/styles.xml", stylesXml());
            writeEntry(zip, "xl/worksheets/sheet1.xml", sessionsSheetXml(allocations));
            writeEntry(zip, "xl/worksheets/sheet2.xml", analysisSheetXml(allocations, effectivePrefs, effectiveRange, reportPeriod));
        } catch (IOException e) {
            throw new RuntimeException("Unable to export XLSX report", e);
        }
    }

    private String sessionsSheetXml(List<SessionAllocation> allocations) {
        StringBuilder rows = new StringBuilder();
        int rowIndex = 1;

        appendHeaderRow(rows, rowIndex++, List.of(
            "Type", "Subject", "Activity", "Start Time", "End Time",
            "Duration (sec)", "Duration (hh:mm:ss)", "Questions Solved", "Avg Time/Q",
            "Logical Study Date", "Included Duration (sec)", "Included Duration (hh:mm:ss)",
            "Allocation Method", "Attributed Questions"
        ));

        List<SessionAllocation> sorted = allocations.stream()
            .sorted(Comparator.comparing((SessionAllocation a) -> a.getStudyDate())
                .thenComparing(a -> a.getOriginalSession().getStartTime()))
            .collect(Collectors.toList());

        for (SessionAllocation alloc : sorted) {
            SessionRecord session = alloc.getOriginalSession();
            double avgTimeSec = session.getQuestionsSolved() > 0
                ? (double) session.getDurationSeconds() / session.getQuestionsSolved()
                : 0;
            String avgTimeStr = (alloc.isAttributesDiscreteMetrics() && session.getQuestionsSolved() > 0)
                ? formatAvgQTime(avgTimeSec)
                : "-";
            String method = alloc.isEstimated() ? "Estimated (Proportional)" : "Exact";
            rows.append("<row r=\"").append(rowIndex).append("\">")
                .append(textCell(1, rowIndex, session.getType().name(), false))
                .append(textCell(2, rowIndex, session.getSubject(), false))
                .append(textCell(3, rowIndex, session.getDescription(), false))
                .append(textCell(4, rowIndex, session.getStartTime().format(DATE_TIME_FORMAT), false))
                .append(textCell(5, rowIndex, session.getEndTime().format(DATE_TIME_FORMAT), false))
                .append(numberCell(6, rowIndex, session.getDurationSeconds(), false))
                .append(textCell(7, rowIndex, formatDuration(session.getDurationSeconds()), false))
                .append(numberCell(8, rowIndex, session.getQuestionsSolved(), false))
                .append(textCell(9, rowIndex, avgTimeStr, false))
                .append(textCell(10, rowIndex, alloc.getStudyDate().toString(), false))
                .append(numberCell(11, rowIndex, alloc.getAllocatedActiveSeconds(), false))
                .append(textCell(12, rowIndex, formatDuration(alloc.getAllocatedActiveSeconds()), false))
                .append(textCell(13, rowIndex, method, false))
                .append(numberCell(14, rowIndex, alloc.getAttributedQuestionsSolved(), false))
                .append("</row>");
            rowIndex++;
        }

        return worksheetXml(rows.toString());
    }

    private String analysisSheetXml(List<SessionAllocation> allocations, StudyDayPreferences prefs, StudyDayRange range, String reportPeriod) {
        StringBuilder rows = new StringBuilder();
        int rowIndex = 1;
        appendHeaderRow(rows, rowIndex++, List.of("Metric", "Value"));

        long totalDuration = allocations.stream().mapToLong(SessionAllocation::getAllocatedActiveSeconds).sum();
        long uniqueSessions = allocations.stream().map(SessionAllocation::getOriginalSession).distinct().count();
        long totalQuestions = allocations.stream().mapToInt(SessionAllocation::getAttributedQuestionsSolved).sum();

        rowIndex = writeMetric(rows, rowIndex, "Export Date", LocalDate.now().toString(), false);
        rowIndex = writeMetric(rows, rowIndex, "Report Period", reportPeriod, false);
        rowIndex = writeMetric(rows, rowIndex, "Study-Day Mode", prefs.getMode().getDisplayName(), false);
        rowIndex = writeMetric(rows, rowIndex, "Effective Boundary", prefs.getEffectiveBoundary().toString(), false);
        rowIndex = writeMetric(rows, rowIndex, "Reporting Window Start",
            range.getStartTimestamp() != null ? range.getStartTimestamp().format(DATE_TIME_FORMAT) : "All Time", false);
        rowIndex = writeMetric(rows, rowIndex, "Reporting Window End (Exclusive)",
            range.getEndTimestamp() != null ? range.getEndTimestamp().format(DATE_TIME_FORMAT) : "All Time", false);
        rowIndex = writeMetric(rows, rowIndex, "Total Allocations", String.valueOf(allocations.size()), false);
        rowIndex = writeMetric(rows, rowIndex, "Original Sessions", String.valueOf(uniqueSessions), false);
        rowIndex = writeMetric(rows, rowIndex, "Total Duration (sec)", String.valueOf(totalDuration), false);
        rowIndex = writeMetric(rows, rowIndex, "Total Duration", formatDuration(totalDuration), false);
        rowIndex = writeMetric(rows, rowIndex, "Total Questions Solved", String.valueOf(totalQuestions), false);

        rowIndex++;
        rows.append("<row r=\"").append(rowIndex).append("\">")
            .append(textCell(1, rowIndex, "By Subject", true))
            .append("</row>");
        rowIndex++;

        Map<String, Long> bySubject = new LinkedHashMap<>();
        for (SessionAllocation alloc : allocations) {
            bySubject.merge(alloc.getOriginalSession().getSubject(), alloc.getAllocatedActiveSeconds(), Long::sum);
        }
        for (Map.Entry<String, Long> entry : bySubject.entrySet().stream().sorted(Map.Entry.comparingByKey()).toList()) {
            rowIndex = writeMetric(rows, rowIndex, entry.getKey(), formatDuration(entry.getValue()), false);
        }

        rowIndex++;
        rows.append("<row r=\"").append(rowIndex).append("\">")
            .append(textCell(1, rowIndex, "By Type", true))
            .append("</row>");
        rowIndex++;

        Map<SessionRecord.SessionType, Long> byType = new LinkedHashMap<>();
        for (SessionAllocation alloc : allocations) {
            byType.merge(alloc.getOriginalSession().getType(), alloc.getAllocatedActiveSeconds(), Long::sum);
        }
        for (Map.Entry<SessionRecord.SessionType, Long> entry : byType.entrySet()) {
            rowIndex = writeMetric(rows, rowIndex, entry.getKey().name(), formatDuration(entry.getValue()), false);
        }

        return worksheetXml(rows.toString());
    }

    private int writeMetric(StringBuilder rows, int rowIndex, String metric, String value, boolean header) {
        rows.append("<row r=\"").append(rowIndex).append("\">")
            .append(textCell(1, rowIndex, metric, header))
            .append(textCell(2, rowIndex, value, false))
            .append("</row>");
        return rowIndex + 1;
    }

    private void appendHeaderRow(StringBuilder rows, int rowIndex, List<String> headers) {
        rows.append("<row r=\"").append(rowIndex).append("\">");
        for (int i = 0; i < headers.size(); i++) {
            rows.append(textCell(i + 1, rowIndex, headers.get(i), true));
        }
        rows.append("</row>");
    }

    private String worksheetXml(String rowsXml) {
        return "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>"
            + "<worksheet xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\">"
            + "<sheetData>" + rowsXml + "</sheetData>"
            + "</worksheet>";
    }

    private String textCell(int col, int row, String value, boolean header) {
        String ref = cellRef(col, row);
        int style = header ? 1 : 0;
        return "<c r=\"" + ref + "\" t=\"inlineStr\" s=\"" + style + "\"><is><t>" + escapeXml(value) + "</t></is></c>";
    }

    private String numberCell(int col, int row, long value, boolean header) {
        String ref = cellRef(col, row);
        int style = header ? 1 : 0;
        return "<c r=\"" + ref + "\" s=\"" + style + "\"><v>" + value + "</v></c>";
    }

    private String cellRef(int col, int row) {
        StringBuilder letter = new StringBuilder();
        int current = col;
        while (current > 0) {
            int remainder = (current - 1) % 26;
            letter.insert(0, (char) ('A' + remainder));
            current = (current - 1) / 26;
        }
        return letter + String.valueOf(row);
    }

    private String contentTypesXml() {
        return "<?xml version=\"1.0\" encoding=\"UTF-8\"?>"
            + "<Types xmlns=\"http://schemas.openxmlformats.org/package/2006/content-types\">"
            + "<Default Extension=\"rels\" ContentType=\"application/vnd.openxmlformats-package.relationships+xml\"/>"
            + "<Default Extension=\"xml\" ContentType=\"application/xml\"/>"
            + "<Override PartName=\"/xl/workbook.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml\"/>"
            + "<Override PartName=\"/xl/worksheets/sheet1.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml\"/>"
            + "<Override PartName=\"/xl/worksheets/sheet2.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml\"/>"
            + "<Override PartName=\"/xl/styles.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml\"/>"
            + "</Types>";
    }

    private String rootRelsXml() {
        return "<?xml version=\"1.0\" encoding=\"UTF-8\"?>"
            + "<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">"
            + "<Relationship Id=\"rId1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument\" Target=\"xl/workbook.xml\"/>"
            + "</Relationships>";
    }

    private String workbookXml() {
        return "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>"
            + "<workbook xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\" "
            + "xmlns:r=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships\">"
            + "<sheets>"
            + "<sheet name=\"Sessions\" sheetId=\"1\" r:id=\"rId1\"/>"
            + "<sheet name=\"Analysis\" sheetId=\"2\" r:id=\"rId2\"/>"
            + "</sheets>"
            + "</workbook>";
    }

    private String workbookRelsXml() {
        return "<?xml version=\"1.0\" encoding=\"UTF-8\"?>"
            + "<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">"
            + "<Relationship Id=\"rId1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet\" Target=\"worksheets/sheet1.xml\"/>"
            + "<Relationship Id=\"rId2\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet\" Target=\"worksheets/sheet2.xml\"/>"
            + "<Relationship Id=\"rId3\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles\" Target=\"styles.xml\"/>"
            + "</Relationships>";
    }

    private String stylesXml() {
        return "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>"
            + "<styleSheet xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\">"
            + "<fonts count=\"2\">"
            + "<font><sz val=\"11\"/><name val=\"Calibri\"/></font>"
            + "<font><b/><sz val=\"11\"/><name val=\"Calibri\"/></font>"
            + "</fonts>"
            + "<fills count=\"1\"><fill><patternFill patternType=\"none\"/></fill></fills>"
            + "<borders count=\"1\"><border><left/><right/><top/><bottom/><diagonal/></border></borders>"
            + "<cellStyleXfs count=\"1\"><xf numFmtId=\"0\" fontId=\"0\" fillId=\"0\" borderId=\"0\"/></cellStyleXfs>"
            + "<cellXfs count=\"2\">"
            + "<xf numFmtId=\"0\" fontId=\"0\" fillId=\"0\" borderId=\"0\" xfId=\"0\"/>"
            + "<xf numFmtId=\"0\" fontId=\"1\" fillId=\"0\" borderId=\"0\" xfId=\"0\" applyFont=\"1\"/>"
            + "</cellXfs>"
            + "<cellStyles count=\"1\"><cellStyle name=\"Normal\" xfId=\"0\" builtinId=\"0\"/></cellStyles>"
            + "</styleSheet>";
    }

    private void writeEntry(ZipOutputStream zip, String path, String content) {
        try {
            zip.putNextEntry(new ZipEntry(path));
            zip.write(content.getBytes(StandardCharsets.UTF_8));
            zip.closeEntry();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private String escapeXml(String value) {
        return value
            .replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")
            .replace("'", "&apos;");
    }

    private String formatDuration(long totalSeconds) {
        long hours = totalSeconds / 3600;
        long minutes = (totalSeconds % 3600) / 60;
        long seconds = totalSeconds % 60;
        return String.format("%02d:%02d:%02d", hours, minutes, seconds);
    }

    private String formatAvgQTime(double avgSec) {
        if (avgSec >= 60) {
            long mins = (long) avgSec / 60;
            long secs = (long) Math.round(avgSec % 60);
            if (secs == 60) {
                mins++;
                secs = 0;
            }
            return mins + "m:" + secs + "s/q";
        } else if (avgSec >= 1.0) {
            return Math.round(avgSec) + "s/q";
        } else {
            return String.format("%.1fs/q", avgSec);
        }
    }
}
