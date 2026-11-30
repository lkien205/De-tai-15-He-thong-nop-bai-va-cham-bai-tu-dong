package com.example.gradingsystem.model;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "assignments")
public class Assignment {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String title;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String description;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "class_id")
    private AcademicClass academicClass;

    private Instant dueAt;

    @Column(nullable = false, columnDefinition = "integer not null default 0")
    private int latePenaltyPerDay;

    @Column(nullable = false, columnDefinition = "boolean not null default true")
    private boolean allowLate = true;

    protected Assignment() {}

    public Assignment(String title, String description) {
        this(title, description, null);
    }

    public Assignment(String title, String description, AcademicClass academicClass) {
        this.title = title;
        this.description = description;
        this.academicClass = academicClass;
    }

    public Long getId() { return id; }
    public String getTitle() { return title; }
    public String getDescription() { return description; }
    public AcademicClass getAcademicClass() { return academicClass; }
    public Instant getDueAt() { return dueAt; }
    public int getLatePenaltyPerDay() { return latePenaltyPerDay; }
    public boolean isAllowLate() { return allowLate; }

    public void assignToClass(AcademicClass academicClass) {
        this.academicClass = academicClass;
    }

    public void updateDeadline(Instant dueAt, int latePenaltyPerDay, boolean allowLate) {
        this.dueAt = dueAt;
        this.latePenaltyPerDay = latePenaltyPerDay;
        this.allowLate = allowLate;
    }
}
