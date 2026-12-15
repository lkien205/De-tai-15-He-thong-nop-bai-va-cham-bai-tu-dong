package com.example.gradingsystem.config;

import com.example.gradingsystem.model.*;
import com.example.gradingsystem.repository.*;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

@Component
@Profile("api")
@Order(2)
public class AcademicDataInitializer implements CommandLineRunner {
    private final CourseRepository courses;
    private final AcademicClassRepository classes;
    private final TeacherRepository teachers;
    private final StudentRepository students;
    private final ClassEnrollmentRepository enrollments;
    private final TeachingAssignmentRepository teachingAssignments;
    private final AssignmentRepository assignments;

    public AcademicDataInitializer(CourseRepository courses,
                                   AcademicClassRepository classes,
                                   TeacherRepository teachers,
                                   StudentRepository students,
                                   ClassEnrollmentRepository enrollments,
                                   TeachingAssignmentRepository teachingAssignments,
                                   AssignmentRepository assignments) {
        this.courses = courses;
        this.classes = classes;
        this.teachers = teachers;
        this.students = students;
        this.enrollments = enrollments;
        this.teachingAssignments = teachingAssignments;
        this.assignments = assignments;
    }

    @Override
    public void run(String... args) {
        Course course = courses.findByCodeIgnoreCase("CT101")
                .orElseGet(() -> courses.save(new Course(
                        "CT101",
                        "Nhap mon Cong nghe thong tin",
                        "Mon hoc mau cho lop thuc hanh."
                )));
        AcademicClass academicClass = classes
                .findByCourse_IdAndClassCodeIgnoreCase(course.getId(), "CT101-01")
                .orElseGet(() -> classes.save(new AcademicClass(
                        course, "CT101-01", "Lop CT101-01", "Hoc ky 1", "2026-2027"
                )));
        String oldTeacherEmail = "teacher.demo@grading.local";
        String teacherEmail = "giangvien@grading.local";
        var oldTeacher = teachers.findByEmailIgnoreCase(oldTeacherEmail);
        var currentTeacher = teachers.findByEmailIgnoreCase(teacherEmail);
        if (oldTeacher.isPresent() && currentTeacher.isPresent()
                && !oldTeacher.get().getId().equals(currentTeacher.get().getId())) {
            throw new IllegalStateException("Both legacy and current teacher accounts exist.");
        }
        Teacher teacher = oldTeacher.or(() -> currentTeacher)
                .orElseGet(() -> teachers.save(new Teacher("Giảng viên", teacherEmail)));
        teacher.updateProfile("Giảng viên", teacherEmail);

        for (Student student : students.findAll()) {
            if (!enrollments.existsByAcademicClass_IdAndStudent_IdAndActiveTrue(
                    academicClass.getId(), student.getId())) {
                enrollments.save(new ClassEnrollment(academicClass, student));
            }
        }

        if (teachingAssignments.findByAcademicClass_IdAndTeacher_Id(
                academicClass.getId(), teacher.getId()).isEmpty()) {
            teachingAssignments.save(new TeachingAssignment(academicClass, teacher));
        }

        for (Assignment assignment : assignments.findAll()) {
            if (assignment.getAcademicClass() == null) {
                assignment.assignToClass(academicClass);
                assignments.save(assignment);
            }
        }
    }
}
