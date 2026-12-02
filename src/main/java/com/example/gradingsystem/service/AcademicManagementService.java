package com.example.gradingsystem.service;

import com.example.gradingsystem.dto.AcademicDtos;
import com.example.gradingsystem.model.*;
import com.example.gradingsystem.repository.*;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Map;

@Service
@Transactional
public class AcademicManagementService {
    private final CourseRepository courses;
    private final AcademicClassRepository classes;
    private final TeacherRepository teachers;
    private final StudentRepository students;
    private final ClassEnrollmentRepository enrollments;
    private final TeachingAssignmentRepository teachingAssignments;
    private final AssignmentRepository assignments;
    private final AuditService auditService;

    public AcademicManagementService(CourseRepository courses,
                                     AcademicClassRepository classes,
                                     TeacherRepository teachers,
                                     StudentRepository students,
                                     ClassEnrollmentRepository enrollments,
                                     TeachingAssignmentRepository teachingAssignments,
                                     AssignmentRepository assignments,
                                     AuditService auditService) {
        this.courses = courses;
        this.classes = classes;
        this.teachers = teachers;
        this.students = students;
        this.enrollments = enrollments;
        this.teachingAssignments = teachingAssignments;
        this.assignments = assignments;
        this.auditService = auditService;
    }

    @Transactional(readOnly = true)
    public List<AcademicDtos.CourseResponse> listCourses() {
        return courses.findAll().stream().map(this::toCourseResponse).toList();
    }

    public AcademicDtos.CourseResponse createCourse(AcademicDtos.CourseRequest request) {
        String code = request.code().trim().toUpperCase();
        if (courses.existsByCodeIgnoreCase(code)) {
            throw conflict("Course code already exists: " + code);
        }
        Course course = courses.save(new Course(code, request.name().trim(), clean(request.description())));
        auditService.record("COURSE_CREATED", "Course", course.getId(), Map.of(
                "code", course.getCode(),
                "name", course.getName()
        ));
        return toCourseResponse(course);
    }

    @Transactional(readOnly = true)
    public List<AcademicDtos.ClassResponse> listClasses(Long courseId) {
        List<AcademicClass> result = courseId == null
                ? classes.findAll()
                : classes.findByCourse_IdOrderByClassCode(courseId);
        return result.stream().map(this::toClassResponse).toList();
    }

    public AcademicDtos.ClassResponse createClass(AcademicDtos.ClassRequest request) {
        Course course = courses.findById(request.courseId())
                .orElseThrow(() -> notFound("Course not found: " + request.courseId()));
        if (classes.findByCourse_IdAndClassCodeIgnoreCase(course.getId(), request.classCode().trim()).isPresent()) {
            throw conflict("Class code already exists for this course: " + request.classCode());
        }
        AcademicClass academicClass = new AcademicClass(
                course,
                request.classCode().trim().toUpperCase(),
                request.name().trim(),
                request.term().trim(),
                request.academicYear().trim()
        );
        academicClass = classes.save(academicClass);
        auditService.record("CLASS_CREATED", "AcademicClass", academicClass.getId(), Map.of(
                "courseId", course.getId(),
                "classCode", academicClass.getClassCode(),
                "term", academicClass.getTerm(),
                "academicYear", academicClass.getAcademicYear()
        ));
        return toClassResponse(academicClass);
    }

    @Transactional(readOnly = true)
    public List<AcademicDtos.TeacherResponse> listTeachers() {
        return teachers.findAll().stream().map(this::toTeacherResponse).toList();
    }

    public AcademicDtos.TeacherResponse createTeacher(AcademicDtos.TeacherRequest request) {
        String email = request.email().trim().toLowerCase();
        if (teachers.existsByEmailIgnoreCase(email)) {
            throw conflict("Teacher email already exists: " + email);
        }
        Teacher teacher = teachers.save(new Teacher(request.fullName().trim(), email));
        auditService.record("TEACHER_CREATED", "Teacher", teacher.getId(), Map.of(
                "email", teacher.getEmail()
        ));
        return toTeacherResponse(teacher);
    }

    @Transactional(readOnly = true)
    public List<AcademicDtos.RosterStudentResponse> listStudents(Long classId) {
        findClass(classId);
        return enrollments.findByAcademicClass_IdAndActiveTrueOrderByStudent_Name(classId).stream()
                .map(enrollment -> new AcademicDtos.RosterStudentResponse(
                        enrollment.getStudent().getId(),
                        enrollment.getStudent().getName(),
                        enrollment.getEnrolledAt()
                ))
                .toList();
    }

    public AcademicDtos.RosterStudentResponse enrollStudent(Long classId, Long studentId) {
        AcademicClass academicClass = findClass(classId);
        Student student = students.findById(studentId)
                .orElseThrow(() -> notFound("Student not found: " + studentId));
        ClassEnrollment enrollment = enrollments.findByAcademicClass_IdAndStudent_Id(classId, studentId)
                .map(existing -> {
                    if (existing.isActive()) {
                        throw conflict("Student is already enrolled in this class.");
                    }
                    existing.reactivate();
                    return existing;
                })
                .orElseGet(() -> new ClassEnrollment(academicClass, student));
        enrollment = enrollments.save(enrollment);
        auditService.record("STUDENT_ENROLLED", "ClassEnrollment", enrollment.getId(), Map.of(
                "classId", academicClass.getId(),
                "studentId", student.getId()
        ));
        return new AcademicDtos.RosterStudentResponse(student.getId(), student.getName(), enrollment.getEnrolledAt());
    }

