package com.otms.attendance.controller;

import com.otms.attendance.dto.Dtos.EmployeeRequest;
import com.otms.attendance.dto.Dtos.StatusUpdateRequest;
import com.otms.attendance.model.Employee;
import com.otms.attendance.repository.EmployeeRepository;
import com.otms.attendance.security.JwtAuthFilter.AuthPrincipal;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Set;

@RestController
@RequestMapping("/api/employees")
public class EmployeeController {

    private static final Set<String> VALID_STATUSES = Set.of("active", "deactivated", "terminated");
    private final EmployeeRepository employeeRepository;

    public EmployeeController(EmployeeRepository employeeRepository) {
        this.employeeRepository = employeeRepository;
    }

    @GetMapping
    public List<Employee> list(
            @RequestParam(required = false, defaultValue = "") String search,
            @RequestParam(required = false, defaultValue = "") String department,
            @RequestParam(required = false, defaultValue = "") String status,
            Authentication auth) {

        String tenantId = resolveTenant(auth);
        String q = search.trim().toLowerCase();
        String dept = department.trim();
        String st = status.trim();

        return employeeRepository.findByTenantIdOrderByEmployeeNumberAsc(tenantId).stream()
                .filter(e -> {
                    if (!q.isEmpty()) {
                        String name = e.getName() != null ? e.getName().toLowerCase() : "";
                        String email = e.getEmail() != null ? e.getEmail().toLowerCase() : "";
                        String code = e.getEmpCode().toLowerCase();
                        if (!name.contains(q) && !email.contains(q) && !code.contains(q)) return false;
                    }
                    if (!dept.isEmpty() && !dept.equals(e.getDepartment())) return false;
                    if (!st.isEmpty() && !st.equals(e.getStatus())) return false;
                    return true;
                })
                .toList();
    }

    @GetMapping("/{id}")
    public ResponseEntity<?> getById(@PathVariable String id, Authentication auth) {
        String tenantId = resolveTenant(auth);
        return employeeRepository.findByIdAndTenantId(id, tenantId)
                .<ResponseEntity<?>>map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of("message", "Employee not found")));
    }

    @PostMapping
    public ResponseEntity<?> create(@RequestBody EmployeeRequest req, Authentication auth) {
        if (req.name() == null || req.name().isBlank()) {
            return ResponseEntity.badRequest().body(Map.of("message", "Employee name is required."));
        }
        String tenantId = resolveTenant(auth);
        int nextNumber = employeeRepository.findTopByTenantIdOrderByEmployeeNumberDesc(tenantId)
                .map(e -> (e.getEmployeeNumber() != null ? e.getEmployeeNumber() : 0) + 1)
                .orElse(1);

        Employee emp = new Employee();
        emp.setTenantId(tenantId);
        emp.setEmployeeNumber(nextNumber);
        emp.setName(req.name().trim());
        emp.setEmail(req.email() != null ? req.email().trim() : "");
        emp.setPhone(req.phone() != null ? req.phone().trim() : "");
        emp.setDepartment(req.department() != null ? req.department().trim() : "");
        emp.setRole(req.role() != null ? req.role().trim() : "");
        emp.setJoinDate(req.joinDate() != null && !req.joinDate().isBlank() ? req.joinDate() : LocalDate.now().toString());
        emp.setStatus(req.status() != null && VALID_STATUSES.contains(req.status()) ? req.status() : "active");
        emp.setCreatedAt(Instant.now());
        emp.setUpdatedAt(Instant.now());
        return ResponseEntity.status(HttpStatus.CREATED).body(employeeRepository.save(emp));
    }

    @PutMapping("/{id}")
    public ResponseEntity<?> update(@PathVariable String id, @RequestBody EmployeeRequest req, Authentication auth) {
        String tenantId = resolveTenant(auth);
        Employee emp = employeeRepository.findByIdAndTenantId(id, tenantId).orElse(null);
        if (emp == null) return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of("message", "Employee not found"));
        if (req.name() == null || req.name().isBlank()) return ResponseEntity.badRequest().body(Map.of("message", "Employee name is required."));
        emp.setName(req.name().trim());
        emp.setEmail(req.email() != null ? req.email().trim() : "");
        emp.setPhone(req.phone() != null ? req.phone().trim() : "");
        emp.setDepartment(req.department() != null ? req.department().trim() : "");
        emp.setRole(req.role() != null ? req.role().trim() : "");
        emp.setJoinDate(req.joinDate() != null && !req.joinDate().isBlank() ? req.joinDate() : emp.getJoinDate());
        if (req.status() != null && VALID_STATUSES.contains(req.status())) emp.setStatus(req.status());
        emp.setUpdatedAt(Instant.now());
        return ResponseEntity.ok(employeeRepository.save(emp));
    }

    @PatchMapping("/{id}/status")
    public ResponseEntity<?> updateStatus(@PathVariable String id, @RequestBody StatusUpdateRequest req, Authentication auth) {
        if (req.status() == null || !VALID_STATUSES.contains(req.status())) {
            return ResponseEntity.badRequest().body(Map.of("message", "Invalid status. Must be active, deactivated, or terminated."));
        }
        String tenantId = resolveTenant(auth);
        Employee emp = employeeRepository.findByIdAndTenantId(id, tenantId).orElse(null);
        if (emp == null) return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of("message", "Employee not found"));
        emp.setStatus(req.status());
        emp.setUpdatedAt(Instant.now());
        return ResponseEntity.ok(employeeRepository.save(emp));
    }

    private String resolveTenant(Authentication auth) {
        if (auth != null && auth.getPrincipal() instanceof AuthPrincipal p && p.tenantId() != null) {
            return p.tenantId();
        }
        return "TNT-DEFAULT";
    }
}
