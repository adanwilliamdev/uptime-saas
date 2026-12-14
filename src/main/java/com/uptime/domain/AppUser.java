package com.uptime.domain;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "users")
public class AppUser {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(nullable = false, unique = true, length = 255)
    private String email;

    @Column(name = "hashed_password", nullable = false)
    private String hashedPassword;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt = Instant.now();

    /** Endereço da página de status pública ({@code /status/{slug}}); null = página desativada. */
    @Column(name = "status_slug", length = 64)
    private String statusSlug;

    @Column(name = "status_title", length = 120)
    private String statusTitle;

    protected AppUser() {
    }

    public AppUser(String email, String hashedPassword) {
        this.email = email;
        this.hashedPassword = hashedPassword;
    }

    public UUID getId() { return id; }
    public String getEmail() { return email; }
    public String getHashedPassword() { return hashedPassword; }
    public Instant getCreatedAt() { return createdAt; }
    public String getStatusSlug() { return statusSlug; }
    public void setStatusSlug(String statusSlug) { this.statusSlug = statusSlug; }
    public String getStatusTitle() { return statusTitle; }
    public void setStatusTitle(String statusTitle) { this.statusTitle = statusTitle; }
}
