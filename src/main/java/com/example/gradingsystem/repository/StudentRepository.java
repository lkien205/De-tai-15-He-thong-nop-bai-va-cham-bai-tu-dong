package com.example.gradingsystem.repository;

import com.example.gradingsystem.model.Student;
import org.springframework.data.jpa.repository.JpaRepository;

public interface StudentRepository extends JpaRepository<Student, Long> {
    boolean existsByName(String name);
}
