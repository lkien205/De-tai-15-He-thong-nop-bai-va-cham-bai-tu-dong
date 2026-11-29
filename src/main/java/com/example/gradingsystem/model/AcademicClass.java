package com.example.gradingsystem.model;

import jakarta.persistence.*;

@Entity
@Table(name = "academic_classes", uniqueConstraints = {
        @UniqueConstraint(columnNames = {"course_id", "class_code"})
})
public class AcademicClass {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false, fetch = FetchType.LAZY)
    @JoinColumn(name = "course_id", nullable = false)
    private Course course;

    @Column(name = "class_code", nullable = false, length = 40)
    private String classCode;

    @Column(nullable = false)
    private String name;

    @Column(nullable = false, length = 40)
    private String term;

    @Column(nullable = false, length = 20)
    private String academicYear;

    protected AcademicClass() {}

    public AcademicClass(Course course, String classCode, String name, String term, String academicYear) {
        this.course = course;
        this.classCode = classCode;
        this.name = name;
        this.term = term;
        this.academicYear = academicYear;
    }

    public Long getId() { return id; }
    public Course getCourse() { return course; }
    public String getClassCode() { return classCode; }
    public String getName() { return name; }
    public String getTerm() { return term; }
    public String getAcademicYear() { return academicYear; }
}
