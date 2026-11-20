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

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private SubmissionStatus status;

    private Integer score;

    @Column(columnDefinition = "TEXT")
    private String feedback;

    private Instant gradedAt;

    protected Submission() {}

    public Submission(Assignment assignment, Student student, String content) {
        this.assignment = assignment;
        this.student = student;
        this.content = content;
        this.submittedAt = Instant.now();
        this.status = SubmissionStatus.SUBMITTED;
    }

    public Long getId() { return id; }
    public Assignment getAssignment() { return assignment; }
    public Student getStudent() { return student; }
    public String getContent() { return content; }
    public Instant getSubmittedAt() { return submittedAt; }
    public SubmissionStatus getStatus() { return status; }
    public Integer getScore() { return score; }
    public String getFeedback() { return feedback; }
    public Instant getGradedAt() { return gradedAt; }

    public void setStatus(SubmissionStatus status) { this.status = status; }
    public void setResult(Integer score, String feedback) {
        this.score = score;
        this.feedback = feedback;
        this.status = SubmissionStatus.GRADED;
        this.gradedAt = Instant.now();
    }
}
