package com.otms.employeeportal.notification;

import com.otms.employeeportal.authentication.EmployeeAccount;
import com.otms.employeeportal.authentication.EmployeeAccountRepository;
import com.otms.employeeportal.exception.ApiException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

@Service
public class NotificationService {

    private final EmployeeNotificationRepository employeeNotificationRepository;
    private final AdminNotificationRepository adminNotificationRepository;
    private final EmployeeAccountRepository accountRepository;
    private final Map<String, CopyOnWriteArrayList<SseEmitter>> adminEmittersByTenant = new ConcurrentHashMap<>();

    public NotificationService(
            EmployeeNotificationRepository employeeNotificationRepository,
            AdminNotificationRepository adminNotificationRepository,
            EmployeeAccountRepository accountRepository) {
        this.employeeNotificationRepository = employeeNotificationRepository;
        this.adminNotificationRepository = adminNotificationRepository;
        this.accountRepository = accountRepository;
    }

    public void notifyEmployee(Long accountId, String title, String description, String category) {
        EmployeeAccount account = accountRepository.findById(accountId).orElse(null);
        if (account == null) return;
        EmployeeNotification n = new EmployeeNotification();
        n.setAccount(account);
        n.setTitle(title);
        n.setDescription(description);
        n.setCategory(category);
        n.setRead(false);
        n.setCreatedAt(Instant.now());
        employeeNotificationRepository.save(n);
    }

    public void notifyAllActiveEmployees(String tenantId, String title, String description, String category) {
        List<EmployeeAccount> accounts = accountRepository.findByTenantId(tenantId);
        for (EmployeeAccount acc : accounts) {
            if ("ACTIVE".equalsIgnoreCase(acc.getAccountStatus())) {
                EmployeeNotification n = new EmployeeNotification();
                n.setAccount(acc);
                n.setTitle(title);
                n.setDescription(description);
                n.setCategory(category);
                n.setRead(false);
                n.setCreatedAt(Instant.now());
                employeeNotificationRepository.save(n);
            }
        }
    }

    public AdminNotification notifyAdmin(String tenantId, String title, String description, String category, String employeeCode) {
        String tid = (tenantId != null && !tenantId.isBlank()) ? tenantId : "TNT-DEFAULT";
        AdminNotification n = new AdminNotification();
        n.setTenantId(tid);
        n.setTitle(title);
        n.setDescription(description);
        n.setCategory(category);
        n.setEmployeeCode(employeeCode);
        n.setRead(false);
        n.setCreatedAt(Instant.now());
        AdminNotification saved = adminNotificationRepository.save(n);
        broadcastAdminEvent(tid, saved);
        return saved;
    }

    public SseEmitter subscribeAdmin(String tenantId) {
        String tid = (tenantId != null && !tenantId.isBlank()) ? tenantId : "TNT-DEFAULT";
        SseEmitter emitter = new SseEmitter(0L);
        var list = adminEmittersByTenant.computeIfAbsent(tid, k -> new CopyOnWriteArrayList<>());
        list.add(emitter);
        emitter.onCompletion(() -> list.remove(emitter));
        emitter.onTimeout(() -> list.remove(emitter));
        emitter.onError(e -> list.remove(emitter));
        try {
            emitter.send(SseEmitter.event().name("connected").data("ok"));
        } catch (IOException ignored) {
            list.remove(emitter);
        }
        return emitter;
    }

    private void broadcastAdminEvent(String tenantId, AdminNotification notification) {
        var list = adminEmittersByTenant.get(tenantId);
        if (list == null) return;
        for (SseEmitter emitter : list) {
            try {
                emitter.send(SseEmitter.event().name("notification").data(notification));
            } catch (IOException ex) {
                list.remove(emitter);
            }
        }
    }

    public List<EmployeeNotification> getMyNotifications(Long accountId) {
        return employeeNotificationRepository.findByAccountIdOrderByCreatedAtDesc(accountId);
    }

    public long countMyUnread(Long accountId) {
        return employeeNotificationRepository.countByAccountIdAndReadFalse(accountId);
    }

    public EmployeeNotification markEmployeeNotificationRead(Long accountId, Long notificationId) {
        EmployeeNotification n = employeeNotificationRepository.findByIdAndAccountId(notificationId, accountId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Notification not found."));
        n.setRead(true);
        return employeeNotificationRepository.save(n);
    }

    public List<AdminNotification> getAdminNotifications(String tenantId) {
        return adminNotificationRepository.findTop100ByTenantIdOrderByCreatedAtDesc(tenantId);
    }

    public long countAdminUnread(String tenantId) {
        return adminNotificationRepository.countByTenantIdAndReadFalse(tenantId);
    }

    public AdminNotification markAdminNotificationRead(String tenantId, Long id) {
        AdminNotification n = adminNotificationRepository.findByIdAndTenantId(id, tenantId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Notification not found."));
        n.setRead(true);
        return adminNotificationRepository.save(n);
    }

    public void markAllAdminRead(String tenantId) {
        List<AdminNotification> list = adminNotificationRepository.findTop100ByTenantIdOrderByCreatedAtDesc(tenantId);
        list.stream().filter(n -> !n.isRead()).forEach(n -> n.setRead(true));
        adminNotificationRepository.saveAll(list);
    }
}
