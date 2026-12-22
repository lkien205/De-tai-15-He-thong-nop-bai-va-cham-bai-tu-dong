package com.example.gradingsystem.controller;

import com.example.gradingsystem.dto.Dtos;
import com.example.gradingsystem.model.Submission;
import com.example.gradingsystem.model.Student;
import com.example.gradingsystem.model.UserAccount;
import com.example.gradingsystem.model.UserRole;
import com.example.gradingsystem.repository.AssignmentRepository;
import com.example.gradingsystem.repository.SubmissionRepository;
import com.example.gradingsystem.repository.StudentRepository;
import com.example.gradingsystem.service.SubmissionService;
import com.example.gradingsystem.service.ManualGradingService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.context.annotation.Profile;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;
import org.springframework.util.StringUtils;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

import java.util.List;
import java.time.Instant;

@RestController
@Profile("api")
@Validated
public class AssignmentController {
    private final AssignmentRepository assignments;
    private final StudentRepository students;
    private final SubmissionRepository submissionRepository;
    private final SubmissionService submissions;
    private final ManualGradingService manualGrading;

    public AssignmentController(AssignmentRepository assignments,
                                StudentRepository students,
                                SubmissionRepository submissionRepository,
                                SubmissionService submissions,
                                ManualGradingService manualGrading) {
        this.assignments = assignments;
        this.students = students;
        this.submissionRepository = submissionRepository;
        this.submissions = submissions;
        this.manualGrading = manualGrading;
    }

    @GetMapping("/assignments")
    public List<Dtos.AssignmentResponse> assignments(
            @RequestParam(required = false) String search,
            @RequestParam(required = false) Long classId) {
        List<Dtos.AssignmentResponse> results = (StringUtils.hasText(search) || classId != null
                ? assignments.searchAssignments(StringUtils.hasText(search) ? search.trim() : null, classId)
                : assignments.findAll()).stream()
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
        return results;
    }

    @GetMapping("/assignments/upcoming")
    public List<Dtos.AssignmentResponse> upcomingAssignments(
            @RequestParam(defaultValue = "7") @Min(1) @Max(30) int days) {
        Instant now = Instant.now();
        return assignments.findByDueAtBetweenOrderByDueAtAsc(now, now.plusSeconds(days * 86400L)).stream()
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
    public List<Dtos.StudentResponse> students(@AuthenticationPrincipal UserAccount account) {
        List<Student> visibleStudents;
        if (account.getRole() == UserRole.STUDENT) {
            Long studentId = account.getStudentId();
            if (studentId == null) {
                throw new AccessDeniedException("Student account is not linked to a student record.");
            }
            visibleStudents = students.findById(studentId).stream().toList();
        } else {
            visibleStudents = students.findAll();
        }
        return visibleStudents.stream()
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
            @AuthenticationPrincipal UserAccount account,
            @Valid @RequestBody Dtos.CreateSubmissionRequest request) {
        requireStudentAccess(account, request.studentId());
        return ResponseEntity.accepted().body(toResponse(submissions.create(id, request)));
    }

    @GetMapping("/submissions/{id}")
    public Dtos.SubmissionResponse submission(
            @PathVariable Long id,
            @AuthenticationPrincipal UserAccount account) {
        Submission submission = submissions.findById(id);
        requireStudentAccess(account, submission.getStudent().getId());
        return toResponse(submission);
    }

    @GetMapping("/students/{studentId}/submissions")
    public List<Dtos.SubmissionResponse> studentSubmissions(
            @PathVariable Long studentId,
            @AuthenticationPrincipal UserAccount account) {
        requireStudentAccess(account, studentId);
        return submissions.findByStudent(studentId).stream().map(this::toResponse).toList();
    }

    @GetMapping("/students/{studentId}/submissions/page")
    public Dtos.SubmissionPageResponse studentSubmissionPage(
            @PathVariable Long studentId,
            @AuthenticationPrincipal UserAccount account,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        requireStudentAccess(account, studentId);
        var result = submissions.findByStudent(studentId, page, size);
        return new Dtos.SubmissionPageResponse(
                result.getContent().stream().map(this::toResponse).toList(),
                result.getNumber(),
                result.getSize(),
                result.getTotalElements(),
                result.getTotalPages()
        );
    }

    @PutMapping("/submissions/{id}/grade")
    public Dtos.SubmissionResponse manualGrade(
            @PathVariable Long id,
            @Valid @RequestBody Dtos.ManualGradeRequest request) {
        return toResponse(manualGrading.grade(id, request));
    }

    private void requireStudentAccess(UserAccount account, Long studentId) {
        if (account.getRole() == UserRole.STUDENT
                && (account.getStudentId() == null || !account.getStudentId().equals(studentId))) {
            throw new AccessDeniedException("Students can only access their own submissions.");
        }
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
