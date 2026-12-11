package com.example.gradingsystem.config;

import com.example.gradingsystem.dto.QuestionBankDtos;
import com.example.gradingsystem.model.QuestionBankItem;
import com.example.gradingsystem.model.QuestionType;
import com.example.gradingsystem.repository.ExamTemplateRepository;
import com.example.gradingsystem.repository.QuestionBankRepository;
import com.example.gradingsystem.service.QuestionBankService;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Component
@Profile("api")
@Order(5)
public class QuestionBankDataInitializer implements CommandLineRunner {
    private static final List<QuestionSample> QUESTIONS = List.of(
            new QuestionSample(
                    "Do phuc tap trung binh cua Bubble Sort la bao nhieu?",
                    QuestionType.MULTIPLE_CHOICE,
                    List.of("O(n)", "O(n log n)", "O(n^2)", "O(log n)"),
                    "O(n^2)",
                    10
            ),
            new QuestionSample(
                    "Khoa chinh trong co so du lieu co muc dich gi?",
                    QuestionType.SHORT_ANSWER,
                    List.of(),
                    "Dinh danh duy nhat moi ban ghi trong bang.",
                    10
            ),
            new QuestionSample(
                    "Neu cac buoc chinh cua tim kiem nhi phan.",
                    QuestionType.SHORT_ANSWER,
                    List.of(),
                    "So sanh voi phan tu giua va tiep tuc tren nua mang phu hop.",
                    10
            ),
            new QuestionSample(
                    "HTTP status nao thuong dung khi tao tai nguyen thanh cong?",
                    QuestionType.MULTIPLE_CHOICE,
                    List.of("200 OK", "201 Created", "204 No Content", "404 Not Found"),
                    "201 Created",
                    10
            ),
            new QuestionSample(
                    "Phan biet HTTP PUT va PATCH.",
                    QuestionType.SHORT_ANSWER,
                    List.of(),
                    "PUT thay the toan bo tai nguyen; PATCH cap nhat mot phan.",
                    15
            ),
            new QuestionSample(
                    "Trong Java, dong goi (encapsulation) chu yeu su dung cach nao?",
                    QuestionType.MULTIPLE_CHOICE,
                    List.of(
                            "An du lieu bang private va cung cap phuong thuc truy cap",
                            "Viet tat ca thuoc tinh thanh public",
                            "Chi su dung static",
                            "Ke thua tu moi lop"
                    ),
                    "An du lieu bang private va cung cap phuong thuc truy cap",
                    10
            ),
            new QuestionSample(
                    "Ke ten hai test case quan trong cho chuc nang dang nhap.",
                    QuestionType.SHORT_ANSWER,
                    List.of(),
                    "Dang nhap dung mat khau; tu choi mat khau sai hoac tai khoan khong ton tai.",
                    15
            ),
            new QuestionSample(
                    "Khoa ngoai giup dam bao dieu gi?",
                    QuestionType.SHORT_ANSWER,
                    List.of(),
                    "Tinh toan ven tham chieu giua ban ghi cua cac bang lien quan.",
                    10
            )
    );

    private static final List<TemplateSample> TEMPLATES = List.of(
            new TemplateSample(
                    "Bo de thuat toan co ban",
                    "Mang, sap xep va tim kiem.",
                    List.of(QUESTIONS.get(0), QUESTIONS.get(2), QUESTIONS.get(5))
            ),
            new TemplateSample(
                    "Bo de co so du lieu",
                    "Khoa chinh, khoa ngoai va mo hinh du lieu.",
                    List.of(QUESTIONS.get(1), QUESTIONS.get(7), QUESTIONS.get(6))
            ),
            new TemplateSample(
                    "Bo de thiet ke REST API",
                    "HTTP method, status code va kiem thu endpoint.",
                    List.of(QUESTIONS.get(3), QUESTIONS.get(4), QUESTIONS.get(6))
            ),
            new TemplateSample(
                    "Kiem tra giua ky tong hop",
                    "Cau hoi tong hop thuat toan, co so du lieu va API.",
                    List.of(QUESTIONS.get(0), QUESTIONS.get(1), QUESTIONS.get(3), QUESTIONS.get(4))
            ),
            new TemplateSample(
                    "Bo de Java va kiem thu",
                    "Lap trinh huong doi tuong va kiem thu phan mem.",
                    List.of(QUESTIONS.get(5), QUESTIONS.get(6), QUESTIONS.get(2))
            )
    );

    private final QuestionBankRepository questions;
    private final ExamTemplateRepository templates;
    private final QuestionBankService questionBank;

    public QuestionBankDataInitializer(QuestionBankRepository questions,
                                       ExamTemplateRepository templates,
                                       QuestionBankService questionBank) {
        this.questions = questions;
        this.templates = templates;
        this.questionBank = questionBank;
    }

    @Override
    public void run(String... args) {
        Map<String, Long> questionIds = new HashMap<>();
        for (QuestionSample sample : QUESTIONS) {
            Long questionId = questions.findByPrompt(sample.prompt())
                    .map(QuestionBankItem::getId)
                    .orElseGet(() -> questionBank.createQuestion(new QuestionBankDtos.QuestionRequest(
                            sample.prompt(),
                            sample.type(),
                            sample.options(),
                            sample.expectedAnswer(),
                            sample.defaultPoints()
                    )).id());
            questionIds.put(sample.prompt(), questionId);
        }

        for (TemplateSample sample : TEMPLATES) {
            Long templateId = templates.findByTitleIgnoreCase(sample.title())
                    .map(existing -> existing.getId())
                    .orElseGet(() -> questionBank.createTemplate(new QuestionBankDtos.ExamTemplateRequest(
                            sample.title(), sample.description()
                    )).id());

            Set<Long> includedQuestions = new HashSet<>();
            questionBank.getTemplate(templateId).questions()
                    .forEach(item -> includedQuestions.add(item.questionId()));
            for (QuestionSample question : sample.questions()) {
                Long questionId = questionIds.get(question.prompt());
                if (!includedQuestions.contains(questionId)) {
                    questionBank.addQuestion(templateId, new QuestionBankDtos.AddQuestionRequest(
                            questionId, question.defaultPoints()
                    ));
                    includedQuestions.add(questionId);
                }
            }
        }
    }

    private record QuestionSample(
            String prompt,
            QuestionType type,
            List<String> options,
            String expectedAnswer,
            int defaultPoints
    ) {}

    private record TemplateSample(String title, String description, List<QuestionSample> questions) {}
}
