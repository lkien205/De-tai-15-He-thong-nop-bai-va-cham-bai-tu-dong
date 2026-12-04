package com.example.gradingsystem.notification;

import com.example.gradingsystem.dto.Dtos;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.context.annotation.Profile;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Component;

import static com.example.gradingsystem.config.RabbitMQConfig.RESULT_QUEUE;

@Component
@Profile("notification")
public class GradingNotificationService {
    private final SimpMessagingTemplate messagingTemplate;

    public GradingNotificationService(SimpMessagingTemplate messagingTemplate) {
        this.messagingTemplate = messagingTemplate;
    }

    @RabbitListener(queues = RESULT_QUEUE)
    public void notifyStudent(Dtos.GradingResult result) {
        messagingTemplate.convertAndSend("/topic/students/" + result.studentId(), result);
    }
}
