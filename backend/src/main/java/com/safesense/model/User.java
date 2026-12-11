package com.safesense.model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;

/** Application user. Table is "app_user" because "user" is a reserved word in PostgreSQL. */
@Entity
@Table(name = "app_user", indexes = @Index(name = "idx_app_user_email", columnList = "email", unique = true))
@Getter
@Setter
@NoArgsConstructor
public class User {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 120)
    private String fullName;

    @Column(nullable = false, unique = true, length = 160)
    private String email;

    @Column(nullable = false, length = 100)
    private String passwordHash;

    @Column(length = 30)
    private String phone;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Role role;

    /** Secret phrase that triggers SOS when Voice Guardian hears it. */
    @Column(length = 60)
    private String safeWord;

    private boolean voiceGuardianEnabled;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt = Instant.now();

    public User(String fullName, String email, String passwordHash, String phone, Role role) {
        this.fullName = fullName;
        this.email = email;
        this.passwordHash = passwordHash;
        this.phone = phone;
        this.role = role;
    }

    public String getFirstName() {
        if (fullName == null || fullName.isBlank()) return "Someone";
        return fullName.trim().split("\\s+")[0];
    }
}
