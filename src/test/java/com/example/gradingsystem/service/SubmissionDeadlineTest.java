package com.example.gradingsystem.service;

import com.example.gradingsystem.dto.Dtos;
import com.example.gradingsystem.model.AcademicClass;
import com.example.gradingsystem.model.Assignment;
import com.example.gradingsystem.model.Course;
import com.example.gradingsystem.model.Student;
import com.example.gradingsystem.model.Submission;
import com.example.gradingsystem.repository.AssignmentRepository;
import com.example.gradingsystem.repository.StudentRepository;
import com.example.gradingsystem.repository.SubmissionRepository;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.data.domain.PageImpl;

import java.time.Instant;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class SubmissionDeadlineTest {
    private final SubmissionRepository submissions = mock(SubmissionRepository.class);
    private final AssignmentRepository assignments = mock(AssignmentRepository.class);
    private final StudentRepository students = mock(StudentRepository.class);
    private final ApplicationEventPublisher eventPublisher = mock(ApplicationEventPublisher.class);
    private final SubmissionService service = new SubmissionService(
            submissions, assignments, students, eventPublisher
    );

    @Test
    void submissionIsRejectedAfterDeadlineWhenLateWorkIsDisabled() {
        Assignment assignment = new Assignment(
                "Assignment",
                "Description",
                new AcademicClass(new Course("CS101", "Course", null), "CS101-A", "Class A", "Fall", "2026")
        );
        assignment.updateDeadline(Instant.now().minusSeconds(1), 0, false);
        when(assignments.findById(1L)).thenReturn(Optional.of(assignment));
        when(students.findById(2L)).thenReturn(Optional.of(new Student("Student")));

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> service.create(1L, new Dtos.CreateSubmissionRequest(2L, "Answer"))
        );

        assertEquals(HttpStatus.CONFLICT, exception.getStatusCode());
        verify(submissions, never()).save(any());
        verifyNoInteractions(eventPublisher);
    }

    @Test
    void submissionKeepsTheDeadlinePolicyThatWasActiveWhenItWasCreated() {
        Instant originalDeadline = Instant.now().plusSeconds(3600);
        Assignment assignment = new Assignment(
                "Assignment",
                "Description",
                new AcademicClass(new Course("CS101", "Course", null), "CS101-A", "Class A", "Fall", "2026")
        );
        assignment.updateDeadline(originalDeadline, 2, true);
        Submission submission = new Submission(assignment, new Student("Student"), "Answer");

        assignment.updateDeadline(originalDeadline.plusSeconds(86400), 0, true);

        assertEquals(originalDeadline, submission.getDueAtSnapshot());
        assertEquals(2, submission.getLatePenaltyPerDaySnapshot());
        assertFalse(submission.isLate());
    }

    @Test
    void rejectsAnIdenticalSubmissionForTheSameStudentAndAssignment() {
        Assignment assignment = new Assignment(
                "Assignment",
                "Description",
                new AcademicClass(new Course("CS101", "Course", null), "CS101-A", "Class A", "Fall", "2026")
        );
        Student student = new Student("Student");
        when(assignments.findById(1L)).thenReturn(Optional.of(assignment));
        when(students.findById(2L)).thenReturn(Optional.of(student));
        when(submissions.existsByStudent_IdAndAssignment_IdAndContent(isNull(), isNull(), eq("Answer")))
                .thenReturn(true);

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> service.create(1L, new Dtos.CreateSubmissionRequest(2L, " Answer "))
        );

        assertEquals(HttpStatus.CONFLICT, exception.getStatusCode());
        verify(submissions, never()).save(any());
        verifyNoInteractions(eventPublisher);
    }

    @Test
    void studentSubmissionHistorySupportsBoundedPages() {
        when(students.existsById(2L)).thenReturn(true);
        when(submissions.findByStudent_IdOrderBySubmittedAtDesc(eq(2L), any()))
                .thenReturn(new PageImpl<>(java.util.List.of(), org.springframework.data.domain.PageRequest.of(1, 5), 12));

        var result = service.findByStudent(2L, 1, 5);

        assertEquals(1, result.getNumber());
        assertEquals(5, result.getSize());
        assertEquals(12, result.getTotalElements());
        assertEquals(3, result.getTotalPages());
    }
}
