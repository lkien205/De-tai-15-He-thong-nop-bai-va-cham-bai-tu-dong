package com.example.gradingsystem.service;

import com.example.gradingsystem.dto.AcademicDtos;
import com.example.gradingsystem.model.AcademicClass;
import com.example.gradingsystem.model.ClassEnrollment;
import com.example.gradingsystem.model.Course;
import com.example.gradingsystem.model.Student;
import com.example.gradingsystem.repository.*;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class AcademicManagementServiceTest {
    private final CourseRepository courses = mock(CourseRepository.class);
    private final AcademicClassRepository classes = mock(AcademicClassRepository.class);
    private final TeacherRepository teachers = mock(TeacherRepository.class);
    private final StudentRepository students = mock(StudentRepository.class);
    private final ClassEnrollmentRepository enrollments = mock(ClassEnrollmentRepository.class);
    private final TeachingAssignmentRepository teachingAssignments = mock(TeachingAssignmentRepository.class);
    private final AssignmentRepository assignments = mock(AssignmentRepository.class);
    private final AuditService auditService = mock(AuditService.class);
    private final AcademicManagementService service = new AcademicManagementService(
            courses, classes, teachers, students, enrollments, teachingAssignments, assignments, auditService
    );

    @Test
    void createCourseTrimsAndUppercasesCodeBeforeSaving() {
        when(courses.existsByCodeIgnoreCase("CS101")).thenReturn(false);
        when(courses.save(any(Course.class))).thenAnswer(invocation -> invocation.getArgument(0));

        AcademicDtos.CourseResponse result = service.createCourse(
                new AcademicDtos.CourseRequest(" cs101 ", "Computer Science", null)
        );

        assertEquals("CS101", result.code());
        verify(courses).save(argThat(course -> course.getCode().equals("CS101")));
    }

    @Test
    void createCourseRejectsDuplicateCodeIgnoringCase() {
        when(courses.existsByCodeIgnoreCase("CS101")).thenReturn(true);

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> service.createCourse(new AcademicDtos.CourseRequest("cs101", "Duplicate", null))
        );

        assertEquals(HttpStatus.CONFLICT, exception.getStatusCode());
        verify(courses, never()).save(any(Course.class));
    }

    @Test
    void enrollStudentRejectsAnAlreadyActiveEnrollment() {
        AcademicClass academicClass = new AcademicClass(
                new Course("CS101", "Computer Science", null), "CS101-A", "Class A", "Fall", "2026"
        );
        Student student = new Student("Student One");
        ClassEnrollment enrollment = new ClassEnrollment(academicClass, student);
        when(classes.findById(10L)).thenReturn(Optional.of(academicClass));
        when(students.findById(20L)).thenReturn(Optional.of(student));
        when(enrollments.findByAcademicClass_IdAndStudent_Id(10L, 20L)).thenReturn(Optional.of(enrollment));

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> service.enrollStudent(10L, 20L)
        );

        assertEquals(HttpStatus.CONFLICT, exception.getStatusCode());
        verify(enrollments, never()).save(any(ClassEnrollment.class));
    }
}
