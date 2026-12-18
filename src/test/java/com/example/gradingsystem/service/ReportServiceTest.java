package com.example.gradingsystem.service;

import com.example.gradingsystem.dto.ReportDtos;
import com.example.gradingsystem.model.AcademicClass;
import com.example.gradingsystem.model.Assignment;
import com.example.gradingsystem.model.Student;
import com.example.gradingsystem.model.Submission;
import com.example.gradingsystem.model.SubmissionStatus;
import com.example.gradingsystem.repository.AcademicClassRepository;
import com.example.gradingsystem.repository.AssignmentRepository;
import com.example.gradingsystem.repository.StudentRepository;
import com.example.gradingsystem.repository.SubmissionRepository;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ReportServiceTest {
    private final SubmissionRepository submissions = mock(SubmissionRepository.class);
    private final StudentRepository students = mock(StudentRepository.class);
    private final AssignmentRepository assignments = mock(AssignmentRepository.class);
    private final AcademicClassRepository classes = mock(AcademicClassRepository.class);
    private final ReportService service = new ReportService(submissions, students, assignments, classes);

    @Test
    void dashboardReturnsClassFilteredSubmissionMetricsAndSystemCounts() {
        SubmissionRepository.SubmissionMetrics metrics =
                mock(SubmissionRepository.SubmissionMetrics.class);
        when(classes.existsById(7L)).thenReturn(true);
        when(submissions.getMetrics(
                7L,
                SubmissionStatus.SUBMITTED,
                SubmissionStatus.GRADING,
                SubmissionStatus.GRADED,
                SubmissionStatus.FAILED
        )).thenReturn(metrics);
        when(metrics.getTotal()).thenReturn(12L);
        when(metrics.getSubmitted()).thenReturn(2L);
        when(metrics.getGrading()).thenReturn(1L);
        when(metrics.getGraded()).thenReturn(8L);
        when(metrics.getFailed()).thenReturn(1L);
        when(metrics.getLate()).thenReturn(3L);
        when(metrics.getAverageScore()).thenReturn(76.5);
        when(students.count()).thenReturn(20L);
        when(assignments.count()).thenReturn(9L);
        when(classes.count()).thenReturn(4L);

        var dashboard = service.dashboard(7L);

        assertEquals(12L, dashboard.totalSubmissions());
        assertEquals(8L, dashboard.gradedSubmissions());
        assertEquals(3L, dashboard.lateSubmissions());
        assertEquals(76.5, dashboard.averageScore());
        assertEquals(20L, dashboard.totalStudents());
        verify(submissions).getMetrics(
                7L,
                SubmissionStatus.SUBMITTED,
                SubmissionStatus.GRADING,
                SubmissionStatus.GRADED,
                SubmissionStatus.FAILED
        );
    }

    @Test
    void csvEscapesQuotesAndProtectsSpreadsheetFormulaCells() {
        Submission submission = new Submission(
                new Assignment("=SUM(1,1)", "Description"),
                new Student(" =CMD()"),
                "Answer"
        );
        submission.setResult(80, 5, "Good, \"work\"");
        when(submissions.findAllByOrderBySubmittedAtDesc()).thenReturn(List.of(submission));

        String csv = service.submissionsCsv(null);

        assertTrue(csv.startsWith("\uFEFF"));
        assertTrue(csv.contains("\"' =CMD()\""));
        assertTrue(csv.contains("\"'=SUM(1,1)\""));
        assertTrue(csv.contains("\"Good, \"\"work\"\"\""));
    }

    @Test
    void scoreDistributionIncludesEmptyBandsAndCountsBoundaryScores() {
        when(classes.existsById(7L)).thenReturn(true);
        when(submissions.findGradedScores(7L)).thenReturn(List.of(0, 49, 50, 59, 60, 69, 70, 79, 80, 89, 90, 100));

        var result = service.scoreDistribution(7L);

        assertEquals(12, result.gradedSubmissions());
        assertEquals(List.of(2L, 2L, 2L, 2L, 2L, 2L),
                result.bands().stream().map(ReportDtos.ScoreBand::count).toList());
        assertEquals("0-49", result.bands().get(0).range());
        assertEquals("90-100", result.bands().get(5).range());
    }

    @Test
    void studentRankingsIncludeOnlyGradedStudentsInRepositoryOrder() {
        when(classes.existsById(7L)).thenReturn(true);
        SubmissionRepository.StudentPerformance performance =
                mock(SubmissionRepository.StudentPerformance.class);
        when(performance.getStudentId()).thenReturn(2L);
        when(performance.getStudentName()).thenReturn("Student Two");
        when(performance.getGradedSubmissions()).thenReturn(4L);
        when(performance.getAverageScore()).thenReturn(87.5);
        when(submissions.findStudentRankings(7L)).thenReturn(List.of(performance));

        var result = service.studentRankings(7L);

        assertEquals(1, result.size());
        assertEquals(2L, result.get(0).studentId());
        assertEquals(87.5, result.get(0).averageScore());
        verify(submissions).findStudentRankings(7L);
    }

    @Test
    void dashboardRejectsUnknownClassFilter() {
        when(classes.existsById(404L)).thenReturn(false);

        assertThrows(org.springframework.web.server.ResponseStatusException.class,
                () -> service.dashboard(404L));
        verifyNoInteractions(submissions);
    }
}
