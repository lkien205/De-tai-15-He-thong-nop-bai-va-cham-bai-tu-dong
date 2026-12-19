package com.example.gradingsystem.service;

import com.example.gradingsystem.dto.Dtos;
import com.example.gradingsystem.model.Submission;
import com.example.gradingsystem.model.SubmissionStatus;
import com.example.gradingsystem.repository.SubmissionRepository;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.Map;

@Service
@Profile("api")
public class ManualGradingService {
    private final SubmissionRepository submissions;
    private final AuditService auditService;

    public ManualGradingService(SubmissionRepository submissions, AuditService auditService) {
        this.submissions = submissions;
        this.auditService = auditService;
    }

    @Transactional
    public Submission grade(Long submissionId, Dtos.ManualGradeRequest request) {
        Submission submission = submissions.findById(submissionId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Submission not found."));
        if (submission.getStatus() == SubmissionStatus.GRADING) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Submission cannot be manually graded while automatic grading is in progress."
            );
        }

        submission.setResult(request.score(), 0, request.feedback().trim());
        auditService.record("SUBMISSION_MANUALLY_GRADED", "Submission", submissionId, Map.of(
                "score", request.score(),
                "studentId", submission.getStudent().getId(),
                "assignmentId", submission.getAssignment().getId()
        ));
        return submission;
    }
}
