package com.example.gradingsystem.controller;

import com.example.gradingsystem.dto.Dtos;
import com.example.gradingsystem.model.Submission;
import com.example.gradingsystem.repository.AssignmentRepository;
import com.example.gradingsystem.repository.SubmissionRepository;
import com.example.gradingsystem.repository.StudentRepository;
import com.example.gradingsystem.service.SubmissionService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.context.annotation.Profile;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@Profile("api")
public class AssignmentController {
    private final AssignmentRepository assignments;
    private final StudentRepository students;
    private final SubmissionRepository submissionRepository;
    private final SubmissionService submissions;

    public AssignmentController(AssignmentRepository assignments,
                                StudentRepository students,
                                SubmissionRepository submissionRepository,
                                SubmissionService submissions) {
        this.assignments = assignments;
        this.students = students;
        this.submissionRepository = submissionRepository;
        this.submissions = submissions;
    }

    @GetMapping("/assignments")
    public List<Dtos.AssignmentResponse> assignments() {
        return assignments.findAll().stream()
                .map(a -> new Dtos.AssignmentResponse(
                        a.getId(),
                        a.getTitle(),
                        a.getDescription(),
                        a.getAcademicClass() == null ? null : a.getAcademicClass().getId(),
                        a.getDueAt(),
                        a.getLatePenaltyPerDay(),
                        a.isAllowLate()
                ))
                .toList();
    }

    @GetMapping("/students")
    public List<Dtos.StudentResponse> students() {
        return students.findAll().stream()
                .map(student -> new Dtos.StudentResponse(
                        student.getId(),
                        student.getName(),
                        submissionRepository.countByStudent_Id(student.getId())
                ))
                .toList();
    }

    @PostMapping("/assignments/{id}/submissions")
    public ResponseEntity<Dtos.SubmissionResponse> submit(
            @PathVariable Long id,
            @Valid @RequestBody Dtos.CreateSubmissionRequest request) {
        return ResponseEntity.accepted().body(toResponse(submissions.create(id, request)));
    }

    @GetMapping("/submissions/{id}")
    public Dtos.SubmissionResponse submission(@PathVariable Long id) {
        return toResponse(submissions.findById(id));
    }

    @GetMapping("/students/{studentId}/submissions")
    public List<Dtos.SubmissionResponse> studentSubmissions(@PathVariable Long studentId) {
        return submissions.findByStudent(studentId).stream().map(this::toResponse).toList();
    }

    private Dtos.SubmissionResponse toResponse(Submission s) {
        return new Dtos.SubmissionResponse(
                s.getId(),
                s.getAssignment().getId(),
                s.getStudent().getId(),
                s.getContent(),
                s.getSubmittedAt(),
                s.getStatus(),
                s.getScore(),
                s.getRawScore(),
                s.getLatePenalty(),
                s.isLate(),
                s.getDueAtSnapshot(),
                s.getFeedback(),
                s.getGradedAt()
        );
    }
}
