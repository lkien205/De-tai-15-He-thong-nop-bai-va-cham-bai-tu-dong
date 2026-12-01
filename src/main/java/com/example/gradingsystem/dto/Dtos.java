package com.example.gradingsystem.dto;

import com.example.gradingsystem.model.SubmissionStatus;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.time.Instant;

public class Dtos {
    public record CreateSubmissionRequest(
            @NotNull Long studentId,
            @NotBlank String content
    ) {}

    public record AssignmentResponse(Long id, String title, String description) {}

    public record StudentResponse(Long id, String name, long submissionCount) {}

    public record SubmissionResponse(
            Long id,
            Long assignmentId,
            Long studentId,
            String content,
            Instant submittedAt,
            SubmissionStatus status,
            Integer score,
            String feedback,
            Instant gradedAt
    ) {}

    public record GradingRequest(Long submissionId) {}

    public record GradingResult(
            Long submissionId,
            Long studentId,
            Long assignmentId,
            SubmissionStatus status,
            Integer score,
            String feedback,
            Instant gradedAt
    ) {}
}
