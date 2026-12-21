package com.otms.employeeportal.database;

import org.bson.Document;
import org.bson.types.ObjectId;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.*;
import java.util.stream.Collectors;

@Service
public class OtmsExistingDbService {

    public static final String DEFAULT_TENANT_ID = "TNT-DEFAULT";
    private static final Logger log = LoggerFactory.getLogger(OtmsExistingDbService.class);

    private static final String EMPLOYEES_COLLECTION = "employees";
    private static final String ATTENDANCE_COLLECTION = "attendance";
    private static final String USERS_COLLECTION = "users";
    private static final String SETTINGS_COLLECTION = "company_settings";
    private static final String TENANTS_COLLECTION = "tenants";

    private final MongoTemplate mongoTemplate;

    public OtmsExistingDbService(MongoTemplate mongoTemplate) {
        this.mongoTemplate = mongoTemplate;
    }

    public record ExistingEmployee(
            String id,
            String tenantId,
            Integer employeeNumber,
            String empCode,
            String name,
            String email,
            String phone,
            String department,
            String designation,
            String status,
            String joinDate
    ) {}

    public record ExistingAttendance(
            String id,
            String employeeId,
            String date,
            String status,
            String remarks,
            String checkInTime
    ) {}

    public record ExistingSettings(
            String companyName,
            String workStartTime,
            String workEndTime
    ) {}

    public boolean isExistingDbReachable() {
        try {
            mongoTemplate.executeCommand(new Document("ping", 1));
            return true;
        } catch (Exception ex) {
            log.warn("Existing OTMS datastore ping failed: {}", ex.getMessage());
            return false;
        }
    }

    public boolean isTenantActive(String tenantId) {
        String tid = normalizeTenant(tenantId);
        try {
            Query q = Query.query(Criteria.where("tenantId").is(tid));
            Document doc = mongoTemplate.findOne(q, Document.class, TENANTS_COLLECTION);
            if (doc == null) return DEFAULT_TENANT_ID.equals(tid);
            String st = getText(doc, "status");
            return st == null || "ACTIVE".equalsIgnoreCase(st);
        } catch (Exception ex) {
            log.warn("Could not check tenant status for {}: {}", tid, ex.getMessage());
            return true;
        }
    }

    public List<ExistingEmployee> findAllEmployees() {
        return findAllEmployeesByTenant(null);
    }

    public List<ExistingEmployee> findAllEmployeesByTenant(String tenantId) {
        try {
            List<Document> documents;
            if (tenantId == null || tenantId.isBlank()) {
                documents = mongoTemplate.findAll(Document.class, EMPLOYEES_COLLECTION);
            } else {
                String tid = normalizeTenant(tenantId);
                Criteria crit = DEFAULT_TENANT_ID.equals(tid)
                        ? new Criteria().orOperator(Criteria.where("tenantId").is(tid), Criteria.where("tenantId").is(null), Criteria.where("tenantId").exists(false))
                        : Criteria.where("tenantId").is(tid);
                documents = mongoTemplate.find(Query.query(crit), Document.class, EMPLOYEES_COLLECTION);
            }
            return documents.stream().map(this::mapEmployee).toList();
        } catch (Exception ex) {
            log.error("Failed to fetch existing OTMS employees: {}", ex.getMessage());
            return Collections.emptyList();
        }
    }

    public Optional<ExistingEmployee> findByExternalId(String externalId) {
        if (externalId == null || externalId.isBlank()) return Optional.empty();
        try {
            String id = externalId.trim();
            Query query = ObjectId.isValid(id)
                    ? Query.query(Criteria.where("_id").is(new ObjectId(id)))
                    : Query.query(Criteria.where("_id").is(id));
            Document document = mongoTemplate.findOne(query, Document.class, EMPLOYEES_COLLECTION);
            return Optional.ofNullable(document).map(this::mapEmployee);
        } catch (Exception ex) {
            log.error("Failed to find employee by external ID {}: {}", externalId, ex.getMessage());
            return Optional.empty();
        }
    }

