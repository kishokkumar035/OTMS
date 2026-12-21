package com.otms.attendance.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.*;

/**
 * PortalSyncService
 *
 * Responsible for two-way attendance synchronization between the core backend
 * (MongoDB) and the employee-backend (PostgreSQL).
 *
 * 1. syncBulkToPortal  — called after POST /api/attendance/bulk (Attendance Table save)
 *    Sends the saved records to employee-backend /api/admin/emp-mgmt/attendance/sync-core
 *
 * 2. fetchPortalEnhanced — called by GET /api/attendance
 *    Retrieves check-in/check-out times from employee-backend for a given date
 *    so the Attendance Table can display GPS/portal times alongside MongoDB statuses
 */
@Service
public class PortalSyncService {

    private static final Logger log = LoggerFactory.getLogger(PortalSyncService.class);

    @Value("${otms.employee-backend.base-url:http://localhost:8081}")
    private String employeeBackendUrl;

    @Value("${otms.employee-backend.sync-secret:otms-internal-sync-key}")
    private String syncSecret;

    private final ObjectMapper mapper = new ObjectMapper();
    private final HttpClient http = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(5))
            .build();

    /**
     * Pushes bulk attendance records (from MongoDB Attendance Table save) to
     * the employee-backend PostgreSQL so both databases stay in sync.
     *
     * Runs fire-and-forget — failures are logged but do not break the main save.
     *
     * @param date       "YYYY-MM-DD"
     * @param tenantId   e.g. "TNT-DEFAULT"
     * @param items      list of attendance row maps from getByDate rows
     */
    public void syncBulkToPortal(String date, String tenantId, List<Map<String, Object>> items) {
        try {
            List<Map<String, Object>> syncItems = new ArrayList<>();
            for (Map<String, Object> row : items) {
                Object status = row.get("status");
                if (status == null || status.toString().isBlank()) continue;

                Map<String, Object> item = new LinkedHashMap<>();
                item.put("employeeId",  row.get("employeeId"));   // MongoDB _id
                item.put("empCode",     row.get("empCode"));       // "EMP-00001"
                item.put("status",      status.toString());
                item.put("remarks",     row.getOrDefault("remarks", ""));
                item.put("checkInTime", row.getOrDefault("checkInTime", null));
                syncItems.add(item);
            }

            if (syncItems.isEmpty()) return;

            Map<String, Object> body = new LinkedHashMap<>();
            body.put("date",     date);
            body.put("tenantId", tenantId);
            body.put("items",    syncItems);

            String json = mapper.writeValueAsString(body);

            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(employeeBackendUrl + "/api/admin/emp-mgmt/attendance/sync-core"))
                    .header("Content-Type", "application/json")
                    .header("X-Sync-Secret", syncSecret)
                    .POST(HttpRequest.BodyPublishers.ofString(json))
                    .timeout(Duration.ofSeconds(8))
                    .build();

            // Fire async — do not block the main request
            http.sendAsync(request, HttpResponse.BodyHandlers.ofString())
                .thenAccept(resp -> {
                    if (resp.statusCode() >= 200 && resp.statusCode() < 300) {
                        log.debug("Portal sync OK for {}: {}", date, resp.body());
                    } else {
                        log.warn("Portal sync returned {}: {}", resp.statusCode(), resp.body());
                    }
                })
                .exceptionally(ex -> {
                    log.warn("Portal sync failed (non-blocking): {}", ex.getMessage());
                    return null;
                });

        } catch (Exception ex) {
            log.warn("Portal sync skipped due to serialization error: {}", ex.getMessage());
        }
    }

    /**
     * Fetches enhanced attendance data (GPS check-in/out times, portal status)
     * from employee-backend for a given date.
     *
     * Returns a map of employeeMongoId → enhanced row, keyed by MongoDB Employee._id.
     * Also keyed by employeeCode ("EMP-00001") for employees without a direct id mapping.
     *
     * Returns empty map on any error — the Attendance Table still works with MongoDB data.
     */
    @SuppressWarnings("unchecked")
    public Map<String, Map<String, Object>> fetchPortalEnhanced(String date, String tenantId) {
        Map<String, Map<String, Object>> result = new HashMap<>();
        try {
            String url = employeeBackendUrl
                    + "/api/admin/emp-mgmt/attendance/today-enhanced"
                    + "?date=" + date
                    + "&tenantId=" + tenantId;

            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(url))
                    .header("X-Sync-Secret", syncSecret)
                    .GET()
                    .timeout(Duration.ofSeconds(5))
                    .build();

            HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString());

            if (response.statusCode() >= 200 && response.statusCode() < 300) {
                Map<String, Object> body = mapper.readValue(response.body(), Map.class);
                List<Map<String, Object>> records = (List<Map<String, Object>>) body.getOrDefault("records", List.of());

                for (Map<String, Object> rec : records) {
                    // Index by MongoDB employee ID (the foreign key)
                    Object mongoId = rec.get("employeeMongoId");
                    if (mongoId != null && !mongoId.toString().isBlank()) {
                        result.put(mongoId.toString(), rec);
                    }
                    // Also index by portal employee code as fallback
                    Object code = rec.get("employeeCode");
                    if (code != null && !code.toString().isBlank()) {
                        result.put(code.toString().toUpperCase(), rec);
                    }
                }
            }
        } catch (Exception ex) {
            log.debug("Portal enhanced fetch skipped (non-blocking): {}", ex.getMessage());
        }
        return result;
    }
}
