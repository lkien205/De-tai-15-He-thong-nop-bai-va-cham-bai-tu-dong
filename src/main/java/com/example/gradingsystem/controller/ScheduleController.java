package com.example.gradingsystem.controller;

import com.example.gradingsystem.dto.Dtos;
import com.example.gradingsystem.service.ScheduleService;
import jakarta.validation.Valid;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@Profile("api")
public class ScheduleController {
    private final ScheduleService schedules;

    public ScheduleController(ScheduleService schedules) {
        this.schedules = schedules;
    }

    @GetMapping("/classes/{classId}/schedule")
    public List<Dtos.ScheduleEventResponse> classSchedule(@PathVariable Long classId) {
        return schedules.listEvents(classId);
    }

    @PostMapping("/classes/{classId}/schedule")
    @ResponseStatus(HttpStatus.CREATED)
    public Dtos.ScheduleEventResponse createScheduleEvent(
            @PathVariable Long classId,
            @Valid @RequestBody Dtos.ScheduleEventRequest request) {
        return schedules.createEvent(classId, request);
    }

    @PutMapping("/classes/{classId}/schedule/{eventId}")
    public Dtos.ScheduleEventResponse updateScheduleEvent(
            @PathVariable Long classId,
            @PathVariable Long eventId,
            @Valid @RequestBody Dtos.ScheduleEventRequest request) {
        return schedules.updateEvent(classId, eventId, request);
    }

    @DeleteMapping("/classes/{classId}/schedule/{eventId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteScheduleEvent(@PathVariable Long classId, @PathVariable Long eventId) {
        schedules.deleteEvent(classId, eventId);
    }

    @PutMapping("/assignments/{assignmentId}/deadline")
    public Dtos.AssignmentScheduleResponse updateDeadline(
            @PathVariable Long assignmentId,
            @Valid @RequestBody Dtos.AssignmentDeadlineRequest request) {
        return schedules.updateDeadline(assignmentId, request);
    }
}
