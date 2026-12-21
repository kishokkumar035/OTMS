package com.otms.employeeportal.mobileadmin;

import com.otms.employeeportal.authentication.EmployeeAuthService;
import com.otms.employeeportal.database.OtmsExistingDbService;
import com.otms.employeeportal.exception.ApiException;
import com.otms.employeeportal.otp.OtpService;
import com.otms.employeeportal.security.JwtService;
import org.bson.Document;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.security.SecureRandom;
import java.time.Instant;
import java.util.*;

@Service
public class MongoAdminAuthService {

    private static final int MAX_FAILED_ATTEMPTS = 5;
    private static final long LOCK_SECONDS = 900;
    private static final long REFRESH_TTL_SECONDS = 7 * 24 * 3600L;

    private static final String USERS_COLLECTION = "users";
    private static final String TENANTS_COLLECTION = "tenants";
    private static final String ADMIN_SESSIONS_COLLECTION = "admin_refresh_sessions";

    private final MongoTemplate mongoTemplate;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final OtmsExistingDbService existingDbService;
    private final OtpService otpService;
    private final SecureRandom secureRandom = new SecureRandom();

    public MongoAdminAuthService(
            MongoTemplate mongoTemplate,
            PasswordEncoder passwordEncoder,
            JwtService jwtService,
            OtmsExistingDbService existingDbService,
            OtpService otpService) {
        this.mongoTemplate = mongoTemplate;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.existingDbService = existingDbService;
        this.otpService = otpService;
    }

