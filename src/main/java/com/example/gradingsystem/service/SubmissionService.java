package com.example.gradingsystem.service;

import com.example.gradingsystem.dto.Dtos;
import com.example.gradingsystem.model.Assignment;
import com.example.gradingsystem.model.Student;
import com.example.gradingsystem.model.Submission;
import com.example.gradingsystem.repository.AssignmentRepository;
import com.example.gradingsystem.repository.StudentRepository;
import com.example.gradingsystem.repository.SubmissionRepository;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.http.HttpStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.web.server.ResponseStatusException;

@Service
@Profile("api")
public class SubmissionService {
    private final SubmissionRepository submissions;
    private final AssignmentRepository assignments;
    private final StudentRepository students;
    private final ApplicationEventPublisher eventPublisher;

    public SubmissionService(SubmissionRepository submissions,
                             AssignmentRepository assignments,
                             StudentRepository students,
                             ApplicationEventPublisher eventPublisher) {
        this.submissions = submissions;
        this.assignments = assignments;
        this.students = students;
        this.eventPublisher = eventPublisher;
    }

    @Transactional
    public Submission create(Long assignmentId, Dtos.CreateSubmissionRequest request) {
        Assignment assignment = assignments.findById(assignmentId)
                .orElseThrow(() -> new IllegalArgumentException("Assignment not found: " + assignmentId));
        Student student = students.findById(request.studentId())
                .orElseThrow(() -> new IllegalArgumentException("Student not found: " + request.studentId()));
        if (assignment.getDueAt() != null
                && !assignment.isAllowLate()
                && java.time.Instant.now().isAfter(assignment.getDueAt())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "The assignment no longer accepts late submissions.");
        }
        if (submissions.existsByStudent_IdAndAssignment_IdAndContent(
                student.getId(), assignment.getId(), request.content().trim())) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "An identical submission already exists for this assignment."
            );
        }

        Submission submission = submissions.save(new Submission(assignment, student, request.content().trim()));
        eventPublisher.publishEvent(new SubmissionSubmittedEvent(submission.getId()));
        return submission;
    }

    public Submission findById(Long id) {
        return submissions.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Submission not found: " + id));
    }

    public java.util.List<Submission> findByStudent(Long studentId) {
        if (!students.existsById(studentId)) {
            throw new IllegalArgumentException("Student not found: " + studentId);
        }
        return submissions.findByStudentIdOrderBySubmittedAtDesc(studentId);
    }

    public Page<Submission> findByStudent(Long studentId, int page, int size) {
        if (!students.existsById(studentId)) {
            throw new IllegalArgumentException("Student not found: " + studentId);
        }
        return submissions.findByStudent_IdOrderBySubmittedAtDesc(
                studentId,
                PageRequest.of(page, size)
        );
    }
}
