package com.an.cob.ms.rail.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;

@Entity
@Table(name = "login_otps", indexes = {
        @Index(name = "idx_login_otp_mobile", columnList = "mobile"),
        @Index(name = "idx_login_otp_expires_at", columnList = "expires_at")
})
@Getter
@Setter
@AllArgsConstructor
@NoArgsConstructor
@Builder
public class LoginOtp {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 10)
    private String mobile;

    @Column(name = "otp_hash", nullable = false, length = 128)
    private String otpHash;

    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    @Column(nullable = false)
    private boolean consumed;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    public static LoginOtp issue(String mobile, String otpHash, Instant expiresAt) {
        return LoginOtp.builder()
                .mobile(mobile)
                .otpHash(otpHash)
                .expiresAt(expiresAt)
                .consumed(false)
                .build();
    }

    public boolean isUsableAt(Instant now) {
        return !consumed && expiresAt.isAfter(now);
    }

    public void consume() {
        this.consumed = true;
    }

    @PrePersist
    void prePersist() {
        if (createdAt == null) {
            createdAt = Instant.now();
        }
    }
}
