package com.example.gradingsystem.controller;

import com.example.gradingsystem.dto.ReportDtos;
import com.example.gradingsystem.service.ReportService;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;

@RestController
@Profile("api")
public class ReportController {
    private final ReportService reports;

    public ReportController(ReportService reports) {
        this.reports = reports;
    }

    @GetMapping("/reports/dashboard")
    public ReportDtos.DashboardResponse dashboard(
            @RequestParam(required = false) Long classId) {
        return reports.dashboard(classId);
    }

    @GetMapping("/reports/score-distribution")
    public ReportDtos.ScoreDistributionResponse scoreDistribution(
            @RequestParam(required = false) Long classId) {
        return reports.scoreDistribution(classId);
    }

    @GetMapping("/reports/student-rankings")
    public java.util.List<ReportDtos.StudentRankingResponse> studentRankings(
            @RequestParam(required = false) Long classId) {
        return reports.studentRankings(classId);
    }

    @GetMapping(value = "/reports/submissions.csv", produces = "text/csv")
    public ResponseEntity<byte[]> exportSubmissions(
            @RequestParam(required = false) Long classId) {
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"submission-report.csv\"")
                .contentType(new MediaType("text", "csv", StandardCharsets.UTF_8))
                .body(reports.submissionsCsv(classId).getBytes(StandardCharsets.UTF_8));
    }
}
