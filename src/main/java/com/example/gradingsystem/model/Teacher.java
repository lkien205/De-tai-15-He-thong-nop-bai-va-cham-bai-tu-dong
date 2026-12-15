package com.example.gradingsystem.model;

import jakarta.persistence.*;

@Entity
@Table(name = "teachers", uniqueConstraints = @UniqueConstraint(columnNames = "email"))
public class Teacher {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String fullName;

    @Column(nullable = false, length = 254)
    private String email;

    protected Teacher() {}

    public Teacher(String fullName, String email) {
        this.fullName = fullName;
        this.email = email;
    }

    public Long getId() { return id; }
    public String getFullName() { return fullName; }
    public String getEmail() { return email; }

    public void updateProfile(String fullName, String email) {
        this.fullName = fullName;
        this.email = email;
    }
}
