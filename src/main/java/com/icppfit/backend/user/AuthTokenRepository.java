package com.icppfit.backend.user;

import java.time.LocalDateTime;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AuthTokenRepository extends JpaRepository<AuthToken, String> {
    void deleteByExpiresAtBefore(LocalDateTime time);
}
