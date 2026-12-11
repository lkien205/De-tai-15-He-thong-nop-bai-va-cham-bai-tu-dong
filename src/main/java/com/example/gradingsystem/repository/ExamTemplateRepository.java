package com.example.gradingsystem.repository;

import com.example.gradingsystem.model.ExamTemplate;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ExamTemplateRepository extends JpaRepository<ExamTemplate, Long> {
    java.util.List<ExamTemplate> findAllByOrderByCreatedAtDesc();
    java.util.Optional<ExamTemplate> findByTitleIgnoreCase(String title);
}
