package com.example.gradingsystem.model;

import jakarta.persistence.*;

@Entity
@Table(name = "exam_template_questions", uniqueConstraints = {
        @UniqueConstraint(name = "uk_exam_question", columnNames = {"exam_template_id", "question_id"}),
        @UniqueConstraint(name = "uk_exam_position", columnNames = {"exam_template_id", "position"})
})
public class ExamTemplateQuestion {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false, fetch = FetchType.LAZY)
    @JoinColumn(name = "exam_template_id", nullable = false)
    private ExamTemplate examTemplate;

    @ManyToOne(optional = false, fetch = FetchType.EAGER)
    @JoinColumn(name = "question_id", nullable = false)
    private QuestionBankItem question;

    @Column(nullable = false)
    private int position;

    @Column(nullable = false)
    private int points;

    protected ExamTemplateQuestion() {}

    public ExamTemplateQuestion(ExamTemplate examTemplate,
                                QuestionBankItem question,
                                int position,
                                int points) {
        this.examTemplate = examTemplate;
        this.question = question;
        this.position = position;
        this.points = points;
    }

    public Long getId() { return id; }
    public ExamTemplate getExamTemplate() { return examTemplate; }
    public QuestionBankItem getQuestion() { return question; }
    public int getPosition() { return position; }
    public int getPoints() { return points; }
}
