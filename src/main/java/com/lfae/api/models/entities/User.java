package com.lfae.api.models.entities;

import jakarta.persistence.*;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "users")
public class User {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id", nullable = false, updatable = false)
    private UUID Id;

    @Column(name = "email",  length = 254, nullable = false)
    private String email;

    @Column(name="google_subject", length = 255)
    private String googleSubject;

    @Column(name = "display_name", length = 100, nullable = false)
    private String displayName;

    @Column(name = "role", length = 20, nullable = false)
    private Role role;

    @Column(name = "active", nullable = false)
    private boolean active = true;

    @Column(name = "created_by")
    private Instant lastLoginAt;
}
