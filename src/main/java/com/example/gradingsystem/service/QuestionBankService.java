package com.example.gradingsystem.service;

import com.example.gradingsystem.dto.QuestionBankDtos;
import com.example.gradingsystem.model.ExamTemplate;
import com.example.gradingsystem.model.ExamTemplateQuestion;
import com.example.gradingsystem.model.QuestionBankItem;
import com.example.gradingsystem.model.QuestionType;
import com.example.gradingsystem.repository.ExamTemplateQuestionRepository;
import com.example.gradingsystem.repository.ExamTemplateRepository;
import com.example.gradingsystem.repository.QuestionBankRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Locale;
import java.util.Map;

@Service
@Transactional
public class QuestionBankService {
    private final QuestionBankRepository questions;
    private final ExamTemplateRepository templates;
    private final ExamTemplateQuestionRepository templateQuestions;
    private final AuditService auditService;

    public QuestionBankService(QuestionBankRepository questions,
                               ExamTemplateRepository templates,
                               ExamTemplateQuestionRepository templateQuestions,
                               AuditService auditService) {
        this.questions = questions;
        this.templates = templates;
        this.templateQuestions = templateQuestions;
        this.auditService = auditService;
    }

    @Transactional(readOnly = true)
    public List<QuestionBankDtos.QuestionResponse> listQuestions(String search, QuestionType type) {
        String query = search == null ? "" : search.trim();
        List<QuestionBankItem> matches;
        if (query.isEmpty() && type == null) {
            matches = questions.findAllByOrderByIdDesc();
        } else if (query.isEmpty()) {
            matches = questions.findByTypeOrderByIdDesc(type);
        } else if (type == null) {
            matches = questions.findByPromptContainingIgnoreCaseOrderByIdDesc(query);
        } else {
            matches = questions.findByPromptContainingIgnoreCaseAndTypeOrderByIdDesc(query, type);
        }
        return matches.stream().map(this::toQuestionResponse).toList();
    }

    public QuestionBankDtos.QuestionResponse createQuestion(QuestionBankDtos.QuestionRequest request) {
        List<String> options = normalizeOptions(request.options());
        String expectedAnswer = clean(request.expectedAnswer());
        validateQuestion(request.type(), options, expectedAnswer);
        QuestionBankItem question = questions.save(new QuestionBankItem(
                request.prompt().trim(),
                request.type(),
                options,
                expectedAnswer,
                request.defaultPoints()
        ));
        auditService.record("QUESTION_CREATED", "QuestionBankItem", question.getId(), Map.of(
                "type", question.getType().name(),
                "defaultPoints", question.getDefaultPoints()
        ));
        return toQuestionResponse(question);
    }

    public void deleteQuestion(Long questionId) {
        QuestionBankItem question = findQuestion(questionId);
        if (templateQuestions.existsByQuestion_Id(questionId)) {
            throw conflict("Question is used by an exam template.");
        }
        questions.delete(question);
        auditService.record("QUESTION_DELETED", "QuestionBankItem", questionId, Map.of(
                "type", question.getType().name()
        ));
    }

    @Transactional(readOnly = true)
    public List<QuestionBankDtos.ExamTemplateResponse> listTemplates() {
        return templates.findAllByOrderByCreatedAtDesc().stream()
                .map(template -> new QuestionBankDtos.ExamTemplateResponse(
                        template.getId(),
                        template.getTitle(),
                        template.getDescription(),
                        template.getCreatedAt(),
                        templateQuestions.countByExamTemplate_Id(template.getId())
                ))
                .toList();
    }

    public QuestionBankDtos.ExamTemplateResponse createTemplate(
            QuestionBankDtos.ExamTemplateRequest request) {
        ExamTemplate template = templates.save(new ExamTemplate(
                request.title().trim(),
                clean(request.description())
        ));
        auditService.record("EXAM_TEMPLATE_CREATED", "ExamTemplate", template.getId(), Map.of(
                "title", template.getTitle()
        ));
        return new QuestionBankDtos.ExamTemplateResponse(
                template.getId(), template.getTitle(), template.getDescription(), template.getCreatedAt(), 0
        );
    }

    public void deleteTemplate(Long templateId) {
        ExamTemplate template = findTemplate(templateId);
        List<ExamTemplateQuestion> items =
                templateQuestions.findByExamTemplate_IdOrderByPosition(templateId);
        templateQuestions.deleteAll(items);
        templates.delete(template);
        auditService.record("EXAM_TEMPLATE_DELETED", "ExamTemplate", templateId, Map.of(
                "title", template.getTitle(),
                "questionCount", items.size()
        ));
    }

