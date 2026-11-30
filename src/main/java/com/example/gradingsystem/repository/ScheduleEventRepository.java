package com.example.gradingsystem.repository;

import com.example.gradingsystem.model.ScheduleEvent;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface ScheduleEventRepository extends JpaRepository<ScheduleEvent, Long> {
    List<ScheduleEvent> findByAcademicClass_IdOrderByStartsAtAsc(Long classId);
    boolean existsByAcademicClass_IdAndTitleIgnoreCase(Long classId, String title);
}
