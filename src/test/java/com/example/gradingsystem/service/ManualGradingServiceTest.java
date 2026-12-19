package com.example.gradingsystem.service;

import com.example.gradingsystem.dto.Dtos;
import com.example.gradingsystem.model.Assignment;
import com.example.gradingsystem.model.Student;
import com.example.gradingsystem.model.Submission;
import com.example.gradingsystem.model.SubmissionStatus;
import com.example.gradingsystem.repository.SubmissionRepository;
import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ManualGradingServiceTest {
    private final SubmissionRepository submissions = mock(SubmissionRepository.class);
    private final AuditService auditService = mock(AuditService.class);
    private final ManualGradingService service = new ManualGradingService(submissions, auditService);

    @Test
    void manualGradeStoresScoreFeedbackAndAuditEvent() {
        Submission submission = mock(Submission.class);
        Student student = mock(Student.class);
        Assignment assignment = mock(Assignment.class);
        when(submissions.findById(9L)).thenReturn(Optional.of(submission));
        when(submission.getStatus()).thenReturn(SubmissionStatus.SUBMITTED);
        when(submission.getStudent()).thenReturn(student);
        when(submission.getAssignment()).thenReturn(assignment);
        when(student.getId()).thenReturn(3L);
        when(assignment.getId()).thenReturn(5L);

        assertSame(submission, service.grade(9L, new Dtos.ManualGradeRequest(88, "  Clear work  ")));

        verify(submission).setResult(88, 0, "Clear work");
        verify(auditService).record(
                eq("SUBMISSION_MANUALLY_GRADED"),
                eq("Submission"),
                eq(9L),
                eq(Map.of("score", 88, "studentId", 3L, "assignmentId", 5L))
        );
    }

    @Test
    void refusesManualGradeWhileWorkerIsGrading() {
        Submission submission = mock(Submission.class);
        when(submissions.findById(9L)).thenReturn(Optional.of(submission));
        when(submission.getStatus()).thenReturn(SubmissionStatus.GRADING);

        assertThrows(org.springframework.web.server.ResponseStatusException.class,
                () -> service.grade(9L, new Dtos.ManualGradeRequest(80, "Reviewed")));

        verify(submission, never()).setResult(anyInt(), anyInt(), anyString());
        verifyNoInteractions(auditService);
    }
}
