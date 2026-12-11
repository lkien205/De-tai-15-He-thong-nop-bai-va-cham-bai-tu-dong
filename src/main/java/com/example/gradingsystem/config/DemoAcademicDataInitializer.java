package com.example.gradingsystem.config;

import com.example.gradingsystem.model.*;
import com.example.gradingsystem.repository.*;
import com.example.gradingsystem.service.AuditService;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;

@Component
@Profile("api")
@Order(3)
public class DemoAcademicDataInitializer implements CommandLineRunner {
    private static final List<CourseSample> SAMPLES = List.of(
            new CourseSample("CT102", "Lap trinh Java", "CT102-01", "teacher102@grading.local", "Giang vien Java"),
            new CourseSample("CT103", "Co so du lieu", "CT103-01", "teacher103@grading.local", "Giang vien CSDL"),
            new CourseSample("CT104", "Mang may tinh", "CT104-01", "teacher104@grading.local", "Giang vien mang"),
            new CourseSample("CT105", "Phan tich he thong", "CT105-01", "teacher105@grading.local", "Giang vien phan tich")
    );

    private final CourseRepository courses;
    private final AcademicClassRepository classes;
    private final TeacherRepository teachers;
    private final StudentRepository students;
    private final ClassEnrollmentRepository enrollments;
    private final TeachingAssignmentRepository teachingAssignments;
    private final AuditService auditService;

    public DemoAcademicDataInitializer(CourseRepository courses,
                                       AcademicClassRepository classes,
                                       TeacherRepository teachers,
                                       StudentRepository students,
                                       ClassEnrollmentRepository enrollments,
                                       TeachingAssignmentRepository teachingAssignments,
                                       AuditService auditService) {
        this.courses = courses;
        this.classes = classes;
        this.teachers = teachers;
        this.students = students;
        this.enrollments = enrollments;
        this.teachingAssignments = teachingAssignments;
        this.auditService = auditService;
    }

    @Override
    @Transactional
    public void run(String... args) {
        List<Student> roster = students.findAll();
        if (roster.isEmpty()) {
            throw new IllegalStateException("Demo academic data requires seeded students.");
        }

        for (int index = 0; index < SAMPLES.size(); index++) {
            CourseSample sample = SAMPLES.get(index);
            Course course = courses.findByCodeIgnoreCase(sample.courseCode())
                    .orElseGet(() -> {
                        Course saved = courses.save(new Course(
                                sample.courseCode(), sample.courseName(), "Mon hoc demo de kiem thu quan ly lop."
                        ));
                        auditService.recordSystem("DEMO_COURSE_CREATED", "Course", saved.getId(), Map.of(
                                "code", saved.getCode()
                        ));
                        return saved;
                    });
            AcademicClass academicClass = classes
                    .findByCourse_IdAndClassCodeIgnoreCase(course.getId(), sample.classCode())
                    .orElseGet(() -> {
                        AcademicClass saved = classes.save(new AcademicClass(
                                course, sample.classCode(), "Lop " + sample.classCode(), "Hoc ky 1", "2026-2027"
                        ));
                        auditService.recordSystem("DEMO_CLASS_CREATED", "AcademicClass", saved.getId(), Map.of(
                                "classCode", saved.getClassCode()
                        ));
                        return saved;
                    });
            Teacher teacher = teachers.findByEmailIgnoreCase(sample.teacherEmail())
                    .orElseGet(() -> {
                        Teacher saved = teachers.save(new Teacher(sample.teacherName(), sample.teacherEmail()));
                        auditService.recordSystem("DEMO_TEACHER_CREATED", "Teacher", saved.getId(), Map.of(
                                "email", saved.getEmail()
                        ));
                        return saved;
                    });

            if (teachingAssignments.findByAcademicClass_IdAndTeacher_Id(
                    academicClass.getId(), teacher.getId()).isEmpty()) {
                TeachingAssignment assigned = teachingAssignments.save(
                        new TeachingAssignment(academicClass, teacher)
                );
                auditService.recordSystem("DEMO_TEACHER_ASSIGNED", "TeachingAssignment", assigned.getId(), Map.of(
                        "classId", academicClass.getId(),
                        "teacherId", teacher.getId()
                ));
            }

            for (int offset = 0; offset < Math.min(5, roster.size()); offset++) {
                Student student = roster.get((index + offset) % roster.size());
                ClassEnrollment enrollment = enrollments
                        .findByAcademicClass_IdAndStudent_Id(academicClass.getId(), student.getId())
                        .orElse(null);
                if (enrollment == null) {
                    enrollment = enrollments.save(new ClassEnrollment(academicClass, student));
                    auditService.recordSystem("DEMO_STUDENT_ENROLLED", "ClassEnrollment", enrollment.getId(),
                            Map.of("classId", academicClass.getId(), "studentId", student.getId()));
                } else if (!enrollment.isActive()) {
                    enrollment.reactivate();
                    auditService.recordSystem("DEMO_STUDENT_REACTIVATED", "ClassEnrollment", enrollment.getId(),
                            Map.of("classId", academicClass.getId(), "studentId", student.getId()));
                }
            }
        }
    }

    private record CourseSample(
            String courseCode,
            String courseName,
            String classCode,
            String teacherEmail,
            String teacherName
    ) {}
}
