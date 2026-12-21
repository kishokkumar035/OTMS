package com.otms.employeeportal.notification;

import com.otms.employeeportal.exception.ApiException;
import com.otms.employeeportal.security.JwtAuthFilter.AuthPrincipal;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/employee/notifications")
public class EmployeeNotificationController {

    private final NotificationService notificationService;

    public EmployeeNotificationController(NotificationService notificationService) {
        this.notificationService = notificationService;
    }

    @GetMapping
    public ResponseEntity<?> list(Authentication auth) {
        AuthPrincipal p = requireEmployee(auth);
        List<Map<String, Object>> items = notificationService.getMyNotifications(p.accountId()).stream()
                .map(n -> Map.<String, Object>of(
                        "id", n.getId(),
                        "title", n.getTitle(),
                        "description", n.getDescription(),
                        "category", n.getCategory(),
                        "read", n.isRead(),
                        "createdAt", n.getCreatedAt()
                ))
                .toList();
        return ResponseEntity.ok(Map.of(
                "unreadCount", notificationService.countMyUnread(p.accountId()),
                "notifications", items
        ));
    }

    @PatchMapping("/{id}/read")
    public ResponseEntity<?> markRead(@PathVariable Long id, Authentication auth) {
        AuthPrincipal p = requireEmployee(auth);
        EmployeeNotification n = notificationService.markEmployeeNotificationRead(p.accountId(), id);
        return ResponseEntity.ok(Map.of("id", n.getId(), "read", n.isRead()));
    }

    private AuthPrincipal requireEmployee(Authentication auth) {
        if (auth == null || !(auth.getPrincipal() instanceof AuthPrincipal p) || !p.isEmployee()) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "Employee authentication required.");
        }
        return p;
    }
}
