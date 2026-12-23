package com.icppfit.backend.user;

import jakarta.persistence.*;
import java.time.LocalDateTime;

/** 로그인 토큰. 원문은 저장하지 않고 SHA-256 해시만 둔다. */
@Entity
public class AuthToken {
    @Id @Column(length = 64)
    private String tokenHash;
    @Column(nullable = false)
    private Long userId;
    @Column(nullable = false)
    private LocalDateTime expiresAt;

    protected AuthToken() {}

    AuthToken(String tokenHash, Long userId, LocalDateTime expiresAt) {
        this.tokenHash = tokenHash; this.userId = userId; this.expiresAt = expiresAt;
    }

    public Long getUserId() { return userId; }
    public LocalDateTime getExpiresAt() { return expiresAt; }
}
