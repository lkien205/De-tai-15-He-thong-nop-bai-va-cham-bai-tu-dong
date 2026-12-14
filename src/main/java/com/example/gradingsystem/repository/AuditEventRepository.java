package com.example.gradingsystem.repository;

import com.example.gradingsystem.model.AuditEvent;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface AuditEventRepository extends JpaRepository<AuditEvent, Long> {
    Page<AuditEvent> findAllByOrderByOccurredAtDesc(Pageable pageable);

    @Query("""
            select event from AuditEvent event
            where (:actor is null or lower(event.actor) like lower(concat('%', :actor, '%')))
              and (:action is null or lower(event.action) like lower(concat('%', :action, '%')))
            order by event.occurredAt desc
            """)
    Page<AuditEvent> searchRecent(
            @Param("actor") String actor,
            @Param("action") String action,
            Pageable pageable
    );
}
