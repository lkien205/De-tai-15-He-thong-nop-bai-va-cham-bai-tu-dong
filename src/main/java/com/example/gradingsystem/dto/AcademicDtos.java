package com.example.gradingsystem.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.time.Instant;

public class AcademicDtos {
    public record CourseRequest(
            @NotBlank String code,
            @NotBlank String name,
            String description
    ) {}

    public record CourseResponse(Long id, String code, String name, String description) {}

    public record ClassRequest(
            @NotNull Long courseId,
            @NotBlank String classCode,
            @NotBlank String name,
            @NotBlank String term,
            @NotBlank String academicYear
    ) {}

    public record ClassResponse(
            Long id,
            Long courseId,
            String courseCode,
            String classCode,
            String name,
            String term,
            String academicYear
    ) {}

    public record TeacherRequest(
            @NotBlank String fullName,
            @NotBlank @Email String email
    ) {}

    public record TeacherResponse(Long id, String fullName, String email) {}

    public record RosterStudentResponse(Long studentId, String name, Instant enrolledAt) {}

    public record TeachingAssignmentResponse(
            Long teacherId,
            String fullName,
            String email,
            Instant assignedAt
    ) {}

    public record ClassAssignmentResponse(Long id, String title, String description) {}

    public record AssignmentLinkRequest(@NotNull Long assignmentId) {}
}
