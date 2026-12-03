package com.example.gradingsystem.dto;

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
}
