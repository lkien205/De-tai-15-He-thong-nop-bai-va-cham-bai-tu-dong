package com.example.gradingsystem.worker;

import com.example.gradingsystem.dto.Dtos;
import com.example.gradingsystem.model.Assignment;
import com.example.gradingsystem.model.Student;
import com.example.gradingsystem.model.Submission;
import com.example.gradingsystem.model.SubmissionStatus;
import com.example.gradingsystem.repository.SubmissionRepository;
import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class GradingServiceTest {
    private final SubmissionRepository submissions = mock(SubmissionRepository.class);
    private final GradingService gradingService = new GradingService(submissions);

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

    private Submission newSubmission(String content) {
        Assignment assignment = new Assignment("Assignment", "Description");
        Student student = new Student("Student");
        return new Submission(assignment, student, content);
    }
}
