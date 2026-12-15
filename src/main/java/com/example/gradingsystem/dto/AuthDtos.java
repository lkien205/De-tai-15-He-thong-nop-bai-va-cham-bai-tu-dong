package com.example.gradingsystem.dto;

import com.example.gradingsystem.model.UserRole;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public class AuthDtos {
    public record LoginRequest(
            @NotBlank String username,
            @NotBlank String password
    ) {}

    public record ChangePasswordRequest(
            @NotBlank String currentPassword,
            @NotBlank @Size(min = 8, max = 72) String newPassword,
            @NotBlank String confirmPassword
    ) {}

    public record SessionResponse(
            String username,
            String displayName,
            UserRole role,
            Long studentId
    ) {}

    public record CsrfResponse(String headerName, String token) {}
}
