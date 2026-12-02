package com.example.gradingsystem.service;

import com.example.gradingsystem.dto.Dtos;
import com.example.gradingsystem.model.AcademicClass;
import com.example.gradingsystem.model.Assignment;
import com.example.gradingsystem.model.Course;
import com.example.gradingsystem.model.ScheduleEvent;
import com.example.gradingsystem.model.ScheduleEventType;
import com.example.gradingsystem.repository.AcademicClassRepository;
import com.example.gradingsystem.repository.AssignmentRepository;
import com.example.gradingsystem.repository.ScheduleEventRepository;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class ScheduleServiceTest {
    private final AcademicClassRepository classes = mock(AcademicClassRepository.class);
    private final ScheduleEventRepository events = mock(ScheduleEventRepository.class);
    private final AssignmentRepository assignments = mock(AssignmentRepository.class);
    private final AuditService auditService = mock(AuditService.class);
    private final ScheduleService service = new ScheduleService(classes, events, assignments, auditService);
    private final AcademicClass academicClass = new AcademicClass(
            new Course("CS101", "Computer Science", null), "CS101-A", "Class A", "Fall", "2026"
    );

    @Test
    void createEventRejectsAnEndTimeThatIsNotAfterStartTime() {
        Instant start = Instant.parse("2026-12-24T10:00:00Z");
        when(classes.findById(1L)).thenReturn(Optional.of(academicClass));

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> service.createEvent(1L, new Dtos.ScheduleEventRequest(
                        "Lecture", ScheduleEventType.CLASS, start, start, null, null
                ))
        );

        assertEquals(HttpStatus.BAD_REQUEST, exception.getStatusCode());
        verify(events, never()).save(any());
    }

    @Test
    void createEventRejectsOverlappingEventsForTheSameClass() {
        Instant start = Instant.parse("2026-12-24T10:00:00Z");
        when(classes.findById(1L)).thenReturn(Optional.of(academicClass));
        ScheduleEvent existing = new ScheduleEvent(
                academicClass,
                "Existing",
                ScheduleEventType.CLASS,
                start.minusSeconds(1800),
                start.plusSeconds(1800),
                null,
                null
        );
        when(events.findByAcademicClass_IdOrderByStartsAtAsc(1L)).thenReturn(List.of(existing));

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> service.createEvent(1L, new Dtos.ScheduleEventRequest(
                        "Lecture", ScheduleEventType.CLASS, start, start.plusSeconds(3600), null, null
                ))
        );

        assertEquals(HttpStatus.CONFLICT, exception.getStatusCode());
        verify(events, never()).save(any());
    }

    @Test
    void updateDeadlinePersistsDueDateAndLatePolicy() {
        Assignment assignment = new Assignment("Assignment", "Description", academicClass);
        Instant deadline = Instant.parse("2026-12-31T23:59:00Z");
        when(assignments.findById(5L)).thenReturn(Optional.of(assignment));

        Dtos.AssignmentScheduleResponse result = service.updateDeadline(
                5L, new Dtos.AssignmentDeadlineRequest(deadline, 5, true)
        );

        assertEquals(deadline, assignment.getDueAt());
        assertEquals(5, result.latePenaltyPerDay());
        assertTrue(result.allowLate());
        assertSame(academicClass, assignment.getAcademicClass());
    }
}
