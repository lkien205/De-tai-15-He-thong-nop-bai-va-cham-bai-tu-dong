package com.example.gradingsystem.repository;

import com.example.gradingsystem.model.ClassEnrollment;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface ClassEnrollmentRepository extends JpaRepository<ClassEnrollment, Long> {
    List<ClassEnrollment> findByAcademicClass_IdAndActiveTrueOrderByStudent_Name(Long classId);
    Optional<ClassEnrollment> findByAcademicClass_IdAndStudent_Id(Long classId, Long studentId);
    boolean existsByAcademicClass_IdAndStudent_IdAndActiveTrue(Long classId, Long studentId);
}
