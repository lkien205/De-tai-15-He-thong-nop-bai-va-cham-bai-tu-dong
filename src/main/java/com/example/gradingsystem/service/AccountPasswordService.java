package com.example.gradingsystem.service;

import com.example.gradingsystem.model.UserAccount;
import com.example.gradingsystem.repository.UserAccountRepository;
import org.springframework.context.annotation.Profile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Map;

@Service
@Profile("api")
public class AccountPasswordService {
    private final UserAccountRepository accounts;
    private final PasswordEncoder passwordEncoder;
    private final AuditService auditService;

    public AccountPasswordService(UserAccountRepository accounts,
                                  PasswordEncoder passwordEncoder,
                                  AuditService auditService) {
        this.accounts = accounts;
        this.passwordEncoder = passwordEncoder;
        this.auditService = auditService;
    }

    @Transactional
    public boolean changePassword(Long accountId, String currentPassword, String newPassword) {
        UserAccount account = accounts.findById(accountId)
                .orElseThrow(() -> new IllegalStateException("Authenticated account no longer exists."));
        if (!passwordEncoder.matches(currentPassword, account.getPassword())) {
            return false;
        }

        account.updatePasswordHash(passwordEncoder.encode(newPassword));
        auditService.record("PASSWORD_CHANGED", "UserAccount", account.getId(), Map.of(
                "username", account.getUsername()
        ));
        return true;
    }
}