    public Optional<ExistingEmployee> findByEmployeeCode(String rawCode) {
        return findByEmployeeCode(DEFAULT_TENANT_ID, rawCode);
    }

    public Optional<ExistingEmployee> findByEmployeeCode(String tenantId, String rawCode) {
        if (rawCode == null || rawCode.isBlank()) return Optional.empty();
        String tid = normalizeTenant(tenantId);
        String cleaned = rawCode.trim().toUpperCase();
        try {
            Integer employeeNumber = extractEmployeeNumber(cleaned);
            Criteria tenantCrit = DEFAULT_TENANT_ID.equals(tid)
                    ? new Criteria().orOperator(Criteria.where("tenantId").is(tid), Criteria.where("tenantId").is(null), Criteria.where("tenantId").exists(false))
                    : Criteria.where("tenantId").is(tid);

            if (employeeNumber != null) {
                Query query = Query.query(new Criteria().andOperator(
                        tenantCrit,
                        Criteria.where("employeeNumber").in(employeeNumber, employeeNumber.toString())
                ));
                Document document = mongoTemplate.findOne(query, Document.class, EMPLOYEES_COLLECTION);
                if (document != null) return Optional.of(mapEmployee(document));
            }
            Query codeQuery = Query.query(new Criteria().andOperator(tenantCrit, Criteria.where("empCode").is(cleaned)));
            Document document = mongoTemplate.findOne(codeQuery, Document.class, EMPLOYEES_COLLECTION);
            return Optional.ofNullable(document).map(this::mapEmployee);
        } catch (Exception ex) {
            log.error("Failed to find employee using code {}: {}", rawCode, ex.getMessage());
            return Optional.empty();
        }
    }

    public List<ExistingEmployee> findByEmail(String tenantId, String email) {
        if (email == null || email.isBlank()) return Collections.emptyList();
        String target = email.trim().toLowerCase();
        return findAllEmployeesByTenant(tenantId).stream()
                .filter(e -> e.email() != null && e.email().trim().toLowerCase().equals(target))
                .toList();
    }

    public boolean adminUsernameExists(String username) {
        if (username == null || username.isBlank()) return false;
        try {
            return mongoTemplate.exists(Query.query(Criteria.where("username").is(username.trim())), USERS_COLLECTION);
        } catch (Exception ex) {
            return false;
        }
    }

    public List<ExistingAttendance> findAttendanceByEmployeeId(String employeeMongoId) {
        if (employeeMongoId == null || employeeMongoId.isBlank()) return Collections.emptyList();
        try {
            List<Document> documents = mongoTemplate.find(
                    Query.query(Criteria.where("employeeId").is(employeeMongoId)),
                    Document.class,
                    ATTENDANCE_COLLECTION
            );
            return documents.stream().map(this::mapAttendance).toList();
        } catch (Exception ex) {
            return Collections.emptyList();
        }
    }

    public List<Map<String, Object>> findAllEmployeesWithAttendance(String tenantId) {
        try {
            String tid = normalizeTenant(tenantId);
            List<ExistingEmployee> employees = findAllEmployeesByTenant(tid);
            Criteria crit = DEFAULT_TENANT_ID.equals(tid)
                    ? new Criteria().orOperator(Criteria.where("tenantId").is(tid), Criteria.where("tenantId").is(null), Criteria.where("tenantId").exists(false))
                    : Criteria.where("tenantId").is(tid);
            List<Document> attendanceDocuments = mongoTemplate.find(Query.query(crit), Document.class, ATTENDANCE_COLLECTION);

            Map<String, List<ExistingAttendance>> attendanceByEmployeeId = attendanceDocuments.stream()
                    .map(this::mapAttendance)
                    .filter(a -> a.employeeId() != null && !a.employeeId().isBlank())
                    .collect(Collectors.groupingBy(ExistingAttendance::employeeId));

            return employees.stream().map(employee -> {
                Map<String, Object> row = new LinkedHashMap<>();
                row.put("id", employee.id());
                row.put("tenantId", employee.tenantId());
                row.put("employeeNumber", employee.employeeNumber());
                row.put("empCode", employee.empCode());
                row.put("name", employee.name());
                row.put("email", employee.email());
                row.put("phone", employee.phone());
                row.put("department", employee.department());
                row.put("designation", employee.designation());
                row.put("status", employee.status());
                row.put("joinDate", employee.joinDate());
                row.put("attendance", attendanceByEmployeeId.getOrDefault(employee.id(), Collections.emptyList()));
                return row;
            }).toList();
        } catch (Exception ex) {
            return Collections.emptyList();
        }
    }

