package com.example.gradingsystem.dto;

import com.example.gradingsystem.model.SubmissionStatus;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

import java.time.Instant;
import java.util.List;

public class Dtos {
    public record CreateSubmissionRequest(
            @NotNull Long studentId,
            @NotBlank String content
    ) {}

    public record ManualGradeRequest(
            @Min(0) @Max(100) int score,
            @NotBlank String feedback
    ) {}

    public record AssignmentResponse(
            Long id,
            String title,
            String description,
            Long classId,
            Instant dueAt,
            int latePenaltyPerDay,
            boolean allowLate
    ) {}

    public record StudentResponse(Long id, String name, long submissionCount) {}

    public record SubmissionResponse(
            Long id,
            Long assignmentId,
            Long studentId,
            String content,
            Instant submittedAt,
            SubmissionStatus status,
            Integer score,
            Integer rawScore,
            int latePenalty,
            boolean late,
            Instant dueAt,
            String feedback,
            Instant gradedAt
    ) {}

    public record SubmissionPageResponse(
            List<SubmissionResponse> submissions,
            int page,
            int size,
            long totalElements,
            int totalPages
    ) {}

    public record AssignmentDeadlineRequest(
            @NotNull Instant dueAt,
            @Min(0) @Max(100) int latePenaltyPerDay,
            @NotNull Boolean allowLate
    ) {}

    public record AssignmentScheduleResponse(
            Long id,
            String title,
            String description,
            Long classId,
            Instant dueAt,
            int latePenaltyPerDay,
            boolean allowLate
    ) {}

    public record ScheduleEventRequest(
            @NotBlank String title,
            @NotNull com.example.gradingsystem.model.ScheduleEventType type,
            @NotNull Instant startsAt,
            @NotNull Instant endsAt,
            String room,
            String description
    ) {}

    public record ScheduleEventResponse(
            Long id,
            Long classId,
            String classCode,
            String courseCode,
            String title,
            com.example.gradingsystem.model.ScheduleEventType type,
            Instant startsAt,
            Instant endsAt,
            String room,
            String description
    ) {}

    public record GradingRequest(Long submissionId) {}

    public record GradingResult(
            Long submissionId,
            Long studentId,
            Long assignmentId,
            SubmissionStatus status,
            Integer score,
            Integer rawScore,
            int latePenalty,
            boolean late,
            String feedback,
            Instant gradedAt
    ) {}
}
