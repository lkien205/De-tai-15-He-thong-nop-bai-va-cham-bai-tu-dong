package com.example.gradingsystem.model;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "class_enrollments", uniqueConstraints = {
        @UniqueConstraint(columnNames = {"class_id", "student_id"})
})
public class ClassEnrollment {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false, fetch = FetchType.LAZY)
    @JoinColumn(name = "class_id", nullable = false)
    private AcademicClass academicClass;

    @ManyToOne(optional = false, fetch = FetchType.LAZY)
    @JoinColumn(name = "student_id", nullable = false)
    private Student student;

    @Column(nullable = false)
    private Instant enrolledAt;

    @Column(nullable = false)
    private boolean active;

    protected ClassEnrollment() {}

    public ClassEnrollment(AcademicClass academicClass, Student student) {
        this.academicClass = academicClass;
        this.student = student;
        this.enrolledAt = Instant.now();
        this.active = true;
    }

    public Long getId() { return id; }
    public AcademicClass getAcademicClass() { return academicClass; }
    public Student getStudent() { return student; }
    public Instant getEnrolledAt() { return enrolledAt; }
    public boolean isActive() { return active; }

    public void deactivate() { this.active = false; }

    public void reactivate() {
        this.active = true;
        this.enrolledAt = Instant.now();
    }
}
