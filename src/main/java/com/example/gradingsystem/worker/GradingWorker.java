package com.example.gradingsystem.worker;

import com.example.gradingsystem.dto.Dtos;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

import static com.example.gradingsystem.config.RabbitMQConfig.GRADING_QUEUE;
import static com.example.gradingsystem.config.RabbitMQConfig.RESULT_QUEUE;

@Component
@Profile("worker")
public class GradingWorker {
    private final GradingService gradingService;
    private final RabbitTemplate rabbitTemplate;

    public GradingWorker(GradingService gradingService, RabbitTemplate rabbitTemplate) {
        this.gradingService = gradingService;
        this.rabbitTemplate = rabbitTemplate;
    }

    @RabbitListener(queues = GRADING_QUEUE)
    public void grade(Dtos.GradingRequest request) {
        gradingService.markGrading(request.submissionId());
        simulateProcessingDelay();
        Dtos.GradingResult result = gradingService.gradeAndPersist(request.submissionId());
        rabbitTemplate.convertAndSend(RESULT_QUEUE, result);
    }

    private void simulateProcessingDelay() {
        try {
            Thread.sleep(1500);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Grading worker was interrupted", exception);
        }
    }
}
