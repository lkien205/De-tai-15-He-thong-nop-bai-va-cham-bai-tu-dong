package com.example.gradingsystem.service;

import com.example.gradingsystem.model.AuditEvent;
import com.example.gradingsystem.repository.AuditEventRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class AuditServiceTest {
    private final AuditEventRepository events = mock(AuditEventRepository.class);
    private final AuditService service = new AuditService(events, new ObjectMapper());

    @Test
    void recordUsesSystemActorOutsideAnHttpRequest() {
        when(events.save(any(AuditEvent.class))).thenAnswer(invocation -> invocation.getArgument(0));

        service.record("CLASS_CREATED", "AcademicClass", 12L, Map.of(
                "classCode", "CS101-A",
                "term", "Fall"
        ));

        var captor = org.mockito.ArgumentCaptor.forClass(AuditEvent.class);
        verify(events).save(captor.capture());
        AuditEvent saved = captor.getValue();
        assertEquals("system", saved.getActor());
        assertEquals("CLASS_CREATED", saved.getAction());
        assertEquals("AcademicClass", saved.getEntityType());
        assertEquals("12", saved.getEntityId());
        assertTrue(saved.getDetails().contains("\"classCode\":\"CS101-A\""));
        assertNotNull(saved.getOccurredAt());
    }

    @Test
    void listRecentClampsTheRequestedPageSize() {
        when(events.findAllByOrderByOccurredAtDesc(any())).thenReturn(
                org.springframework.data.domain.Page.empty()
        );

        assertTrue(service.listRecent(0).isEmpty());

        var captor = org.mockito.ArgumentCaptor.forClass(org.springframework.data.domain.Pageable.class);
        verify(events).findAllByOrderByOccurredAtDesc(captor.capture());
        assertEquals(1, captor.getValue().getPageSize());
    }

    @Test
    void auditSearchTrimsBlankFiltersAndBoundsPageSize() {
        when(events.searchRecent(any(), any(), any())).thenReturn(
                org.springframework.data.domain.Page.empty()
        );

        assertTrue(service.searchRecent(900, "  giangvien ", "  ").isEmpty());

        var captor = org.mockito.ArgumentCaptor.forClass(org.springframework.data.domain.Pageable.class);
        verify(events).searchRecent(eq("giangvien"), isNull(), captor.capture());
        assertEquals(500, captor.getValue().getPageSize());
    }
}
