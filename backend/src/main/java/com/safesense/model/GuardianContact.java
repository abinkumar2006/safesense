package com.safesense.model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;

/** A trusted contact in a user's Guardian Circle. If the email matches a registered user they are linked. */
@Entity
@Table(name = "guardian_contact", indexes = {
        @Index(name = "idx_guardian_owner", columnList = "owner_id"),
        @Index(name = "idx_guardian_email", columnList = "email")
})
@Getter
@Setter
@NoArgsConstructor
public class GuardianContact {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "owner_id", nullable = false)
    private User owner;

    @Column(nullable = false, length = 120)
    private String name;

    @Column(length = 30)
    private String phone;

    @Column(name = "email", length = 160)
    private String email;

    @Column(length = 60)
    private String relationship;

    /** Registered SAFE SENSE account of this guardian, if any (receives in-app alerts). */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "linked_user_id")
    private User linkedUser;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt = Instant.now();
}