    public Map<String, Object> login(String username, String password) {
        if (username == null || username.isBlank() || password == null || password.isBlank()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "MISSING_CREDENTIALS", "Username and password are required.");
        }
        Document user = findUserByUsernameIgnoreCase(username.trim());
        if (user == null) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "INVALID_CREDENTIALS", "Invalid admin username or password.");
        }

        Date lockedUntilDate = user.getDate("lockedUntil");
        if (lockedUntilDate != null && lockedUntilDate.toInstant().isAfter(Instant.now())) {
            throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, "ACCOUNT_LOCKED",
                    "Account temporarily locked due to repeated failed attempts. Try again later.");
        }

        String storedHash = user.getString("password");
        if (storedHash == null || !passwordEncoder.matches(password, storedHash)) {
            int fails = (user.getInteger("failedLoginAttempts", 0)) + 1;
            Update upd = new Update().set("failedLoginAttempts", fails);
            if (fails >= MAX_FAILED_ATTEMPTS) {
                upd.set("lockedUntil", Date.from(Instant.now().plusSeconds(LOCK_SECONDS)));
            }
            mongoTemplate.updateFirst(Query.query(Criteria.where("_id").is(user.get("_id"))), upd, USERS_COLLECTION);
            throw new ApiException(HttpStatus.UNAUTHORIZED, "INVALID_CREDENTIALS", "Invalid admin username or password.");
        }

        String tenantId = OtmsExistingDbService.normalizeTenant(user.getString("tenantId"));
        if (!existingDbService.isTenantActive(tenantId)) {
            throw new ApiException(HttpStatus.FORBIDDEN, "TENANT_SUSPENDED",
                    "Your company workspace is currently suspended. Contact platform support.");
        }

        mongoTemplate.updateFirst(
                Query.query(Criteria.where("_id").is(user.get("_id"))),
                new Update().set("failedLoginAttempts", 0).unset("lockedUntil"),
                USERS_COLLECTION
        );

        return issueAdminSessionPayload(user, tenantId);
    }

    public Map<String, Object> refresh(String refreshToken) {
        if (refreshToken == null || refreshToken.isBlank()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "MISSING_REFRESH_TOKEN", "Refresh token is required.");
        }
        String hash = EmployeeAuthService.sha256(refreshToken.trim());
        Document session = mongoTemplate.findOne(
                Query.query(Criteria.where("tokenHash").is(hash)), Document.class, ADMIN_SESSIONS_COLLECTION);
        if (session == null || Boolean.TRUE.equals(session.getBoolean("revoked"))) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "SESSION_EXPIRED", "Admin session expired. Please log in again.");
        }
        Date exp = session.getDate("expiresAt");
        if (exp == null || exp.toInstant().isBefore(Instant.now())) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "SESSION_EXPIRED", "Admin session expired. Please log in again.");
        }

        String userId = session.getString("userId");
        Document user = findUserById(userId);
        if (user == null) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "USER_NOT_FOUND", "Admin user not found.");
        }
        String tenantId = OtmsExistingDbService.normalizeTenant(session.getString("tenantId"));
        if (!existingDbService.isTenantActive(tenantId)) {
            throw new ApiException(HttpStatus.FORBIDDEN, "TENANT_SUSPENDED", "Company workspace suspended.");
        }

        String uid = user.get("_id").toString();
        String uname = user.getString("username");
        String fullName = user.getString("fullName");
        String role = user.getString("role");
        String companyName = resolveCompanyName(tenantId);
        String accessToken = jwtService.generateAdminToken(uid, uname, fullName, role, tenantId);

        Map<String, Object> userMap = buildAdminProfileMap(uid, uname, fullName, role, tenantId, companyName);
        return Map.of("token", accessToken, "refreshToken", refreshToken.trim(), "user", userMap);
    }

    public Map<String, Object> issueAdminSessionForApprovedQr(String username, String tenantId) {
        Document user = findUserByUsernameIgnoreCase(username);
        if (user == null) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "USER_NOT_FOUND", "Admin user not found.");
        }
        String resolvedTenant = OtmsExistingDbService.normalizeTenant(
                user.getString("tenantId") != null ? user.getString("tenantId") : tenantId);
        if (!existingDbService.isTenantActive(resolvedTenant)) {
            throw new ApiException(HttpStatus.FORBIDDEN, "TENANT_SUSPENDED", "Company workspace suspended.");
        }
        return issueAdminSessionPayload(user, resolvedTenant);
    }

    public void logout(String userId, String refreshToken) {
        if (refreshToken != null && !refreshToken.isBlank()) {
            mongoTemplate.updateFirst(
                    Query.query(Criteria.where("tokenHash").is(EmployeeAuthService.sha256(refreshToken.trim()))),
                    new Update().set("revoked", true),
                    ADMIN_SESSIONS_COLLECTION
            );
        } else if (userId != null && !userId.isBlank()) {
            mongoTemplate.updateMulti(
                    Query.query(Criteria.where("userId").is(userId).and("revoked").is(false)),
                    new Update().set("revoked", true),
                    ADMIN_SESSIONS_COLLECTION
            );
        }
    }

    public Map<String, Object> requestChangePasswordOtp(String username) {
        Document user = findUserByUsernameIgnoreCase(username);
        if (user == null) {
            throw new ApiException(HttpStatus.NOT_FOUND, "Admin user not found.");
        }
        String tenantId = OtmsExistingDbService.normalizeTenant(user.getString("tenantId"));
        return otpService.issueOtp(
                tenantId, "ADMIN", user.getString("username"),
                user.getString("email"), user.getString("fullName"), OtpService.PURPOSE_CHANGE_PASSWORD);
    }

    public Map<String, Object> verifyChangePasswordOtp(String username, String otp) {
        Document user = findUserByUsernameIgnoreCase(username);
        if (user == null) {
            throw new ApiException(HttpStatus.NOT_FOUND, "Admin user not found.");
        }
        String tenantId = OtmsExistingDbService.normalizeTenant(user.getString("tenantId"));
        String vt = otpService.verifyOtp(tenantId, "ADMIN", user.getString("username"), OtpService.PURPOSE_CHANGE_PASSWORD, otp);
        return Map.of("verified", true, "verificationToken", vt);
    }

    public Map<String, Object> issueAdminSessionPayload(Document user, String tenantId) {
        String uid = user.get("_id").toString();
        String uname = user.getString("username");
        String fullName = user.getString("fullName");
        String role = user.getString("role");
        String companyName = resolveCompanyName(tenantId);

        String accessToken = jwtService.generateAdminToken(uid, uname, fullName, role, tenantId);
        byte[] bytes = new byte[32];
        secureRandom.nextBytes(bytes);
        String rawRefresh = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);

        Document sessionDoc = new Document()
                .append("tokenHash", EmployeeAuthService.sha256(rawRefresh))
                .append("userId", uid)
                .append("tenantId", tenantId)
                .append("expiresAt", Date.from(Instant.now().plusSeconds(REFRESH_TTL_SECONDS)))
                .append("revoked", false)
                .append("createdAt", new Date());
        mongoTemplate.insert(sessionDoc, ADMIN_SESSIONS_COLLECTION);

        Map<String, Object> userMap = buildAdminProfileMap(uid, uname, fullName, role, tenantId, companyName);
        Map<String, Object> res = new LinkedHashMap<>();
        res.put("token", accessToken);
        res.put("refreshToken", rawRefresh);
        res.put("user", userMap);
        return res;
    }

    private Map<String, Object> buildAdminProfileMap(String id, String username, String fullName, String role, String tenantId, String companyName) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", id);
        m.put("username", username);
        m.put("fullName", fullName != null ? fullName : username);
        m.put("role", role != null ? role : "admin");
        m.put("tenantId", tenantId);
        m.put("companyName", companyName);
        return m;
    }

    private Document findUserByUsernameIgnoreCase(String username) {
        return mongoTemplate.findOne(
                Query.query(Criteria.where("username").regex("^" + java.util.regex.Pattern.quote(username) + "$", "i")),
                Document.class, USERS_COLLECTION);
    }

    private Document findUserById(String userId) {
        if (userId == null) return null;
        if (org.bson.types.ObjectId.isValid(userId)) {
            Document d = mongoTemplate.findById(new org.bson.types.ObjectId(userId), Document.class, USERS_COLLECTION);
            if (d != null) return d;
        }
        return mongoTemplate.findOne(Query.query(Criteria.where("_id").is(userId)), Document.class, USERS_COLLECTION);
    }

    private String resolveCompanyName(String tenantId) {
        Document tenant = mongoTemplate.findOne(Query.query(Criteria.where("tenantId").is(tenantId)), Document.class, TENANTS_COLLECTION);
        if (tenant != null && tenant.getString("companyName") != null) return tenant.getString("companyName");
        return existingDbService.getCompanySettings(tenantId).companyName();
    }
}
