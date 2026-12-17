package com.example.gradingsystem.service;

import com.example.gradingsystem.model.AuditEvent;
import com.example.gradingsystem.repository.AuditEventRepository;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.security.Principal;
import java.time.Instant;
import java.util.List;
import java.util.Map;

@Service
public class AuditService {
    private final AuditEventRepository events;
    private final ObjectMapper objectMapper;

    public AuditService(AuditEventRepository events, ObjectMapper objectMapper) {
        this.events = events;
        this.objectMapper = objectMapper;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void record(String action, String entityType, Object entityId, Map<String, ?> details) {
        save(currentActor(), action, entityType, entityId, details);
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void recordSystem(String action, String entityType, Object entityId, Map<String, ?> details) {
        save("system", action, entityType, entityId, details);
    }

    private void save(String actor, String action, String entityType, Object entityId, Map<String, ?> details) {
        String encodedDetails;
        try {
            encodedDetails = objectMapper.writeValueAsString(details);
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("Could not serialize audit details.", exception);
        }
        events.save(new AuditEvent(
                actor,
                action,
                entityType,
                String.valueOf(entityId),
                encodedDetails,
                Instant.now()
        ));
    }

    @Transactional(readOnly = true)
    public List<AuditEvent> listRecent(int limit) {
        int boundedLimit = Math.max(1, Math.min(limit, 500));
        return events.findAllByOrderByOccurredAtDesc(
                PageRequest.of(0, boundedLimit, Sort.by(Sort.Direction.DESC, "occurredAt"))
        ).getContent();
    }

    @Transactional(readOnly = true)
    public List<AuditEvent> searchRecent(int limit, String actor, String action) {
        int boundedLimit = Math.max(1, Math.min(limit, 500));
        String actorFilter = clean(actor);
        String actionFilter = clean(action);
        return events.searchRecent(
                actorFilter,
                actionFilter,
                PageRequest.of(0, boundedLimit)
        ).getContent();
    }

    private String clean(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private String currentActor() {
        if (RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attributes) {
            HttpServletRequest request = attributes.getRequest();
            Principal principal = request.getUserPrincipal();
            if (principal != null && !principal.getName().isBlank()) {
                return principal.getName();
            }
            return "unauthenticated";
        }
        return "system";
    }
}
