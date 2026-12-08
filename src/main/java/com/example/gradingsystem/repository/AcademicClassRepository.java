package com.example.gradingsystem.repository;

import com.example.gradingsystem.model.AcademicClass;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface AcademicClassRepository extends JpaRepository<AcademicClass, Long> {
    List<AcademicClass> findByCourse_IdOrderByClassCode(Long courseId);
    Optional<AcademicClass> findByCourse_IdAndClassCodeIgnoreCase(Long courseId, String classCode);
}
