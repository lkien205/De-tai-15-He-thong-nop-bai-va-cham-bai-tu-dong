package com.example.gradingsystem.repository;

import com.example.gradingsystem.model.Assignment;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.List;
import java.util.Optional;
import java.time.Instant;

public interface AssignmentRepository extends JpaRepository<Assignment, Long> {
    boolean existsByTitle(String title);
    Optional<Assignment> findByTitle(String title);
    List<Assignment> findByAcademicClass_IdOrderByTitle(Long classId);

    @Query("""
            select assignment from Assignment assignment
            left join assignment.academicClass academicClass
            where (:search is null or lower(assignment.title) like lower(concat('%', :search, '%'))
                   or lower(assignment.description) like lower(concat('%', :search, '%')))
              and (:classId is null or academicClass.id = :classId)
            order by assignment.title asc
            """)
    List<Assignment> searchAssignments(@Param("search") String search, @Param("classId") Long classId);

    List<Assignment> findByDueAtBetweenOrderByDueAtAsc(Instant start, Instant end);
}
