package com.example.gradingsystem.repository;

import com.example.gradingsystem.model.QuestionBankItem;
import org.springframework.data.jpa.repository.JpaRepository;

public interface QuestionBankRepository extends JpaRepository<QuestionBankItem, Long> {
    java.util.List<QuestionBankItem> findAllByOrderByIdDesc();
    java.util.Optional<QuestionBankItem> findByPrompt(String prompt);
}
