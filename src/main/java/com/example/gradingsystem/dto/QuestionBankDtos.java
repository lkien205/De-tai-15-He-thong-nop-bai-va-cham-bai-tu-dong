package com.example.gradingsystem.dto;

import com.example.gradingsystem.model.QuestionType;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.List;

public class QuestionBankDtos {
    public record QuestionRequest(
            @NotBlank String prompt,
            @NotNull QuestionType type,
            List<@NotBlank String> options,
            String expectedAnswer,
            @Min(1) @Max(100) int defaultPoints
    ) {}

    public record QuestionResponse(
            Long id,
            String prompt,
            QuestionType type,
            List<String> options,
            String expectedAnswer,
            int defaultPoints
    ) {}

    public record ExamTemplateRequest(
            @NotBlank @Size(max = 160) String title,
            String description
    ) {}

    public record ExamTemplateResponse(
            Long id,
            String title,
            String description,
            Instant createdAt,
            int questionCount
    ) {}

    public record AddQuestionRequest(
            @NotNull Long questionId,
            @Min(1) @Max(100) int points
    ) {}

    public record ExamTemplateDetailResponse(
            Long id,
            String title,
            String description,
            Instant createdAt,
            List<ExamQuestionResponse> questions
    ) {}

    public record ExamQuestionResponse(
            Long questionId,
            String prompt,
            QuestionType type,
            List<String> options,
            String expectedAnswer,
            int position,
            int points
    ) {}
}
