package com.example.gradingsystem.model;

import jakarta.persistence.*;

import java.time.Instant;

@Entity
@Table(name = "exam_templates")
public class ExamTemplate {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 160)
    private String title;

    @Column(columnDefinition = "TEXT")
    private String description;

    @Column(nullable = false)
    private Instant createdAt;

    protected ExamTemplate() {}

    public ExamTemplate(String title, String description) {
        this.title = title;
        this.description = description;
        this.createdAt = Instant.now();
    }

    public Long getId() { return id; }
    public String getTitle() { return title; }
    public String getDescription() { return description; }
    public Instant getCreatedAt() { return createdAt; }
}
