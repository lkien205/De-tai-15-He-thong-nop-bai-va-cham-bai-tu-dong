package com.example.gradingsystem.worker;

import com.example.gradingsystem.dto.Dtos;
import com.example.gradingsystem.model.Assignment;
import com.example.gradingsystem.model.Student;
import com.example.gradingsystem.model.Submission;
import com.example.gradingsystem.model.SubmissionStatus;
import com.example.gradingsystem.repository.SubmissionRepository;
import com.example.gradingsystem.service.AuditService;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class GradingServiceTest {
    private final SubmissionRepository submissions = mock(SubmissionRepository.class);
    private final AuditService auditService = mock(AuditService.class);
    private final GradingService gradingService = new GradingService(submissions, auditService);

    @Test
    void markGradingCommitsTheIntermediateStatusForTheWorkerFlow() {
        Submission submission = newSubmission("Student answer");
        when(submissions.findById(1L)).thenReturn(Optional.of(submission));

        gradingService.markGrading(1L);

        assertEquals(SubmissionStatus.GRADING, submission.getStatus());
    }

    @Test
    void gradeAndPersistStoresTheScoreAndFeedbackBeforeReturningTheEvent() {
        String content = "thuật toán giải thích ví dụ kết quả code test " + "bài làm ".repeat(20);
        Submission submission = newSubmission(content);
        when(submissions.findById(1L)).thenReturn(Optional.of(submission));
        when(submissions.save(submission)).thenReturn(submission);

        Dtos.GradingResult result = gradingService.gradeAndPersist(1L);

        assertEquals(SubmissionStatus.GRADED, result.status());
        assertEquals(100, result.score());
        assertNotNull(result.feedback());
        assertNotNull(result.gradedAt());
        verify(submissions).save(submission);
    }

    @Test
    void gradeAndPersistAppliesTheLatePenaltyWithoutLosingTheRawScore() {
        Assignment assignment = new Assignment("Assignment", "Description");
        assignment.updateDeadline(Instant.now().minus(48, ChronoUnit.HOURS), 10, true);
        Submission submission = new Submission(
                assignment,
                new Student("Student"),
                "thuật toán giải thích ví dụ kết quả code test " + "bài làm ".repeat(20)
        );
        when(submissions.findById(1L)).thenReturn(Optional.of(submission));
        when(submissions.save(submission)).thenReturn(submission);

        Dtos.GradingResult result = gradingService.gradeAndPersist(1L);

        assertTrue(result.late());
        assertEquals(100, result.rawScore());
        assertEquals(20, result.latePenalty());
        assertEquals(80, result.score());
        assertTrue(result.feedback().contains("Trừ 20 điểm do nộp trễ"));
    }

    private Submission newSubmission(String content) {
        Assignment assignment = new Assignment("Assignment", "Description");
        Student student = new Student("Student");
        return new Submission(assignment, student, content);
    }
}
