package com.example.gradingsystem.config;

import com.example.gradingsystem.model.Student;
import com.example.gradingsystem.model.UserAccount;
import com.example.gradingsystem.model.UserRole;
import com.example.gradingsystem.repository.StudentRepository;
import com.example.gradingsystem.repository.UserAccountRepository;
import com.example.gradingsystem.service.AuditService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.core.annotation.Order;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Component
@Profile("api")
@Order(6)
public class DemoUserAccountInitializer implements CommandLineRunner {
    private static final Logger logger = LoggerFactory.getLogger(DemoUserAccountInitializer.class);
    private static final List<String> STUDENT_NAMES = List.of(
            "Sinh viên 01",
            "Sinh viên 02",
            "Nguyễn Minh Anh",
            "Trần Gia Bảo",
            "Lê Hoàng Yến",
            "Phạm Quốc Huy",
            "Vũ Khánh Linh",
            "Đỗ Nhật Nam"
    );

    private final UserAccountRepository accounts;
    private final StudentRepository students;
    private final PasswordEncoder passwordEncoder;
    private final AuditService auditService;
    private final String configuredPassword;

    public DemoUserAccountInitializer(UserAccountRepository accounts,
                                      StudentRepository students,
                                      PasswordEncoder passwordEncoder,
                                      AuditService auditService,
                                      @Value("${app.demo-password:}") String configuredPassword) {
        this.accounts = accounts;
        this.students = students;
        this.passwordEncoder = passwordEncoder;
        this.auditService = auditService;
        this.configuredPassword = configuredPassword;
    }

    @Override
    @Transactional
    public void run(String... args) {
        Map<String, Student> studentsByName = students.findAll().stream()
                .collect(Collectors.toMap(Student::getName, student -> student));
        List<UserSeed> seeds = new ArrayList<>();
        seeds.add(new UserSeed("admin", "Quản trị viên", UserRole.ADMIN, null));
        seeds.add(new UserSeed("giangvien", "Giảng viên", UserRole.TEACHER, null));
        migrateUsername("teacher.demo", "giangvien", "Giảng viên");
        for (int index = 0; index < STUDENT_NAMES.size(); index++) {
            String studentName = STUDENT_NAMES.get(index);
            Student student = java.util.Optional.ofNullable(studentsByName.get(studentName))
                    .orElseThrow(() -> new IllegalStateException("Seed student is missing: " + studentName));
            String legacyUsername = "student%02d".formatted(index + 1);
            String username = "hocsinh%02d".formatted(index + 1);
            migrateUsername(legacyUsername, username, studentName);
            seeds.add(new UserSeed(
                    username,
                    studentName,
                    UserRole.STUDENT,
                    student
            ));
        }

        List<UserSeed> missing = seeds.stream()
                .filter(seed -> accounts.findByUsernameIgnoreCase(seed.username()).isEmpty())
                .toList();

        String password = configuredPassword;
        if (!missing.isEmpty() && (password == null || password.isBlank())) {
            password = generatePassword();
            logger.warn("Generated one-time demo password for new sample accounts: {}", password);
        }

        for (UserSeed seed : seeds) {
            var existing = accounts.findByUsernameIgnoreCase(seed.username());
            if (existing.isEmpty()) {
                UserAccount account = accounts.save(new UserAccount(
                        seed.username(),
                        seed.displayName(),
                        passwordEncoder.encode(password),
                        seed.role(),
                        seed.student()
                ));
                auditService.recordSystem("USER_ACCOUNT_CREATED", "UserAccount", account.getId(), Map.of(
                        "username", account.getUsername(),
                        "role", account.getRole().name()
                ));
            } else {
                UserAccount account = existing.get();
                if (!account.getDisplayName().equals(seed.displayName())) {
                    account.updateIdentity(seed.username(), seed.displayName());
                }
                if (configuredPassword != null && !configuredPassword.isBlank()
                        && !passwordEncoder.matches(configuredPassword, account.getPassword())) {
                    account.updatePasswordHash(passwordEncoder.encode(configuredPassword));
                    auditService.recordSystem("DEMO_ACCOUNT_PASSWORD_CONFIGURED", "UserAccount", account.getId(),
                            Map.of("username", account.getUsername()));
                }
            }
        }
    }

    private void migrateUsername(String oldUsername, String newUsername, String displayName) {
        var oldAccount = accounts.findByUsernameIgnoreCase(oldUsername);
        if (oldAccount.isEmpty()) return;

        var newAccount = accounts.findByUsernameIgnoreCase(newUsername);
        if (newAccount.isPresent() && !newAccount.get().getId().equals(oldAccount.get().getId())) {
            throw new IllegalStateException("Cannot rename account because username already exists: " + newUsername);
        }

        oldAccount.get().updateIdentity(newUsername, displayName);
        auditService.recordSystem("USER_ACCOUNT_RENAMED", "UserAccount", oldAccount.get().getId(), Map.of(
                "from", oldUsername,
                "to", newUsername
        ));
    }

    private String generatePassword() {
        byte[] random = new byte[24];
        new SecureRandom().nextBytes(random);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(random);
    }

    private record UserSeed(String username, String displayName, UserRole role, Student student) {}
}
