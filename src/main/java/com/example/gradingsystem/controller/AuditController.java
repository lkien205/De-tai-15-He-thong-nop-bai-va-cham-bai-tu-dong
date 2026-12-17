package com.example.gradingsystem.controller;

import com.example.gradingsystem.model.AuditEvent;
import com.example.gradingsystem.service.AuditService;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.context.annotation.Profile;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.List;

@RestController
@Profile("api")
@Validated
public class AuditController {
    private final AuditService auditService;

    public AuditController(AuditService auditService) {
        this.auditService = auditService;
    }

    @GetMapping("/audit-events")
    public List<AuditEventResponse> recentEvents(
            @RequestParam(defaultValue = "100") @Min(1) @Max(500) int limit,
            @RequestParam(required = false) String actor,
            @RequestParam(required = false) String action) {
        return auditService.searchRecent(limit, actor, action).stream()
                .map(AuditEventResponse::from)
                .toList();
    }

    public record AuditEventResponse(
            Long id,
            String actor,
            String action,
            String entityType,
            String entityId,
            String details,
            Instant occurredAt
    ) {
        static AuditEventResponse from(AuditEvent event) {
            return new AuditEventResponse(
                    event.getId(),
                    event.getActor(),
                    event.getAction(),
                    event.getEntityType(),
                    event.getEntityId(),
                    event.getDetails(),
                    event.getOccurredAt()
            );
        }
    }
}