    @Transactional(readOnly = true)
    public QuestionBankDtos.ExamTemplateDetailResponse getTemplate(Long templateId) {
        ExamTemplate template = findTemplate(templateId);
        List<QuestionBankDtos.ExamQuestionResponse> items =
                templateQuestions.findByExamTemplate_IdOrderByPosition(templateId).stream()
                        .map(this::toExamQuestionResponse)
                        .toList();
        return new QuestionBankDtos.ExamTemplateDetailResponse(
                template.getId(),
                template.getTitle(),
                template.getDescription(),
                template.getCreatedAt(),
                items
        );
    }

    public QuestionBankDtos.ExamTemplateDetailResponse addQuestion(
            Long templateId,
            QuestionBankDtos.AddQuestionRequest request) {
        ExamTemplate template = findTemplate(templateId);
        QuestionBankItem question = findQuestion(request.questionId());
        if (templateQuestions.findByExamTemplate_IdAndQuestion_Id(templateId, question.getId()).isPresent()) {
            throw conflict("Question is already in this exam template.");
        }
        int position = templateQuestions.findMaximumPosition(templateId) + 1;
        ExamTemplateQuestion item = templateQuestions.save(new ExamTemplateQuestion(
                template, question, position, request.points()
        ));
        auditService.record("QUESTION_ADDED_TO_EXAM_TEMPLATE", "ExamTemplate", templateId, Map.of(
                "questionId", question.getId(),
                "position", item.getPosition(),
                "points", item.getPoints()
        ));
        return getTemplate(templateId);
    }

    public QuestionBankDtos.ExamTemplateDetailResponse removeQuestion(Long templateId, Long questionId) {
        findTemplate(templateId);
        ExamTemplateQuestion item = templateQuestions.findByExamTemplate_IdAndQuestion_Id(templateId, questionId)
                .orElseThrow(() -> notFound("Question is not part of this exam template."));
        templateQuestions.delete(item);
        auditService.record("QUESTION_REMOVED_FROM_EXAM_TEMPLATE", "ExamTemplate", templateId, Map.of(
                "questionId", questionId
        ));
        return getTemplate(templateId);
    }

    private List<String> normalizeOptions(List<String> suppliedOptions) {
        if (suppliedOptions == null) return List.of();
        if (suppliedOptions.stream().anyMatch(option -> option == null || option.isBlank())) {
            throw badRequest("Question options cannot be blank.");
        }
        return suppliedOptions.stream().map(String::trim).toList();
    }

    private void validateQuestion(QuestionType type, List<String> options, String expectedAnswer) {
        if (type == QuestionType.MULTIPLE_CHOICE) {
            if (options.size() < 2) {
                throw badRequest("Multiple-choice questions require at least two options.");
            }
            if (options.stream().map(option -> option.toLowerCase(Locale.ROOT)).distinct().count()
                    != options.size()) {
                throw badRequest("Multiple-choice options must be unique.");
            }
            if (expectedAnswer == null
                    || options.stream().noneMatch(option -> option.equalsIgnoreCase(expectedAnswer))) {
                throw badRequest("The expected answer must match one of the options.");
            }
        } else if (!options.isEmpty()) {
            throw badRequest("Short-answer questions cannot have multiple-choice options.");
        }
    }

    private QuestionBankDtos.QuestionResponse toQuestionResponse(QuestionBankItem question) {
        return new QuestionBankDtos.QuestionResponse(
                question.getId(),
                question.getPrompt(),
                question.getType(),
                question.getOptions(),
                question.getExpectedAnswer(),
                question.getDefaultPoints()
        );
    }

    private QuestionBankDtos.ExamQuestionResponse toExamQuestionResponse(ExamTemplateQuestion item) {
        QuestionBankItem question = item.getQuestion();
        return new QuestionBankDtos.ExamQuestionResponse(
                question.getId(),
                question.getPrompt(),
                question.getType(),
                question.getOptions(),
                question.getExpectedAnswer(),
                item.getPosition(),
                item.getPoints()
        );
    }

    private QuestionBankItem findQuestion(Long questionId) {
        return questions.findById(questionId)
                .orElseThrow(() -> notFound("Question not found: " + questionId));
    }

    private ExamTemplate findTemplate(Long templateId) {
        return templates.findById(templateId)
                .orElseThrow(() -> notFound("Exam template not found: " + templateId));
    }

    private String clean(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private ResponseStatusException notFound(String message) {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, message);
    }

    private ResponseStatusException conflict(String message) {
        return new ResponseStatusException(HttpStatus.CONFLICT, message);
    }

    private ResponseStatusException badRequest(String message) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
    }
}
