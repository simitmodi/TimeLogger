package com.timelogger.studyday;

import com.timelogger.ExportService;
import com.timelogger.StorageService;
import com.timelogger.web.WebServer;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.net.ServerSocket;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Path;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneId;

import static org.junit.jupiter.api.Assertions.*;

public class StudyDayWebApiTest {

    private static int freePort() throws Exception {
        try (ServerSocket s = new ServerSocket(0)) {
            return s.getLocalPort();
        }
    }

    @Test
    void settingsApiValidatesAndPreservesPartialUpdates(@TempDir Path tempDir) throws Exception {
        StorageService storage = new StorageService(tempDir);
        storage.saveNotificationEnabled(true);
        storage.saveBreakRemindersEnabled(false);

        int port = freePort();
        Clock fixedClock = Clock.fixed(
            LocalDateTime.of(2026, 12, 23, 2, 0).atZone(ZoneId.of("Asia/Kolkata")).toInstant(),
            ZoneId.of("Asia/Kolkata")
        );
        WebServer server = new WebServer(port, storage, new ExportService(), () -> {}, () -> {}, fixedClock);
        server.start();
        try {
            HttpClient client = HttpClient.newHttpClient();
            URI uri = URI.create("http://127.0.0.1:" + port + "/api/settings");

            // 1. Update Study Day to ADAPTIVE (03:00 - 11:00 -> 07:00)
            HttpResponse<String> post1 = client.send(
                HttpRequest.newBuilder(uri)
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(
                        "{\"studyDayMode\":\"ADAPTIVE\",\"bedtime\":\"03:00\",\"wakeTime\":\"11:00\",\"onboardingCompleted\":\"true\"}"
                    ))
                    .build(),
                HttpResponse.BodyHandlers.ofString()
            );
            assertEquals(200, post1.statusCode());
            assertTrue(post1.body().contains("\"effectiveBoundary\":\"07:00\""));
            assertTrue(post1.body().contains("\"currentStudyDate\":\"2026-12-22\""));
            assertTrue(post1.body().contains("\"notificationsEnabled\":true"));
            assertTrue(post1.body().contains("\"breakRemindersEnabled\":false"));

            // 2. Partial update to notification must NOT overwrite study day
            HttpResponse<String> post2 = client.send(
                HttpRequest.newBuilder(uri)
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString("{\"breakRemindersEnabled\":\"true\"}"))
                    .build(),
                HttpResponse.BodyHandlers.ofString()
            );
            assertEquals(200, post2.statusCode());
            assertTrue(post2.body().contains("\"studyDayMode\":\"ADAPTIVE\""));
            assertTrue(post2.body().contains("\"breakRemindersEnabled\":true"));

            // 3. Invalid identical bedtime and wakeTime must return 400 and NOT persist
            HttpResponse<String> bad = client.send(
                HttpRequest.newBuilder(uri)
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(
                        "{\"studyDayMode\":\"ADAPTIVE\",\"bedtime\":\"04:00\",\"wakeTime\":\"04:00\"}"
                    ))
                    .build(),
                HttpResponse.BodyHandlers.ofString()
            );
            assertEquals(400, bad.statusCode());
            assertEquals("03:00", storage.loadStudyDayPreferences().getBedtime().toString());
        } finally {
            server.stop();
        }
    }
}
