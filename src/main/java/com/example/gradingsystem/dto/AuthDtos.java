package com.example.gradingsystem.dto;

import com.example.gradingsystem.model.UserRole;
import jakarta.validation.constraints.NotBlank;

public class AuthDtos {
    public record LoginRequest(
            @NotBlank String username,
            @NotBlank String password
    ) {}

    public record SessionResponse(
            String username,
            String displayName,
            UserRole role,
            Long studentId
    ) {}

    public record CsrfResponse(String headerName, String token) {}
}
