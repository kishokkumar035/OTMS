package com.otms.attendance.config;

import com.otms.attendance.model.AttendanceRecord;
import com.otms.attendance.model.CompanySettings;
import com.otms.attendance.model.Employee;
import com.otms.attendance.model.Tenant;
import com.otms.attendance.model.User;
import com.otms.attendance.repository.AttendanceRepository;
import com.otms.attendance.repository.CompanySettingsRepository;
import com.otms.attendance.repository.EmployeeRepository;
import com.otms.attendance.repository.TenantRepository;
import com.otms.attendance.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.util.List;

@Component
public class DataSeeder implements CommandLineRunner {

    public static final String DEFAULT_TENANT_ID = "TNT-DEFAULT";
    private static final Logger log = LoggerFactory.getLogger(DataSeeder.class);

    private final UserRepository userRepository;
    private final EmployeeRepository employeeRepository;
    private final AttendanceRepository attendanceRepository;
    private final CompanySettingsRepository settingsRepository;
    private final TenantRepository tenantRepository;
    private final PasswordEncoder passwordEncoder;
    private final MongoTemplate mongoTemplate;

    public DataSeeder(
            UserRepository userRepository,
            EmployeeRepository employeeRepository,
            AttendanceRepository attendanceRepository,
            CompanySettingsRepository settingsRepository,
            TenantRepository tenantRepository,
            PasswordEncoder passwordEncoder,
            MongoTemplate mongoTemplate) {
        this.userRepository = userRepository;
        this.employeeRepository = employeeRepository;
        this.attendanceRepository = attendanceRepository;
        this.settingsRepository = settingsRepository;
        this.tenantRepository = tenantRepository;
        this.passwordEncoder = passwordEncoder;
        this.mongoTemplate = mongoTemplate;
    }

