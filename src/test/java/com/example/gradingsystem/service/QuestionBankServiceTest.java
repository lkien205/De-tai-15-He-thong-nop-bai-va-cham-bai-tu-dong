package com.example.gradingsystem.service;

import com.example.gradingsystem.dto.QuestionBankDtos;
import com.example.gradingsystem.model.ExamTemplate;
import com.example.gradingsystem.model.ExamTemplateQuestion;
import com.example.gradingsystem.model.QuestionBankItem;
import com.example.gradingsystem.model.QuestionType;
import com.example.gradingsystem.repository.ExamTemplateQuestionRepository;
import com.example.gradingsystem.repository.ExamTemplateRepository;
import com.example.gradingsystem.repository.QuestionBankRepository;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class QuestionBankServiceTest {
    private final QuestionBankRepository questions = mock(QuestionBankRepository.class);
    private final ExamTemplateRepository templates = mock(ExamTemplateRepository.class);
    private final ExamTemplateQuestionRepository templateQuestions =
            mock(ExamTemplateQuestionRepository.class);
    private final AuditService auditService = mock(AuditService.class);
    private final QuestionBankService service =
            new QuestionBankService(questions, templates, templateQuestions, auditService);

    @Test
    void createsNormalizedMultipleChoiceQuestion() {
        when(questions.save(any(QuestionBankItem.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        service.createQuestion(new QuestionBankDtos.QuestionRequest(
                "  Select the right answer  ",
                QuestionType.MULTIPLE_CHOICE,
                List.of(" A ", "B"),
                "A",
                5
        ));

        var captor = org.mockito.ArgumentCaptor.forClass(QuestionBankItem.class);
        verify(questions).save(captor.capture());
        assertEquals("Select the right answer", captor.getValue().getPrompt());
        assertEquals(List.of("A", "B"), captor.getValue().getOptions());
        assertEquals("A", captor.getValue().getExpectedAnswer());
        verify(auditService).record(eq("QUESTION_CREATED"), eq("QuestionBankItem"), any(),
                anyMap());
    }

    @Test
    void rejectsMultipleChoiceQuestionWithInvalidAnswer() {
        assertThrows(org.springframework.web.server.ResponseStatusException.class,
                () -> service.createQuestion(new QuestionBankDtos.QuestionRequest(
                        "Select one", QuestionType.MULTIPLE_CHOICE, List.of("A", "B"), "C", 5
                )));

        verifyNoInteractions(questions);
    }

    @Test
    void filtersQuestionListByPromptAndQuestionType() {
        QuestionBankItem item = new QuestionBankItem(
                "Binary search", QuestionType.SHORT_ANSWER, List.of(), "Divide the range", 5
        );
        when(questions.findByPromptContainingIgnoreCaseAndTypeOrderByIdDesc(
                "binary", QuestionType.SHORT_ANSWER
        )).thenReturn(List.of(item));

        var result = service.listQuestions(" binary ", QuestionType.SHORT_ANSWER);

        assertEquals(1, result.size());
        assertEquals("Binary search", result.get(0).prompt());
        verify(questions).findByPromptContainingIgnoreCaseAndTypeOrderByIdDesc(
                "binary", QuestionType.SHORT_ANSWER
        );
    }

    @Test
    void appendsQuestionAfterHighestExistingPosition() {
        ExamTemplate template = mock(ExamTemplate.class);
        QuestionBankItem question = mock(QuestionBankItem.class);
        when(templates.findById(3L)).thenReturn(Optional.of(template));
        when(questions.findById(8L)).thenReturn(Optional.of(question));
        when(templateQuestions.findByExamTemplate_IdAndQuestion_Id(3L, 8L))
                .thenReturn(Optional.empty());
        when(templateQuestions.findMaximumPosition(3L)).thenReturn(4);
        when(templateQuestions.save(any(ExamTemplateQuestion.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
        when(templateQuestions.findByExamTemplate_IdOrderByPosition(3L)).thenReturn(List.of());
        when(template.getId()).thenReturn(3L);
        when(template.getTitle()).thenReturn("Midterm");
        when(template.getCreatedAt()).thenReturn(java.time.Instant.EPOCH);

        service.addQuestion(3L, new QuestionBankDtos.AddQuestionRequest(8L, 10));

        var captor = org.mockito.ArgumentCaptor.forClass(ExamTemplateQuestion.class);
        verify(templateQuestions).save(captor.capture());
        assertEquals(5, captor.getValue().getPosition());
        assertEquals(10, captor.getValue().getPoints());
    }
}
