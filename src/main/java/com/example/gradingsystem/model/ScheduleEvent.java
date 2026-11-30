package com.example.gradingsystem.model;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "schedule_events")
public class ScheduleEvent {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false, fetch = FetchType.LAZY)
    @JoinColumn(name = "class_id", nullable = false)
    private AcademicClass academicClass;

    @Column(nullable = false)
    private String title;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private ScheduleEventType type;

    @Column(nullable = false)
    private Instant startsAt;

    @Column(nullable = false)
    private Instant endsAt;

    private String room;

    @Column(columnDefinition = "TEXT")
    private String description;

    protected ScheduleEvent() {}

    public ScheduleEvent(AcademicClass academicClass,
                         String title,
                         ScheduleEventType type,
                         Instant startsAt,
                         Instant endsAt,
                         String room,
                         String description) {
        this.academicClass = academicClass;
        this.title = title;
        this.type = type;
        this.startsAt = startsAt;
        this.endsAt = endsAt;
        this.room = room;
        this.description = description;
    }

    public Long getId() { return id; }
    public AcademicClass getAcademicClass() { return academicClass; }
    public String getTitle() { return title; }
    public ScheduleEventType getType() { return type; }
    public Instant getStartsAt() { return startsAt; }
    public Instant getEndsAt() { return endsAt; }
    public String getRoom() { return room; }
    public String getDescription() { return description; }

    public void reschedule(String title,
                           ScheduleEventType type,
                           Instant startsAt,
                           Instant endsAt,
                           String room,
                           String description) {
        this.title = title;
        this.type = type;
        this.startsAt = startsAt;
        this.endsAt = endsAt;
        this.room = room;
        this.description = description;
    }
}
