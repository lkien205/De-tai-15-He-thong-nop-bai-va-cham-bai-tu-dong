package com.example.gradingsystem.config;

import com.example.gradingsystem.model.AcademicClass;
import com.example.gradingsystem.model.Assignment;
import com.example.gradingsystem.model.ScheduleEvent;
import com.example.gradingsystem.model.ScheduleEventType;
import com.example.gradingsystem.repository.AcademicClassRepository;
import com.example.gradingsystem.repository.AssignmentRepository;
import com.example.gradingsystem.repository.CourseRepository;
import com.example.gradingsystem.repository.ScheduleEventRepository;
import com.example.gradingsystem.service.AuditService;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;

@Component
@Profile("api")
@Order(4)
public class ScheduleDataInitializer implements CommandLineRunner {
    private final AcademicClassRepository classes;
    private final CourseRepository courses;
    private final AssignmentRepository assignments;
    private final ScheduleEventRepository events;
    private final AuditService auditService;

    public ScheduleDataInitializer(AcademicClassRepository classes,
                                   CourseRepository courses,
                                   AssignmentRepository assignments,
                                   ScheduleEventRepository events,
                                   AuditService auditService) {
        this.classes = classes;
        this.courses = courses;
        this.assignments = assignments;
        this.events = events;
        this.auditService = auditService;
    }

    @Override
    @Transactional
    public void run(String... args) {
        Instant sampleDeadline = Instant.now().plus(7, ChronoUnit.DAYS);
        courses.findByCodeIgnoreCase("CT101")
                .flatMap(course -> classes.findByCourse_IdAndClassCodeIgnoreCase(course.getId(), "CT101-01"))
                .ifPresent(academicClass -> {
                    for (Assignment assignment : assignments.findByAcademicClass_IdOrderByTitle(
                            academicClass.getId())) {
                        if (assignment.getDueAt() == null) {
                            assignment.updateDeadline(sampleDeadline, 2, true);
                            assignments.save(assignment);
                            auditService.recordSystem("DEMO_ASSIGNMENT_DEADLINE_SET", "Assignment",
                                    assignment.getId(), Map.of(
                                            "dueAt", sampleDeadline,
                                            "latePenaltyPerDay", 2,
                                            "allowLate", true
                                    ));
                        }
                    }
                });

        List<SampleEvent> sampleEvents = List.of(
                new SampleEvent("CT101", "CT101-01", "Buoi hoc mau", ScheduleEventType.CLASS,
                        2, 120, "Phong A101", "Lich hoc mau duoc tao khi khoi dong he thong."),
                new SampleEvent("CT101", "CT101-01", "Kiem tra mau", ScheduleEventType.EXAM,
                        9, 90, "Phong B204", "Lich kiem tra mau."),
                new SampleEvent("CT101", "CT101-01", "Thuc hanh SQL", ScheduleEventType.CLASS,
                        4, 120, "Phong may C202", "Thuc hanh truy van va thiet ke bang."),
                new SampleEvent("CT101", "CT101-01", "Workshop thiet ke REST API", ScheduleEventType.OTHER,
                        6, 90, "Phong A102", "Bai tap thiet ke endpoint va ma trang thai."),
                new SampleEvent("CT101", "CT101-01", "Thi giua ky CT101", ScheduleEventType.EXAM,
                        12, 120, "Phong B204", "Bai kiem tra giua ky cua lop CT101."),
                new SampleEvent("CT102", "CT102-01", "Thuc hanh Java", ScheduleEventType.CLASS,
                        3, 120, "Phong lab J1", "Thuc hanh lop va interface trong Java."),
                new SampleEvent("CT103", "CT103-01", "Thiet ke co so du lieu", ScheduleEventType.CLASS,
                        5, 120, "Phong lab D1", "Thiet ke mo hinh quan he va khoa ngoai."),
                new SampleEvent("CT104", "CT104-01", "Thuc hanh mang", ScheduleEventType.CLASS,
                        7, 120, "Phong lab N1", "Thuc hanh dia chi IP va subnet."),
                new SampleEvent("CT105", "CT105-01", "Bao ve mo hinh he thong", ScheduleEventType.EXAM,
                        14, 90, "Phong A203", "Trinh bay va phan bien mo hinh phan tich.")
        );

        for (SampleEvent sample : sampleEvents) {
            AcademicClass academicClass = courses.findByCodeIgnoreCase(sample.courseCode())
                    .flatMap(course -> classes.findByCourse_IdAndClassCodeIgnoreCase(
                            course.getId(), sample.classCode()
                    ))
                    .orElse(null);
            if (academicClass == null
                    || events.existsByAcademicClass_IdAndTitleIgnoreCase(academicClass.getId(), sample.title())) {
                continue;
            }

            Instant startsAt = Instant.now().plus(sample.offsetDays(), ChronoUnit.DAYS)
                    .truncatedTo(ChronoUnit.HOURS);
            ScheduleEvent event = events.save(new ScheduleEvent(
                    academicClass,
                    sample.title(),
                    sample.type(),
                    startsAt,
                    startsAt.plus(sample.durationMinutes(), ChronoUnit.MINUTES),
                    sample.room(),
                    sample.description()
            ));
            auditService.recordSystem("DEMO_SCHEDULE_CREATED", "ScheduleEvent", event.getId(), Map.of(
                    "classId", academicClass.getId(),
                    "title", event.getTitle(),
                    "type", event.getType().name()
            ));
        }
    }

    private record SampleEvent(
            String courseCode,
            String classCode,
            String title,
            ScheduleEventType type,
            int offsetDays,
            int durationMinutes,
            String room,
            String description
    ) {}
}
