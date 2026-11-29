package com.example.gradingsystem.model;

import jakarta.persistence.*;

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

    public void assignToClass(AcademicClass academicClass) {
        this.academicClass = academicClass;
    }
}
