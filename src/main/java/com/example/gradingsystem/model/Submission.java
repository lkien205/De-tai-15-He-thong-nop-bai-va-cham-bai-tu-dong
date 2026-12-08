package com.example.gradingsystem.model;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "submissions")
public class Submission {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false, fetch = FetchType.EAGER)
    private Assignment assignment;

    @ManyToOne(optional = false, fetch = FetchType.EAGER)
    private Student student;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String content;

    @Column(nullable = false)
    private Instant submittedAt;

    private Instant dueAtSnapshot;

    @Column(nullable = false, columnDefinition = "integer not null default 0")
    private int latePenaltyPerDaySnapshot;

    @Column(nullable = false, columnDefinition = "boolean not null default true")
    private boolean allowLateSnapshot = true;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private SubmissionStatus status;

    private Integer score;

    private Integer rawScore;

    @Column(nullable = false, columnDefinition = "integer not null default 0")
    private int latePenalty;

    @Column(columnDefinition = "TEXT")
    private String feedback;

    private Instant gradedAt;

    protected Submission() {}

    public Submission(Assignment assignment, Student student, String content) {
        this.assignment = assignment;
        this.student = student;
        this.content = content;
        this.submittedAt = Instant.now();
        this.dueAtSnapshot = assignment.getDueAt();
        this.latePenaltyPerDaySnapshot = assignment.getLatePenaltyPerDay();
        this.allowLateSnapshot = assignment.isAllowLate();
        this.status = SubmissionStatus.SUBMITTED;
    }

    public Long getId() { return id; }
    public Assignment getAssignment() { return assignment; }
    public Student getStudent() { return student; }
    public String getContent() { return content; }
    public Instant getSubmittedAt() { return submittedAt; }
    public Instant getDueAtSnapshot() { return dueAtSnapshot; }
    public int getLatePenaltyPerDaySnapshot() { return latePenaltyPerDaySnapshot; }
    public boolean isAllowLateSnapshot() { return allowLateSnapshot; }
    public SubmissionStatus getStatus() { return status; }
    public Integer getScore() { return score; }
    public Integer getRawScore() { return rawScore; }
    public int getLatePenalty() { return latePenalty; }
    public String getFeedback() { return feedback; }
    public Instant getGradedAt() { return gradedAt; }
    public boolean isLate() {
        return dueAtSnapshot != null && submittedAt.isAfter(dueAtSnapshot);
    }

    public void setStatus(SubmissionStatus status) { this.status = status; }
    public void setResult(Integer score, String feedback) {
        setResult(score, 0, feedback);
    }

    public void setResult(Integer rawScore, int latePenalty, String feedback) {
        this.rawScore = rawScore;
        this.latePenalty = latePenalty;
        this.score = Math.max(0, rawScore - latePenalty);
        this.feedback = feedback;
        this.status = SubmissionStatus.GRADED;
        this.gradedAt = Instant.now();
    }
}
