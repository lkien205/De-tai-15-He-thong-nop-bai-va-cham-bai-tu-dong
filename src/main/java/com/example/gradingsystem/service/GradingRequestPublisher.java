package com.example.gradingsystem.service;

import com.example.gradingsystem.dto.Dtos;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import static com.example.gradingsystem.config.RabbitMQConfig.GRADING_QUEUE;

@Component
@Profile("api")
public class GradingRequestPublisher {
    private final RabbitTemplate rabbitTemplate;

    public GradingRequestPublisher(RabbitTemplate rabbitTemplate) {
        this.rabbitTemplate = rabbitTemplate;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void publishAfterSubmissionCommit(SubmissionSubmittedEvent event) {
        rabbitTemplate.convertAndSend(GRADING_QUEUE, new Dtos.GradingRequest(event.submissionId()));
    }
}
