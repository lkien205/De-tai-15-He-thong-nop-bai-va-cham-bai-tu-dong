package com.example.gradingsystem.repository;

import com.example.gradingsystem.model.Assignment;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;

public interface AssignmentRepository extends JpaRepository<Assignment, Long> {
    boolean existsByTitle(String title);
    Optional<Assignment> findByTitle(String title);
}
