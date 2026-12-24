package com.an.cob.ms.rail.entity;


import com.an.cob.ms.rail.dto.Role;
import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.apache.commons.lang3.StringUtils;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "user_credentials", indexes = {
        @Index(name = "idx_user_username", columnList = "username", unique = true),
        @Index(name = "idx_user_mobile", columnList = "mobile", unique = true),
        @Index(name = "idx_user_email", columnList = "email", unique = true),
        @Index(name = "idx_user_public_id", columnList = "public_id", unique = true)
})
@Getter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class UserCredential {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 160)
    private String email;

    @Column(length = 50)
    private String username;

    @Column(length = 10)
    private String mobile;

    @Column(name = "public_id", nullable = false, unique = true, updatable = false, length = 36)
    private String publicId;

    @Column(nullable = false, length = 255)
    private String passwordHash;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Role role;

    @Column(nullable = false)
    private boolean enabled;

    @Column(nullable = false)
    private int failedAttempts;

    @Column
    private Instant lockedUntil;

    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    @Column(nullable = false)
    private Instant updatedAt;

    @Column
    private Instant lastLoginAt;

    @Version
    private Long version;

    public static UserCredential newUser(String email, String passwordHash) {
        return newUser(null, email, null, passwordHash, Role.USER);
    }

    public static UserCredential newUser(String email, String passwordHash, Role role) {
        return newUser(null, email, null, passwordHash, role);
    }

    public static UserCredential newUser(String username, String email, String mobile, String passwordHash) {
        return newUser(username, email, mobile, passwordHash, Role.USER);
    }

    public static UserCredential newUser(String username, String email, String mobile, String passwordHash, Role role) {
        UserCredential user = new UserCredential();
        user.username = username;
        user.email = email;
        user.mobile = mobile;
        user.passwordHash = passwordHash;
        user.role = role;
        user.enabled = true;
        user.failedAttempts = 0;
        return user;
    }

    public void recordFailedAttempt(int maxAttempts, Instant lockedUntil) {
        this.failedAttempts++;
        if (this.failedAttempts >= maxAttempts) {
            this.lockedUntil = lockedUntil;
            this.failedAttempts = 0;
        }
    }

    public void clearFailures() {
        this.failedAttempts = 0;
        this.lockedUntil = null;
    }

    public void markLoginSuccess(Instant at) {
        this.lastLoginAt = at;
        clearFailures();
    }

    public boolean isLockedAt(Instant now) {
        return lockedUntil != null && lockedUntil.isAfter(now);
    }

    public void updateContactDetails(String email, String mobile){
        if(StringUtils.isNotBlank(email) && StringUtils.isNotBlank(mobile)){
            this.email = email;
            this.mobile = mobile;
        }
    }

    public void deactivated(){
        this.enabled = false;
    }

    @PrePersist
    void prePersist() {
        if (publicId == null) {
            publicId = UUID.randomUUID().toString();
        }
        if (createdAt == null) {
            createdAt = Instant.now();
        }
        if (updatedAt == null) {
            updatedAt = createdAt;
        }
    }

    @PreUpdate
    void preUpdate() {
        updatedAt = Instant.now();
    }

}