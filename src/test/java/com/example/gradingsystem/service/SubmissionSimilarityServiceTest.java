package com.example.gradingsystem.service;

import com.example.gradingsystem.model.Assignment;
import com.example.gradingsystem.model.Student;
import com.example.gradingsystem.model.Submission;
import com.example.gradingsystem.repository.AssignmentRepository;
import com.example.gradingsystem.repository.SubmissionRepository;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class SubmissionSimilarityServiceTest {
    private final SubmissionRepository submissions = mock(SubmissionRepository.class);
    private final AssignmentRepository assignments = mock(AssignmentRepository.class);
    private final SubmissionSimilarityService service =
            new SubmissionSimilarityService(submissions, assignments);

    @Test
    void reportsSimilarAnswersFromDifferentStudentsAndIgnoresLowMatches() {
        when(assignments.existsById(4L)).thenReturn(true);
        Submission first = submission(10L, 1L, "algorithm binary search sorted values result complexity");
        Submission second = submission(11L, 2L, "binary search algorithm sorted values runtime explanation");
        Submission unrelated = submission(12L, 3L, "database tables transaction index relational schema");
        when(submissions.findByAssignment_IdOrderBySubmittedAtDesc(4L))
                .thenReturn(List.of(first, second, unrelated));

        var matches = service.findSimilarSubmissions(4L);

        assertEquals(1, matches.size());
        assertEquals(10L, matches.get(0).firstSubmissionId());
        assertEquals(11L, matches.get(0).secondSubmissionId());
        assertTrue(matches.get(0).similarityPercent() >= 30);
    }

    private Submission submission(long submissionId, long studentId, String content) {
        Submission submission = mock(Submission.class);
        Student student = mock(Student.class);
        when(submission.getId()).thenReturn(submissionId);
        when(submission.getStudent()).thenReturn(student);
        when(submission.getContent()).thenReturn(content);
        when(student.getId()).thenReturn(studentId);
        when(student.getName()).thenReturn("Student " + studentId);
        return submission;
    }
}
