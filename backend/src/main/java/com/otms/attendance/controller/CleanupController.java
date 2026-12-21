package com.otms.attendance.controller;

import com.otms.attendance.dto.Dtos.CleanupRequest;
import com.otms.attendance.model.AttendanceCleanupHistory;
import com.otms.attendance.repository.AttendanceCleanupHistoryRepository;
import com.otms.attendance.repository.AttendanceRepository;
import com.otms.attendance.security.JwtAuthFilter.AuthPrincipal;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/cleanup")
public class CleanupController {

    private final AttendanceRepository attendanceRepository;
    private final AttendanceCleanupHistoryRepository historyRepository;

    public CleanupController(AttendanceRepository attendanceRepository,
                              AttendanceCleanupHistoryRepository historyRepository) {
        this.attendanceRepository = attendanceRepository;
        this.historyRepository = historyRepository;
    }

    @PostMapping
    public ResponseEntity<?> cleanup(@RequestBody CleanupRequest req, Authentication authentication) {
        if (req.beforeDate() == null || !req.beforeDate().matches("^\\d{4}-\\d{2}-\\d{2}$")) {
            return ResponseEntity.badRequest().body(Map.of("message", "Invalid date format (expected YYYY-MM-DD)."));
        }
        AuthPrincipal principal = authentication != null && authentication.getPrincipal() instanceof AuthPrincipal p
                ? p : new AuthPrincipal("system", "admin", "System Admin", "admin", "TNT-DEFAULT");

        String tenantId = principal.tenantId() != null ? principal.tenantId() : "TNT-DEFAULT";
        long deletedRows = attendanceRepository.deleteByTenantIdAndDateLessThan(tenantId, req.beforeDate());

        AttendanceCleanupHistory log = new AttendanceCleanupHistory();
        log.setTenantId(tenantId);
        log.setAdminUserId(principal.userId());
        log.setAdminUsername(principal.username());
        log.setAdminFullName(principal.fullName());
        log.setDeleteMode("before_date");
        log.setDeletedFromDate(null);
        log.setDeletedToDate(req.beforeDate());
        log.setDeletedRows(deletedRows);
        log.setCreatedAt(Instant.now());
        historyRepository.save(log);

        return ResponseEntity.ok(Map.of("deletedRows", deletedRows, "beforeDate", req.beforeDate(), "log", log));
    }

    @GetMapping("/history")
    public ResponseEntity<?> history(@RequestParam(defaultValue = "50") int limit, Authentication authentication) {
        String tenantId = "TNT-DEFAULT";
        if (authentication != null && authentication.getPrincipal() instanceof AuthPrincipal p) {
            boolean allowed = "admin".equalsIgnoreCase(p.role()) || p.isSuperAdmin();
            if (!allowed) {
                return ResponseEntity.status(HttpStatus.FORBIDDEN).body(Map.of("message", "Access denied. Admin role required."));
            }
            if (p.tenantId() != null) tenantId = p.tenantId();
        }
        int safeLimit = Math.max(1, Math.min(limit, 200));
        List<AttendanceCleanupHistory> logs = historyRepository.findByTenantIdOrderByCreatedAtDesc(tenantId, PageRequest.of(0, safeLimit));
        return ResponseEntity.ok(logs);
    }
}