    public ExistingSettings getCompanySettings() {
        return getCompanySettings(DEFAULT_TENANT_ID);
    }

    public ExistingSettings getCompanySettings(String tenantId) {
        String tid = normalizeTenant(tenantId);
        try {
            Document document = mongoTemplate.findOne(Query.query(Criteria.where("tenantId").is(tid)), Document.class, SETTINGS_COLLECTION);
            if (document == null && DEFAULT_TENANT_ID.equals(tid)) {
                document = mongoTemplate.findById("default", Document.class, SETTINGS_COLLECTION);
            }
            if (document != null) {
                return new ExistingSettings(
                        getText(document, "companyName"),
                        getText(document, "workStartTime"),
                        getText(document, "workEndTime")
                );
            }
        } catch (Exception ex) {
            log.warn("Failed to load company settings for tenant {}: {}", tid, ex.getMessage());
        }
        return new ExistingSettings("OTMS", "09:30:00", "18:30:00");
    }

    public static String normalizeTenant(String tenantId) {
        return (tenantId != null && !tenantId.isBlank()) ? tenantId.trim().toUpperCase() : DEFAULT_TENANT_ID;
    }

    public static String formatCanonicalCode(Integer employeeNumber) {
        if (employeeNumber == null) return null;
        return String.format("EMP-%05d", employeeNumber);
    }

    public static Integer extractEmployeeNumber(String code) {
        if (code == null || code.isBlank()) return null;
        String cleaned = code.trim().toUpperCase();
        if (cleaned.startsWith("EMP-")) cleaned = cleaned.substring(4);
        else if (cleaned.startsWith("EMP")) cleaned = cleaned.substring(3);
        try {
            return Integer.parseInt(cleaned);
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    private ExistingAttendance mapAttendance(Document document) {
        Object idObject = document.get("_id");
        return new ExistingAttendance(
                idObject != null ? idObject.toString() : "",
                getText(document, "employeeId"),
                getText(document, "date"),
                getText(document, "status"),
                getText(document, "remarks"),
                getText(document, "checkInTime")
        );
    }

    private ExistingEmployee mapEmployee(Document document) {
        Object idObject = document.get("_id");
        String id = idObject != null ? idObject.toString() : "";
        String tenantId = getText(document, "tenantId");
        if (tenantId == null) tenantId = DEFAULT_TENANT_ID;
        Integer employeeNumber = getInteger(document, "employeeNumber");
        String empCode = getText(document, "empCode");
        if (empCode == null || empCode.isBlank()) {
            empCode = employeeNumber != null ? formatCanonicalCode(employeeNumber) : "EMP-" + id;
        }
        String designation = getText(document, "designation");
        if (designation == null || designation.isBlank()) designation = getText(document, "role");
        return new ExistingEmployee(
                id, tenantId, employeeNumber, empCode,
                getText(document, "name"), getText(document, "email"), getText(document, "phone"),
                getText(document, "department"), designation, getText(document, "status"), getText(document, "joinDate")
        );
    }

    private String getText(Document document, String field) {
        Object value = document.get(field);
        if (value == null) return null;
        String result = value.toString().trim();
        return result.isEmpty() ? null : result;
    }

    private Integer getInteger(Document document, String field) {
        Object value = document.get(field);
        if (value == null) return null;
        try {
            if (value instanceof Number number) return new BigDecimal(number.toString()).intValueExact();
            return new BigDecimal(value.toString().trim()).intValueExact();
        } catch (NumberFormatException | ArithmeticException ex) {
            return null;
        }
    }
}
