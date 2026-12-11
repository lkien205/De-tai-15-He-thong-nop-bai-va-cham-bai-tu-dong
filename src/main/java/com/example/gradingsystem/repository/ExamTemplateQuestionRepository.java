package com.example.gradingsystem.repository;

import com.example.gradingsystem.model.ExamTemplateQuestion;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface ExamTemplateQuestionRepository extends JpaRepository<ExamTemplateQuestion, Long> {
    List<ExamTemplateQuestion> findByExamTemplate_IdOrderByPosition(Long examTemplateId);
    Optional<ExamTemplateQuestion> findByExamTemplate_IdAndQuestion_Id(Long examTemplateId, Long questionId);
    boolean existsByQuestion_Id(Long questionId);
    int countByExamTemplate_Id(Long examTemplateId);

    @Query("select coalesce(max(item.position), 0) from ExamTemplateQuestion item where item.examTemplate.id = :examTemplateId")
    int findMaximumPosition(@Param("examTemplateId") Long examTemplateId);
}
