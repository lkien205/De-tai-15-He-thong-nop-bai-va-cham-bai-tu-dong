package com.example.gradingsystem.service;

import com.example.gradingsystem.dto.ReportDtos;
import com.example.gradingsystem.model.Submission;
import com.example.gradingsystem.model.SubmissionStatus;
import com.example.gradingsystem.repository.AcademicClassRepository;
import com.example.gradingsystem.repository.AssignmentRepository;
import com.example.gradingsystem.repository.StudentRepository;
import com.example.gradingsystem.repository.SubmissionRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Map;
import java.util.TreeMap;

@Service
public class ReportService {
    private final SubmissionRepository submissions;
    private final StudentRepository students;
    private final AssignmentRepository assignments;
    private final AcademicClassRepository classes;

    public ReportService(SubmissionRepository submissions,
                         StudentRepository students,
                         AssignmentRepository assignments,
                         AcademicClassRepository classes) {
        this.submissions = submissions;
        this.students = students;
        this.assignments = assignments;
        this.classes = classes;
    }

    @Transactional(readOnly = true)
    public ReportDtos.DashboardResponse dashboard(Long classId) {
        validateClass(classId);
        SubmissionRepository.SubmissionMetrics metrics = submissions.getMetrics(
                classId,
                SubmissionStatus.SUBMITTED,
                SubmissionStatus.GRADING,
                SubmissionStatus.GRADED,
                SubmissionStatus.FAILED
        );
        return new ReportDtos.DashboardResponse(
                value(metrics.getTotal()),
                value(metrics.getSubmitted()),
                value(metrics.getGrading()),
                value(metrics.getGraded()),
                value(metrics.getFailed()),
                value(metrics.getLate()),
                metrics.getAverageScore() == null ? 0 : metrics.getAverageScore(),
                students.count(),
                assignments.count(),
                classes.count()
        );
    }

    @Transactional(readOnly = true)
    public ReportDtos.ScoreDistributionResponse scoreDistribution(Long classId) {
        validateClass(classId);
        Map<String, Long> counts = new TreeMap<>();
        counts.put("0-49", 0L);
        counts.put("50-59", 0L);
        counts.put("60-69", 0L);
        counts.put("70-79", 0L);
        counts.put("80-89", 0L);
        counts.put("90-100", 0L);
        List<Integer> scores = submissions.findGradedScores(classId);
        for (Integer score : scores) {
            String range = score < 50 ? "0-49"
                    : score < 60 ? "50-59"
                    : score < 70 ? "60-69"
                    : score < 80 ? "70-79"
                    : score < 90 ? "80-89"
                    : "90-100";
            counts.compute(range, (key, value) -> value + 1);
        }
        return new ReportDtos.ScoreDistributionResponse(
                scores.size(),
                counts.entrySet().stream()
                        .map(entry -> new ReportDtos.ScoreBand(entry.getKey(), entry.getValue()))
                        .toList()
        );
    }

    @Transactional(readOnly = true)
    public List<ReportDtos.StudentRankingResponse> studentRankings(Long classId) {
        validateClass(classId);
        return submissions.findStudentRankings(classId).stream()
                .map(student -> new ReportDtos.StudentRankingResponse(
                        student.getStudentId(),
                        student.getStudentName(),
                        student.getGradedSubmissions(),
                        student.getAverageScore()
                ))
                .toList();
    }

    @Transactional(readOnly = true)
    public String submissionsCsv(Long classId) {
        validateClass(classId);
        List<Submission> records = classId == null
                ? submissions.findAllByOrderBySubmittedAtDesc()
                : submissions.findByAssignment_AcademicClass_IdOrderBySubmittedAtDesc(classId);
        StringBuilder csv = new StringBuilder("\uFEFF");
        appendRow(csv, List.of(
                "submission_id", "student_id", "student_name", "assignment_id",
                "assignment_title", "status", "submitted_at", "due_at",
                "late", "raw_score", "late_penalty", "score", "feedback", "graded_at"
        ));
        for (Submission submission : records) {
            appendRow(csv, List.of(
                    text(submission.getId()),
                    text(submission.getStudent().getId()),
                    text(submission.getStudent().getName()),
                    text(submission.getAssignment().getId()),
                    text(submission.getAssignment().getTitle()),
                    text(submission.getStatus()),
                    text(submission.getSubmittedAt()),
                    text(submission.getDueAtSnapshot()),
                    Boolean.toString(submission.isLate()),
                    text(submission.getRawScore()),
                    Integer.toString(submission.getLatePenalty()),
                    text(submission.getScore()),
                    text(submission.getFeedback()),
                    text(submission.getGradedAt())
            ));
        }
        return csv.toString();
    }

    private void validateClass(Long classId) {
        if (classId != null && !classes.existsById(classId)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Class not found: " + classId);
        }
    }

    private long value(Long value) {
        return value == null ? 0 : value;
    }

    private String text(Object value) {
        return value == null ? "" : value.toString();
    }

    private void appendRow(StringBuilder csv, List<String> values) {
        for (int index = 0; index < values.size(); index++) {
            if (index > 0) csv.append(',');
            csv.append(csvCell(values.get(index)));
        }
        csv.append("\r\n");
    }

    private String csvCell(String value) {
        String safe = value == null ? "" : value;
        String trimmed = safe.stripLeading();
        if (!trimmed.isEmpty() && "=+-@".indexOf(trimmed.charAt(0)) >= 0) {
            safe = "'" + safe;
        }
        return "\"" + safe.replace("\"", "\"\"") + "\"";
    }
}