    public void removeStudent(Long classId, Long studentId) {
        ClassEnrollment enrollment = enrollments.findByAcademicClass_IdAndStudent_Id(classId, studentId)
                .orElseThrow(() -> notFound("Enrollment not found."));
        if (!enrollment.isActive()) {
            throw conflict("Student is not currently enrolled in this class.");
        }
        enrollment.deactivate();
        auditService.record("STUDENT_REMOVED_FROM_CLASS", "ClassEnrollment", enrollment.getId(), Map.of(
                "classId", classId,
                "studentId", studentId
        ));
    }

    @Transactional(readOnly = true)
    public List<AcademicDtos.TeachingAssignmentResponse> listClassTeachers(Long classId) {
        findClass(classId);
        return teachingAssignments.findByAcademicClass_IdOrderByTeacher_FullName(classId).stream()
                .map(this::toTeachingAssignmentResponse)
                .toList();
    }

    public AcademicDtos.TeachingAssignmentResponse assignTeacher(Long classId, Long teacherId) {
        AcademicClass academicClass = findClass(classId);
        Teacher teacher = teachers.findById(teacherId)
                .orElseThrow(() -> notFound("Teacher not found: " + teacherId));
        if (teachingAssignments.findByAcademicClass_IdAndTeacher_Id(classId, teacherId).isPresent()) {
            throw conflict("Teacher is already assigned to this class.");
        }
        TeachingAssignment assignment = teachingAssignments.save(new TeachingAssignment(academicClass, teacher));
        auditService.record("TEACHER_ASSIGNED_TO_CLASS", "TeachingAssignment", assignment.getId(), Map.of(
                "classId", classId,
                "teacherId", teacherId
        ));
        return toTeachingAssignmentResponse(assignment);
    }

    public void removeTeacher(Long classId, Long teacherId) {
        TeachingAssignment assignment = teachingAssignments.findByAcademicClass_IdAndTeacher_Id(classId, teacherId)
                .orElseThrow(() -> notFound("Teacher assignment not found."));
        Long assignmentId = assignment.getId();
        teachingAssignments.delete(assignment);
        auditService.record("TEACHER_REMOVED_FROM_CLASS", "TeachingAssignment", assignmentId, Map.of(
                "classId", classId,
                "teacherId", teacherId
        ));
    }

    @Transactional(readOnly = true)
    public List<AcademicDtos.ClassResponse> listTeacherClasses(Long teacherId) {
        if (!teachers.existsById(teacherId)) {
            throw notFound("Teacher not found: " + teacherId);
        }
        return teachingAssignments.findByTeacher_IdOrderByAcademicClass_ClassCode(teacherId).stream()
                .map(assignment -> toClassResponse(assignment.getAcademicClass()))
                .toList();
    }

    @Transactional(readOnly = true)
    public List<AcademicDtos.ClassAssignmentResponse> listClassAssignments(Long classId) {
        findClass(classId);
        return assignments.findByAcademicClass_IdOrderByTitle(classId).stream()
                .map(assignment -> new AcademicDtos.ClassAssignmentResponse(
                        assignment.getId(),
                        assignment.getTitle(),
                        assignment.getDescription()
                ))
                .toList();
    }

    public AcademicDtos.ClassAssignmentResponse linkAssignment(Long classId, Long assignmentId) {
        AcademicClass academicClass = findClass(classId);
        Assignment assignment = assignments.findById(assignmentId)
                .orElseThrow(() -> notFound("Assignment not found: " + assignmentId));
        if (assignment.getAcademicClass() != null
                && !assignment.getAcademicClass().getId().equals(classId)) {
            throw conflict("Assignment already belongs to another class.");
        }
        assignment.assignToClass(academicClass);
        auditService.record("ASSIGNMENT_LINKED_TO_CLASS", "Assignment", assignmentId, Map.of(
                "classId", classId,
                "title", assignment.getTitle()
        ));
        return new AcademicDtos.ClassAssignmentResponse(
                assignment.getId(),
                assignment.getTitle(),
                assignment.getDescription()
        );
    }

    private AcademicClass findClass(Long classId) {
        return classes.findById(classId)
                .orElseThrow(() -> notFound("Class not found: " + classId));
    }

    private AcademicDtos.CourseResponse toCourseResponse(Course course) {
        return new AcademicDtos.CourseResponse(
                course.getId(), course.getCode(), course.getName(), course.getDescription()
        );
    }

    private AcademicDtos.ClassResponse toClassResponse(AcademicClass academicClass) {
        return new AcademicDtos.ClassResponse(
                academicClass.getId(),
                academicClass.getCourse().getId(),
                academicClass.getCourse().getCode(),
                academicClass.getClassCode(),
                academicClass.getName(),
                academicClass.getTerm(),
                academicClass.getAcademicYear()
        );
    }

    private AcademicDtos.TeacherResponse toTeacherResponse(Teacher teacher) {
        return new AcademicDtos.TeacherResponse(teacher.getId(), teacher.getFullName(), teacher.getEmail());
    }

    private AcademicDtos.TeachingAssignmentResponse toTeachingAssignmentResponse(TeachingAssignment assignment) {
        Teacher teacher = assignment.getTeacher();
        return new AcademicDtos.TeachingAssignmentResponse(
                teacher.getId(), teacher.getFullName(), teacher.getEmail(), assignment.getAssignedAt()
        );
    }

    private String clean(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private ResponseStatusException notFound(String message) {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, message);
    }

    private ResponseStatusException conflict(String message) {
        return new ResponseStatusException(HttpStatus.CONFLICT, message);
    }
}
