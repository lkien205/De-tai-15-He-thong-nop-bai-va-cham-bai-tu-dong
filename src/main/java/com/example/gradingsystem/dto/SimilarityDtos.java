package com.example.gradingsystem.dto;

public class SimilarityDtos {
    public record SimilarityResponse(
            Long firstSubmissionId,
            Long firstStudentId,
            String firstStudentName,
            Long secondSubmissionId,
            Long secondStudentId,
            String secondStudentName,
            double similarityPercent
    ) {}
}
