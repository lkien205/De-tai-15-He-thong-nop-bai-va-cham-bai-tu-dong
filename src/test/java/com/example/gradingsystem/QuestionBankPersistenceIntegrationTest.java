package com.example.gradingsystem;

import com.example.gradingsystem.dto.QuestionBankDtos;
import com.example.gradingsystem.model.QuestionType;
import com.example.gradingsystem.service.QuestionBankService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

@SpringBootTest
class QuestionBankPersistenceIntegrationTest {
    @Autowired
    private QuestionBankService questionBank;

    @Test
    @Transactional
    void questionCanBeAddedToAndRemovedFromExamTemplate() {
        var question = questionBank.createQuestion(new QuestionBankDtos.QuestionRequest(
                "Integration question",
                QuestionType.MULTIPLE_CHOICE,
                List.of("Choice A", "Choice B"),
                "Choice A",
                10
        ));
        var exam = questionBank.createTemplate(
                new QuestionBankDtos.ExamTemplateRequest("Integration exam", "Temporary integration test")
        );
        var detail = questionBank.addQuestion(
                exam.id(),
                new QuestionBankDtos.AddQuestionRequest(question.id(), 15)
        );

        assertEquals(1, detail.questions().size());
        assertEquals(question.id(), detail.questions().get(0).questionId());
        assertEquals(15, detail.questions().get(0).points());

        questionBank.deleteTemplate(exam.id());
        questionBank.deleteQuestion(question.id());
    }
}
