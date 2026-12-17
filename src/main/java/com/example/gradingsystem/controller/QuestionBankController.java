package com.example.gradingsystem.controller;

import com.example.gradingsystem.dto.QuestionBankDtos;
import com.example.gradingsystem.service.QuestionBankService;
import jakarta.validation.Valid;
import org.springframework.context.annotation.Profile;
import org.springframework.web.bind.annotation.*;
import com.example.gradingsystem.model.QuestionType;

import java.util.List;

@RestController
@Profile("api")
public class QuestionBankController {
    private final QuestionBankService questionBank;

    public QuestionBankController(QuestionBankService questionBank) {
        this.questionBank = questionBank;
    }

    @GetMapping("/question-bank")
    public List<QuestionBankDtos.QuestionResponse> listQuestions(
            @RequestParam(required = false) String search,
            @RequestParam(required = false) QuestionType type) {
        return questionBank.listQuestions(search, type);
    }

    @PostMapping("/question-bank")
    public QuestionBankDtos.QuestionResponse createQuestion(
            @Valid @RequestBody QuestionBankDtos.QuestionRequest request) {
        return questionBank.createQuestion(request);
    }

    @DeleteMapping("/question-bank/{questionId}")
    public void deleteQuestion(@PathVariable Long questionId) {
        questionBank.deleteQuestion(questionId);
    }

    @GetMapping("/exam-templates")
    public List<QuestionBankDtos.ExamTemplateResponse> listTemplates() {
        return questionBank.listTemplates();
    }

    @PostMapping("/exam-templates")
    public QuestionBankDtos.ExamTemplateResponse createTemplate(
            @Valid @RequestBody QuestionBankDtos.ExamTemplateRequest request) {
        return questionBank.createTemplate(request);
    }

    @DeleteMapping("/exam-templates/{templateId}")
    public void deleteTemplate(@PathVariable Long templateId) {
        questionBank.deleteTemplate(templateId);
    }

    @GetMapping("/exam-templates/{templateId}")
    public QuestionBankDtos.ExamTemplateDetailResponse getTemplate(@PathVariable Long templateId) {
        return questionBank.getTemplate(templateId);
    }

    @PostMapping("/exam-templates/{templateId}/questions")
    public QuestionBankDtos.ExamTemplateDetailResponse addQuestion(
            @PathVariable Long templateId,
            @Valid @RequestBody QuestionBankDtos.AddQuestionRequest request) {
        return questionBank.addQuestion(templateId, request);
    }

    @DeleteMapping("/exam-templates/{templateId}/questions/{questionId}")
    public QuestionBankDtos.ExamTemplateDetailResponse removeQuestion(
            @PathVariable Long templateId,
            @PathVariable Long questionId) {
        return questionBank.removeQuestion(templateId, questionId);
    }
}
