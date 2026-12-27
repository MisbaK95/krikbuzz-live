package com.krikbuzz.entity;

import jakarta.persistence.*;

@Entity @Table(name = "users")
public class User {
    public enum Role { FAN, ADMIN }
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) public Long id;
    @Column(nullable = false, unique = true, length = 190) public String email;
    @Column(nullable = false, length = 60) public String name;
    @Column(nullable = false, length = 80) public String passwordHash;
    @Enumerated(EnumType.STRING) @Column(nullable = false, length = 10) public Role role = Role.FAN;
}
