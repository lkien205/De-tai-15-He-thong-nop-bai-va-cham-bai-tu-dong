package com.example.gradingsystem.service;

import com.example.gradingsystem.dto.Dtos;
import com.example.gradingsystem.model.AcademicClass;
import com.example.gradingsystem.model.Assignment;
import com.example.gradingsystem.model.ScheduleEvent;
import com.example.gradingsystem.repository.AcademicClassRepository;
import com.example.gradingsystem.repository.AssignmentRepository;
import com.example.gradingsystem.repository.ScheduleEventRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Map;
import java.util.Objects;

@Service
@Transactional
public class ScheduleService {
    private final AcademicClassRepository classes;
    private final ScheduleEventRepository events;
    private final AssignmentRepository assignments;
    private final AuditService auditService;

    public ScheduleService(AcademicClassRepository classes,
                           ScheduleEventRepository events,
                           AssignmentRepository assignments,
                           AuditService auditService) {
        this.classes = classes;
        this.events = events;
        this.assignments = assignments;
        this.auditService = auditService;
    }

    @Transactional(readOnly = true)
    public List<Dtos.ScheduleEventResponse> listEvents(Long classId) {
        if (!classes.existsById(classId)) {
            throw notFound("Class not found: " + classId);
        }
        return events.findByAcademicClass_IdOrderByStartsAtAsc(classId).stream()
                .map(this::toEventResponse)
                .toList();
    }

    public Dtos.ScheduleEventResponse createEvent(
            Long classId,
            Dtos.ScheduleEventRequest request) {
        AcademicClass academicClass = classes.findById(classId)
                .orElseThrow(() -> notFound("Class not found: " + classId));
        validateInterval(request);
        ensureNoOverlap(classId, null, request);
        ScheduleEvent event = events.save(new ScheduleEvent(
                academicClass,
                request.title().trim(),
                request.type(),
                request.startsAt(),
                request.endsAt(),
                clean(request.room()),
                clean(request.description())
        ));
        auditService.record("SCHEDULE_EVENT_CREATED", "ScheduleEvent", event.getId(), Map.of(
                "classId", classId,
                "title", event.getTitle(),
                "type", event.getType().name(),
                "startsAt", event.getStartsAt(),
                "endsAt", event.getEndsAt()
        ));
        return toEventResponse(event);
    }

    public Dtos.ScheduleEventResponse updateEvent(
            Long classId,
            Long eventId,
            Dtos.ScheduleEventRequest request) {
        AcademicClass academicClass = classes.findById(classId)
                .orElseThrow(() -> notFound("Class not found: " + classId));
        ScheduleEvent event = events.findById(eventId)
                .orElseThrow(() -> notFound("Schedule event not found: " + eventId));
        if (!event.getAcademicClass().getId().equals(classId)) {
            throw notFound("Schedule event not found in this class: " + eventId);
        }
        validateInterval(request);
        ensureNoOverlap(classId, eventId, request);
        event.reschedule(
                request.title().trim(),
                request.type(),
                request.startsAt(),
                request.endsAt(),
                clean(request.room()),
                clean(request.description())
        );
        auditService.record("SCHEDULE_EVENT_UPDATED", "ScheduleEvent", eventId, Map.of(
                "classId", classId,
                "title", event.getTitle(),
                "type", event.getType().name(),
                "startsAt", event.getStartsAt(),
                "endsAt", event.getEndsAt()
        ));
        return toEventResponse(event);
    }

    public void deleteEvent(Long classId, Long eventId) {
        ScheduleEvent event = events.findById(eventId)
                .orElseThrow(() -> notFound("Schedule event not found: " + eventId));
        if (!event.getAcademicClass().getId().equals(classId)) {
            throw notFound("Schedule event not found in this class: " + eventId);
        }
        String title = event.getTitle();
        events.delete(event);
        auditService.record("SCHEDULE_EVENT_DELETED", "ScheduleEvent", eventId, Map.of(
                "classId", classId,
                "title", title
        ));
    }

    public Dtos.AssignmentScheduleResponse updateDeadline(
            Long assignmentId,
            Dtos.AssignmentDeadlineRequest request) {
        Assignment assignment = assignments.findById(assignmentId)
                .orElseThrow(() -> notFound("Assignment not found: " + assignmentId));
        if (assignment.getAcademicClass() == null) {
            throw badRequest("Assign the assignment to a class before setting its deadline.");
        }
        assignment.updateDeadline(
                request.dueAt(),
                request.latePenaltyPerDay(),
                request.allowLate()
        );
        auditService.record("ASSIGNMENT_DEADLINE_UPDATED", "Assignment", assignmentId, Map.of(
                "classId", String.valueOf(assignment.getAcademicClass().getId()),
                "dueAt", request.dueAt(),
                "latePenaltyPerDay", request.latePenaltyPerDay(),
                "allowLate", request.allowLate()
        ));
        return toAssignmentResponse(assignment);
    }

    private Dtos.ScheduleEventResponse toEventResponse(ScheduleEvent event) {
        AcademicClass academicClass = event.getAcademicClass();
        return new Dtos.ScheduleEventResponse(
                event.getId(),
                academicClass.getId(),
                academicClass.getClassCode(),
                academicClass.getCourse().getCode(),
                event.getTitle(),
                event.getType(),
                event.getStartsAt(),
                event.getEndsAt(),
                event.getRoom(),
                event.getDescription()
        );
    }

    private void validateInterval(Dtos.ScheduleEventRequest request) {
        if (!request.startsAt().isBefore(request.endsAt())) {
            throw badRequest("Event end time must be after its start time.");
        }
    }

    private void ensureNoOverlap(
            Long classId,
            Long excludedEventId,
            Dtos.ScheduleEventRequest request) {
        boolean overlaps = events.findByAcademicClass_IdOrderByStartsAtAsc(classId).stream()
                .anyMatch(existing ->
                        (excludedEventId == null || !Objects.equals(existing.getId(), excludedEventId))
                                && existing.getStartsAt().isBefore(request.endsAt())
                                && existing.getEndsAt().isAfter(request.startsAt())
                );
        if (overlaps) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Schedule event overlaps an existing event.");
        }
    }

    private Dtos.AssignmentScheduleResponse toAssignmentResponse(Assignment assignment) {
        return new Dtos.AssignmentScheduleResponse(
                assignment.getId(),
                assignment.getTitle(),
                assignment.getDescription(),
                assignment.getAcademicClass().getId(),
                assignment.getDueAt(),
                assignment.getLatePenaltyPerDay(),
                assignment.isAllowLate()
        );
    }

    private String clean(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private ResponseStatusException notFound(String message) {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, message);
    }

    private ResponseStatusException badRequest(String message) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
    }
}
