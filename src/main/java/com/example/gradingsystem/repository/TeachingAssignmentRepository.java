package com.example.gradingsystem.repository;

import com.example.gradingsystem.model.TeachingAssignment;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface TeachingAssignmentRepository extends JpaRepository<TeachingAssignment, Long> {
    List<TeachingAssignment> findByAcademicClass_IdOrderByTeacher_FullName(Long classId);
    List<TeachingAssignment> findByTeacher_IdOrderByAcademicClass_ClassCode(Long teacherId);
    Optional<TeachingAssignment> findByAcademicClass_IdAndTeacher_Id(Long classId, Long teacherId);
}
