package com.example.gradingsystem.controller;

import com.example.gradingsystem.dto.AcademicDtos;
import com.example.gradingsystem.service.AcademicManagementService;
import jakarta.validation.Valid;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

@RestController
@Profile("api")
public class AcademicManagementController {
    private final AcademicManagementService service;

    public AcademicManagementController(AcademicManagementService service) {
        this.service = service;
    }

    @GetMapping("/courses")
    public List<AcademicDtos.CourseResponse> courses() {
        return service.listCourses();
    }

    @PostMapping("/courses")
    @ResponseStatus(HttpStatus.CREATED)
    public AcademicDtos.CourseResponse createCourse(@Valid @RequestBody AcademicDtos.CourseRequest request) {
        return service.createCourse(request);
    }

    @GetMapping("/classes")
    public List<AcademicDtos.ClassResponse> classes(@RequestParam(required = false) Long courseId) {
        return service.listClasses(courseId);
    }

    @PostMapping("/classes")
    @ResponseStatus(HttpStatus.CREATED)
    public AcademicDtos.ClassResponse createClass(@Valid @RequestBody AcademicDtos.ClassRequest request) {
        return service.createClass(request);
    }

    @GetMapping("/teachers")
    public List<AcademicDtos.TeacherResponse> teachers() {
        return service.listTeachers();
    }

    @PostMapping("/teachers")
    @ResponseStatus(HttpStatus.CREATED)
    public AcademicDtos.TeacherResponse createTeacher(@Valid @RequestBody AcademicDtos.TeacherRequest request) {
        return service.createTeacher(request);
    }

    @GetMapping("/classes/{classId}/students")
    public List<AcademicDtos.RosterStudentResponse> students(@PathVariable Long classId) {
        return service.listStudents(classId);
    }

    @PostMapping("/classes/{classId}/students/{studentId}")
    @ResponseStatus(HttpStatus.CREATED)
    public AcademicDtos.RosterStudentResponse enrollStudent(
            @PathVariable Long classId,
            @PathVariable Long studentId) {
        return service.enrollStudent(classId, studentId);
    }

    @DeleteMapping("/classes/{classId}/students/{studentId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void removeStudent(@PathVariable Long classId, @PathVariable Long studentId) {
        service.removeStudent(classId, studentId);
    }

    @GetMapping("/classes/{classId}/teachers")
    public List<AcademicDtos.TeachingAssignmentResponse> classTeachers(@PathVariable Long classId) {
        return service.listClassTeachers(classId);
    }

    @PostMapping("/classes/{classId}/teachers/{teacherId}")
    @ResponseStatus(HttpStatus.CREATED)
    public AcademicDtos.TeachingAssignmentResponse assignTeacher(
            @PathVariable Long classId,
            @PathVariable Long teacherId) {
        return service.assignTeacher(classId, teacherId);
    }

    @DeleteMapping("/classes/{classId}/teachers/{teacherId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void removeTeacher(@PathVariable Long classId, @PathVariable Long teacherId) {
        service.removeTeacher(classId, teacherId);
    }

    @GetMapping("/teachers/{teacherId}/classes")
    public List<AcademicDtos.ClassResponse> teacherClasses(@PathVariable Long teacherId) {
        return service.listTeacherClasses(teacherId);
    }

    @GetMapping("/classes/{classId}/assignments")
    public List<AcademicDtos.ClassAssignmentResponse> classAssignments(@PathVariable Long classId) {
        return service.listClassAssignments(classId);
    }

    @PostMapping("/classes/{classId}/assignments")
    @ResponseStatus(HttpStatus.CREATED)
    public AcademicDtos.ClassAssignmentResponse linkAssignment(
            @PathVariable Long classId,
            @Valid @RequestBody AcademicDtos.AssignmentLinkRequest request) {
        return service.linkAssignment(classId, request.assignmentId());
    }
}
