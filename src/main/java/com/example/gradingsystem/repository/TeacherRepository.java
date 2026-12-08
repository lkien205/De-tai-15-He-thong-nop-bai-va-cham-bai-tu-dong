package com.example.gradingsystem.repository;

import com.example.gradingsystem.model.Teacher;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;

public interface TeacherRepository extends JpaRepository<Teacher, Long> {
    boolean existsByEmailIgnoreCase(String email);
    Optional<Teacher> findByEmailIgnoreCase(String email);
}