    @Override
    public void run(String... args) {
        migrateLegacyIndexesAndTenantIds();

        if (tenantRepository.findByTenantIdIgnoreCase(DEFAULT_TENANT_ID).isEmpty()) {
            Tenant t = new Tenant();
            t.setTenantId(DEFAULT_TENANT_ID);
            t.setCompanyName("OTMS");
            t.setIndustry("Technology & Workforce Management");
            t.setEmail("hr@otms.io");
            t.setPhone("+91 98765 43210");
            t.setAddress("OTMS Tech Park, Innovation Avenue, Bengaluru");
            t.setPlan("ENTERPRISE");
            t.setStatus("ACTIVE");
            tenantRepository.save(t);
        }

        // Platform Owner / Super Admin account
        userRepository.findByUsernameIgnoreCase("kishok").ifPresentOrElse(
                u -> {
                    boolean changed = false;
                    if (!"super_admin".equalsIgnoreCase(u.getRole())) {
                        u.setRole("super_admin");
                        changed = true;
                    }
                    if (u.getTenantId() == null || u.getTenantId().isBlank()) {
                        u.setTenantId(DEFAULT_TENANT_ID);
                        changed = true;
                    }
                    if (changed) userRepository.save(u);
                },
                () -> userRepository.save(new User("kishok", passwordEncoder.encode("Admin@123"), "Kishok Owner", "super_admin", DEFAULT_TENANT_ID))
        );

        // Default Client Admin account
        if (userRepository.findByUsernameIgnoreCase("kishokkumar").isEmpty()) {
            userRepository.save(new User("kishokkumar", passwordEncoder.encode("batman@1624"), "Kishok Kumar", "admin", DEFAULT_TENANT_ID));
        }

        if (settingsRepository.findById("default").isEmpty() && settingsRepository.findByTenantId(DEFAULT_TENANT_ID).isEmpty()) {
            CompanySettings settings = new CompanySettings();
            settings.setId("default");
            settings.setTenantId(DEFAULT_TENANT_ID);
            settings.setCompanyName("OTMS");
            settings.setCompanyTagline("Office Time Management System");
            settings.setAddress("OTMS Tech Park, Innovation Avenue, Bengaluru");
            settings.setPhone("+91 98765 43210");
            settings.setEmail("hr@otms.io");
            settings.setWorkStartTime("09:30:00");
            settings.setWorkEndTime("18:30:00");
            settings.setDevelopedBy("OTMS Engineering");
            settings.setAppVersion("v2.1.0");
            settingsRepository.save(settings);
        }

        if (employeeRepository.count() == 0) {
            List<Employee> seeds = List.of(
                    createEmp(1, "Aarav Sharma", "aarav@otms.io", "9845011101", "Software Development", "Software Engineer", "active", "2024-03-15"),
                    createEmp(2, "Priya Nair", "priya@otms.io", "9845011102", "Cybersecurity", "Cybersecurity Analyst", "active", "2024-05-01"),
                    createEmp(3, "Vikram Menon", "vikram@otms.io", "9845011103", "Data & Analytics", "System Analyst", "active", "2024-07-10"),
                    createEmp(4, "Divya Krishnan", "divya@otms.io", "9845011104", "Quality Assurance (QA)", "QA Tester", "active", "2024-09-02"),
                    createEmp(5, "Rohan Verma", "rohan@otms.io", "9845011105", "IT Operations (IT Ops)", "DevOps Engineer", "active", "2025-01-12"),
                    createEmp(6, "Meera Iyer", "meera@otms.io", "9845011106", "Project Management Office (PMO)", "Project Manager", "active", "2025-02-20"),
                    createEmp(7, "Karthik Raj", "karthik@otms.io", "9845011107", "Network & Infrastructure", "Network Administrator", "deactivated", "2024-01-18"),
                    createEmp(8, "Sanjay Patel", "sanjay@otms.io", "9845011108", "Technical Support", "IT Support Specialist", "terminated", "2023-11-05")
            );
            List<Employee> saved = employeeRepository.saveAll(seeds);
            List<Employee> active = saved.stream().filter(e -> "active".equals(e.getStatus())).toList();

            String[] pattern = {"present", "present", "present", "present", "late", "permission", "absent"};
            LocalDate today = LocalDate.now();
            for (int d = 6; d >= 0; d--) {
                LocalDate day = today.minusDays(d);
                String dateStr = day.toString();
                for (int i = 0; i < active.size(); i++) {
                    if (d == 0 && i >= active.size() - 2) continue;
                    String status = pattern[(i + d) % pattern.length];
                    AttendanceRecord rec = new AttendanceRecord();
                    rec.setTenantId(DEFAULT_TENANT_ID);
                    rec.setEmployeeId(active.get(i).getId());
                    rec.setDate(dateStr);
                    rec.setStatus(status);
                    rec.setRemarks(status.equals("permission") ? "Approved personal errand" : "");
                    if (status.equals("present")) rec.setCheckInTime("09:18:00");
                    if (status.equals("late")) rec.setCheckInTime("09:47:00");
                    attendanceRepository.save(rec);
                }
            }
        }
    }

    private void migrateLegacyIndexesAndTenantIds() {
        try {
            Query missingTenant = Query.query(new Criteria().orOperator(
                    Criteria.where("tenantId").is(null),
                    Criteria.where("tenantId").exists(false)
            ));
            Update setDefault = new Update().set("tenantId", DEFAULT_TENANT_ID);
            for (String col : List.of("users", "employees", "attendance", "company_settings", "attendance_cleanup_history")) {
                mongoTemplate.updateMulti(missingTenant, setDefault, col);
            }
            // Drop legacy single-field unique indexes so multi-tenant compound indexes apply cleanly
            try { mongoTemplate.indexOps("employees").dropIndex("employeeNumber"); } catch (Exception ignored) {}
            try { mongoTemplate.indexOps("employees").dropIndex("employeeNumber_1"); } catch (Exception ignored) {}
            try { mongoTemplate.indexOps("attendance").dropIndex("emp_date_unique"); } catch (Exception ignored) {}
        } catch (Exception ex) {
            log.warn("Legacy tenant migration skipped/partial: {}", ex.getMessage());
        }
    }

    private Employee createEmp(int num, String name, String email, String phone, String dept, String role, String status, String joinDate) {
        Employee e = new Employee();
        e.setTenantId(DEFAULT_TENANT_ID);
        e.setEmployeeNumber(num);
        e.setName(name);
        e.setEmail(email);
        e.setPhone(phone);
        e.setDepartment(dept);
        e.setRole(role);
        e.setStatus(status);
        e.setJoinDate(joinDate);
        return e;
    }
}
