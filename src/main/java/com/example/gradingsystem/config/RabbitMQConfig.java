package com.example.gradingsystem.config;

import org.springframework.amqp.core.Queue;
import org.springframework.amqp.support.converter.Jackson2JsonMessageConverter;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class RabbitMQConfig {
    public static final String GRADING_QUEUE = "grading.requests";
    public static final String RESULT_QUEUE = "grading.results";

    @Bean
    Queue gradingQueue() {
        return new Queue(GRADING_QUEUE, true);
    }

    @Bean
    Queue resultQueue() {
        return new Queue(RESULT_QUEUE, true);
    }

    @Bean
    MessageConverter messageConverter() {
        return new Jackson2JsonMessageConverter();
    }
}
