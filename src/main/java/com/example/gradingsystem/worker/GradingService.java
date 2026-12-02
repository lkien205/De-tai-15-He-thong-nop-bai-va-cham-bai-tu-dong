package com.example.gradingsystem.worker;

import com.example.gradingsystem.dto.Dtos;
import com.example.gradingsystem.model.Submission;
import com.example.gradingsystem.model.SubmissionStatus;
import com.example.gradingsystem.repository.SubmissionRepository;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Profile("worker")
public class GradingService {
    private final SubmissionRepository submissions;

    public GradingService(SubmissionRepository submissions) {
        this.submissions = submissions;
    }

    @Transactional
    public void markGrading(Long submissionId) {
        Submission submission = findSubmission(submissionId);
        submission.setStatus(SubmissionStatus.GRADING);
    }

    @Transactional
    public Dtos.GradingResult gradeAndPersist(Long submissionId) {
        Submission submission = findSubmission(submissionId);
        int score = simulateScore(submission.getContent());
        String feedback = score >= 80
                ? "Bài làm tốt. Nội dung có cấu trúc rõ ràng."
                : score >= 50
                ? "Đạt yêu cầu cơ bản. Cần bổ sung giải thích và ví dụ."
                : "Cần hoàn thiện nội dung và nộp lại.";

        submission.setResult(score, feedback);
        submissions.save(submission);

        return new Dtos.GradingResult(
                submission.getId(),
                submission.getStudent().getId(),
                submission.getAssignment().getId(),
                submission.getStatus(),
                submission.getScore(),
                submission.getFeedback(),
                submission.getGradedAt()
        );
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
