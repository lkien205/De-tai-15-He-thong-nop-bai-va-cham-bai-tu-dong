package com.example.gradingsystem.model;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "teaching_assignments", uniqueConstraints = {
        @UniqueConstraint(columnNames = {"class_id", "teacher_id"})
})
public class TeachingAssignment {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false, fetch = FetchType.LAZY)
    @JoinColumn(name = "class_id", nullable = false)
    private AcademicClass academicClass;

    @ManyToOne(optional = false, fetch = FetchType.LAZY)
    @JoinColumn(name = "teacher_id", nullable = false)
    private Teacher teacher;

    @Column(nullable = false)
    private Instant assignedAt;

    protected TeachingAssignment() {}

    public TeachingAssignment(AcademicClass academicClass, Teacher teacher) {
        this.academicClass = academicClass;
        this.teacher = teacher;
        this.assignedAt = Instant.now();
    }

    public Long getId() { return id; }
    public AcademicClass getAcademicClass() { return academicClass; }
    public Teacher getTeacher() { return teacher; }
    public Instant getAssignedAt() { return assignedAt; }
}
