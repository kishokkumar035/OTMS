package com.otms.employeeportal.shift;

import com.otms.employeeportal.exception.ApiException;
import com.otms.employeeportal.security.JwtAuthFilter.AuthPrincipal;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/admin/emp-mgmt")
public class ShiftController {

    private final ShiftService shiftService;

    public ShiftController(ShiftService shiftService) {
        this.shiftService = shiftService;
    }

    @GetMapping("/shift-config")
    public ResponseEntity<?> getShiftConfig(Authentication auth) {
        AuthPrincipal admin = requireAdmin(auth);
        return ResponseEntity.ok(ShiftService.toConfigDto(shiftService.getOrCreateConfig(admin.tenantId())));
    }

    @PutMapping("/shift-config")
    @SuppressWarnings("unchecked")
    public ResponseEntity<?> updateShiftConfig(@RequestBody Map<String, Object> body, Authentication auth) {
        AuthPrincipal admin = requireAdmin(auth);
        String timezone = body.get("timezone") != null ? body.get("timezone").toString() : null;
        List<String> workingDays = body.get("workingDays") instanceof List<?> l ? l.stream().map(Object::toString).toList() : null;
        List<String> weeklyOffs = body.get("weeklyOffs") instanceof List<?> l ? l.stream().map(Object::toString).toList() : null;
        List<String> holidays = body.get("holidays") instanceof List<?> l ? l.stream().map(Object::toString).toList() : null;
        Integer lateGrace = body.get("lateGraceMinutes") instanceof Number n ? n.intValue() : null;
        Integer otGrace = body.get("overtimeGraceMinutes") instanceof Number n ? n.intValue() : null;

        CompanyShiftConfig updated = shiftService.updateConfig(
                admin.tenantId(), timezone, workingDays, weeklyOffs, holidays, lateGrace, otGrace, admin.subjectCode());
        return ResponseEntity.ok(ShiftService.toConfigDto(updated));
    }

    @GetMapping("/shifts")
    public ResponseEntity<?> listShifts(Authentication auth) {
        AuthPrincipal admin = requireAdmin(auth);
        List<Map<String, Object>> shifts = shiftService.listShifts(admin.tenantId()).stream()
                .map(ShiftService::toShiftDto)
                .toList();
        return ResponseEntity.ok(Map.of(
                "shifts", shifts,
                "assignments", shiftService.listAssignments(admin.tenantId()),
                "config", ShiftService.toConfigDto(shiftService.getOrCreateConfig(admin.tenantId()))
        ));
    }

    @PostMapping("/shifts")
    public ResponseEntity<?> createShift(@RequestBody Map<String, Object> body, Authentication auth) {
        AuthPrincipal admin = requireAdmin(auth);
        String name = body.get("name") != null ? body.get("name").toString() : "";
        String startTime = body.get("startTime") != null ? body.get("startTime").toString() : "";
        String endTime = body.get("endTime") != null ? body.get("endTime").toString() : "";
        Integer grace = body.get("graceMinutes") instanceof Number n ? n.intValue() : 15;
        Boolean active = body.get("active") instanceof Boolean b ? b : Boolean.TRUE;

        WorkShift created = shiftService.createShift(admin.tenantId(), name, startTime, endTime, grace, active, admin.subjectCode());
        return ResponseEntity.status(HttpStatus.CREATED).body(ShiftService.toShiftDto(created));
    }

    @PutMapping("/shifts/{id}")
    public ResponseEntity<?> updateShift(@PathVariable Long id, @RequestBody Map<String, Object> body, Authentication auth) {
        AuthPrincipal admin = requireAdmin(auth);
        String name = body.get("name") != null ? body.get("name").toString() : null;
        String startTime = body.get("startTime") != null ? body.get("startTime").toString() : null;
        String endTime = body.get("endTime") != null ? body.get("endTime").toString() : null;
        Integer grace = body.get("graceMinutes") instanceof Number n ? n.intValue() : null;
        Boolean active = body.get("active") instanceof Boolean b ? b : null;

        WorkShift updated = shiftService.updateShift(admin.tenantId(), id, name, startTime, endTime, grace, active, admin.subjectCode());
        return ResponseEntity.ok(ShiftService.toShiftDto(updated));
    }

    @DeleteMapping("/shifts/{id}")
    public ResponseEntity<?> deleteShift(@PathVariable Long id, Authentication auth) {
        AuthPrincipal admin = requireAdmin(auth);
        shiftService.deleteShift(admin.tenantId(), id, admin.subjectCode());
        return ResponseEntity.ok(Map.of("message", "Shift deleted."));
    }

    @PostMapping("/shifts/assign")
    public ResponseEntity<?> assignShift(@RequestBody Map<String, Object> body, Authentication auth) {
        AuthPrincipal admin = requireAdmin(auth);
        String employeeCode = body.get("employeeCode") != null ? body.get("employeeCode").toString() : "";
        Long shiftId = body.get("shiftId") instanceof Number n ? n.longValue() : null;
        if (employeeCode.isBlank() || shiftId == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "employeeCode and shiftId are required.");
        }
        return ResponseEntity.ok(shiftService.assignEmployeeToShift(admin.tenantId(), employeeCode, shiftId, admin.subjectCode()));
    }

    private AuthPrincipal requireAdmin(Authentication auth) {
        if (auth == null || !(auth.getPrincipal() instanceof AuthPrincipal p) || !p.isAdmin()) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Admin role required.");
        }
        return p;
    }
}
