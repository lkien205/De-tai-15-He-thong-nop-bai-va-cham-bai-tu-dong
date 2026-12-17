package com.example.gradingsystem.repository;

import com.example.gradingsystem.model.QuestionBankItem;
import com.example.gradingsystem.model.QuestionType;
import org.springframework.data.jpa.repository.JpaRepository;

public interface QuestionBankRepository extends JpaRepository<QuestionBankItem, Long> {
    java.util.List<QuestionBankItem> findAllByOrderByIdDesc();
    java.util.Optional<QuestionBankItem> findByPrompt(String prompt);
    java.util.List<QuestionBankItem> findByPromptContainingIgnoreCaseAndTypeOrderByIdDesc(
            String prompt, QuestionType type);
    java.util.List<QuestionBankItem> findByPromptContainingIgnoreCaseOrderByIdDesc(String prompt);
    java.util.List<QuestionBankItem> findByTypeOrderByIdDesc(QuestionType type);
}
