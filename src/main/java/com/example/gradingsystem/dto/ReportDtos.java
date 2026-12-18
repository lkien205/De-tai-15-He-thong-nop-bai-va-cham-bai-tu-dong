package com.example.gradingsystem.dto;

import java.util.List;

public class ReportDtos {
    public record DashboardResponse(
            long totalSubmissions,
            long submittedSubmissions,
            long gradingSubmissions,
            long gradedSubmissions,
            long failedSubmissions,
            long lateSubmissions,
            double averageScore,
            long totalStudents,
            long totalAssignments,
            long totalClasses
    ) {}

    public record ScoreDistributionResponse(long gradedSubmissions, List<ScoreBand> bands) {}

    public record ScoreBand(String range, long count) {}

    public record StudentRankingResponse(
            Long studentId,
            String studentName,
            long gradedSubmissions,
            double averageScore
    ) {}
}
