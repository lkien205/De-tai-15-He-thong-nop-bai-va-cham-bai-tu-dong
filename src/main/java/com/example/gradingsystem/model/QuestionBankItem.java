package com.example.gradingsystem.model;

import jakarta.persistence.*;

import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "question_bank_items")
public class QuestionBankItem {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String prompt;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private QuestionType type;

    @ElementCollection
    @CollectionTable(name = "question_options", joinColumns = @JoinColumn(name = "question_id"))
    @Column(name = "option_text", nullable = false, columnDefinition = "TEXT")
    @OrderColumn(name = "option_order")
    private List<String> options = new ArrayList<>();

    @Column(columnDefinition = "TEXT")
    private String expectedAnswer;

    @Column(nullable = false)
    private int defaultPoints;

    protected QuestionBankItem() {}

    public QuestionBankItem(String prompt,
                            QuestionType type,
                            List<String> options,
                            String expectedAnswer,
                            int defaultPoints) {
        this.prompt = prompt;
        this.type = type;
        this.options = new ArrayList<>(options);
        this.expectedAnswer = expectedAnswer;
        this.defaultPoints = defaultPoints;
    }

    public Long getId() { return id; }
    public String getPrompt() { return prompt; }
    public QuestionType getType() { return type; }
    public List<String> getOptions() { return List.copyOf(options); }
    public String getExpectedAnswer() { return expectedAnswer; }
    public int getDefaultPoints() { return defaultPoints; }
}
