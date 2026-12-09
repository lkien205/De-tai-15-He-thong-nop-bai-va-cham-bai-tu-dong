package com.example.gradingsystem.worker;

import com.example.gradingsystem.dto.Dtos;
import com.example.gradingsystem.model.Submission;
import com.example.gradingsystem.model.SubmissionStatus;
import com.example.gradingsystem.repository.SubmissionRepository;
import com.example.gradingsystem.service.AuditService;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;

@Service
@Profile("worker")
public class GradingService {
    private final SubmissionRepository submissions;
    private final AuditService auditService;

    public GradingService(SubmissionRepository submissions, AuditService auditService) {
        this.submissions = submissions;
        this.auditService = auditService;
    }

    @Transactional
    public void markGrading(Long submissionId) {
        Submission submission = findSubmission(submissionId);
        submission.setStatus(SubmissionStatus.GRADING);
        auditService.recordSystem("GRADING_STARTED", "Submission", submissionId, java.util.Map.of(
                "assignmentId", String.valueOf(submission.getAssignment().getId()),
                "studentId", String.valueOf(submission.getStudent().getId())
        ));
    }

    @Transactional
    public Dtos.GradingResult gradeAndPersist(Long submissionId) {
        Submission submission = findSubmission(submissionId);
        int rawScore = simulateScore(submission.getContent());
        int latePenalty = calculateLatePenalty(submission, rawScore);
        String feedback = rawScore >= 80
                ? "Bài làm tốt. Nội dung có cấu trúc rõ ràng."
                : rawScore >= 50
                ? "Đạt yêu cầu cơ bản. Cần bổ sung giải thích và ví dụ."
                : "Cần hoàn thiện nội dung và nộp lại.";
        if (latePenalty > 0) {
            feedback += " Trừ " + latePenalty + " điểm do nộp trễ.";
        }

        submission.setResult(rawScore, latePenalty, feedback);
        submissions.save(submission);
        auditService.recordSystem("GRADING_COMPLETED", "Submission", submissionId, java.util.Map.of(
                "score", submission.getScore(),
                "rawScore", rawScore,
                "latePenalty", latePenalty,
                "status", submission.getStatus().name()
        ));

        return new Dtos.GradingResult(
                submission.getId(),
                submission.getStudent().getId(),
                submission.getAssignment().getId(),
                submission.getStatus(),
                submission.getScore(),
                submission.getRawScore(),
                submission.getLatePenalty(),
                submission.isLate(),
                submission.getFeedback(),
                submission.getGradedAt()
        );
    }

    private int calculateLatePenalty(Submission submission, int rawScore) {
        Instant dueAt = submission.getDueAtSnapshot();
        int penaltyPerDay = submission.getLatePenaltyPerDaySnapshot();
        if (dueAt == null || !submission.getSubmittedAt().isAfter(dueAt) || penaltyPerDay <= 0) {
            return 0;
        }

        long lateSeconds = Duration.between(dueAt, submission.getSubmittedAt()).getSeconds();
        long lateDays = (lateSeconds + 86_399L) / 86_400L;
        long daysToZero = (rawScore + (long) penaltyPerDay - 1) / penaltyPerDay;
        return lateDays >= daysToZero ? rawScore : (int) (lateDays * penaltyPerDay);
    }

    private Submission findSubmission(Long submissionId) {
        return submissions.findById(submissionId)
                .orElseThrow(() -> new IllegalArgumentException("Submission not found: " + submissionId));
    }

    private int simulateScore(String content) {
        int lengthPoints = Math.min(content.length() / 10, 40);
        int keywordPoints = 0;
        String normalized = content.toLowerCase();
        for (String keyword : new String[]{"thuật toán", "giải thích", "ví dụ", "kết quả", "code", "test"}) {
            if (normalized.contains(keyword)) keywordPoints += 10;
        }
        return Math.min(100, 30 + lengthPoints + keywordPoints);
    }
}
