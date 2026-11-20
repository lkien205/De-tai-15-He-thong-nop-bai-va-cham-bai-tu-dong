package com.example.gradingsystem.repository;

import com.example.gradingsystem.model.Submission;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface SubmissionRepository extends JpaRepository<Submission, Long> {
    List<Submission> findByStudentIdOrderBySubmittedAtDesc(Long studentId);
    long countByStudent_Id(Long studentId);
    boolean existsByStudent_IdAndAssignment_IdAndContent(Long studentId, Long assignmentId, String content);
}
