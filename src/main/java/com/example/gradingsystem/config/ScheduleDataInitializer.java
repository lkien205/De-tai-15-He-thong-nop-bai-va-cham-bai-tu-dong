package com.example.gradingsystem.config;

import com.example.gradingsystem.model.AcademicClass;
import com.example.gradingsystem.model.Assignment;
import com.example.gradingsystem.model.ScheduleEvent;
import com.example.gradingsystem.model.ScheduleEventType;
import com.example.gradingsystem.repository.AcademicClassRepository;
import com.example.gradingsystem.repository.AssignmentRepository;
import com.example.gradingsystem.repository.CourseRepository;
import com.example.gradingsystem.repository.ScheduleEventRepository;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.time.temporal.ChronoUnit;

@Component
@Profile("api")
@Order(3)
public class ScheduleDataInitializer implements CommandLineRunner {
    private final AcademicClassRepository classes;
    private final CourseRepository courses;
    private final AssignmentRepository assignments;
    private final ScheduleEventRepository events;

    public ScheduleDataInitializer(AcademicClassRepository classes,
                                   CourseRepository courses,
                                   AssignmentRepository assignments,
                                   ScheduleEventRepository events) {
        this.classes = classes;
        this.courses = courses;
        this.assignments = assignments;
        this.events = events;
    }

    @Override
    public void run(String... args) {
        AcademicClass academicClass = courses.findByCodeIgnoreCase("CT101")
                .flatMap(course -> classes.findByCourse_IdAndClassCodeIgnoreCase(course.getId(), "CT101-01"))
                .orElse(null);
        if (academicClass == null) {
            return;
        }

        Instant sampleDeadline = Instant.now().plus(7, ChronoUnit.DAYS);
        for (Assignment assignment : assignments.findByAcademicClass_IdOrderByTitle(academicClass.getId())) {
            if (assignment.getDueAt() == null) {
                assignment.updateDeadline(sampleDeadline, 2, true);
                assignments.save(assignment);
            }
        }

        if (!events.existsByAcademicClass_IdAndTitleIgnoreCase(academicClass.getId(), "Buoi hoc mau")) {
            Instant startsAt = Instant.now().plus(2, ChronoUnit.DAYS).truncatedTo(ChronoUnit.HOURS);
            events.save(new ScheduleEvent(
                    academicClass,
                    "Buoi hoc mau",
                    ScheduleEventType.CLASS,
                    startsAt,
                    startsAt.plus(2, ChronoUnit.HOURS),
                    "Phong A101",
                    "Lich hoc mau duoc tao khi khoi dong he thong."
            ));
        }
        if (!events.existsByAcademicClass_IdAndTitleIgnoreCase(academicClass.getId(), "Kiem tra mau")) {
            Instant startsAt = Instant.now().plus(9, ChronoUnit.DAYS).truncatedTo(ChronoUnit.HOURS);
            events.save(new ScheduleEvent(
                    academicClass,
                    "Kiem tra mau",
                    ScheduleEventType.EXAM,
                    startsAt,
                    startsAt.plus(90, ChronoUnit.MINUTES),
                    "Phong B204",
                    "Lich kiem tra mau."
            ));
        }
    }
}
