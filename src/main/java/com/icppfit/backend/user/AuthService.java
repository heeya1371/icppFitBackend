package com.icppfit.backend.user;

import com.icppfit.backend.common.ApiException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.HexFormat;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuthService {

    private static final int TOKEN_DAYS = 7;

    private final UserRepository users;
    private final AuthTokenRepository tokens;
    private final BCryptPasswordEncoder encoder = new BCryptPasswordEncoder();
    private final SecureRandom random = new SecureRandom();

    public AuthService(UserRepository users, AuthTokenRepository tokens) {
        this.users = users;
        this.tokens = tokens;
    }

    public String hashPassword(String password) { return encoder.encode(password); }

    @Transactional
    public String login(String loginId, String password) {
        User user = users.findByLoginId(loginId)
                .filter(u -> encoder.matches(password, u.getPasswordHash()))
                .orElseThrow(() -> new ApiException(401, "LOGIN_FAILED", "아이디나 비밀번호가 맞지 않아요."));
        LocalDateTime now = LocalDateTime.now();
        tokens.deleteByExpiresAtBefore(now);

        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        tokens.save(new AuthToken(sha256(token), user.getId(), now.plusDays(TOKEN_DAYS)));
        return token;
    }

    /** Authorization 헤더로 사용자 ID를 찾는다. 유효하지 않으면 401. */
    public Long authenticate(String header) {
        if (header == null || !header.startsWith("Bearer ")) throw ApiException.unauthorized();
        return tokens.findById(sha256(header.substring(7).trim()))
                .filter(t -> t.getExpiresAt().isAfter(LocalDateTime.now()))
                .map(AuthToken::getUserId)
                .orElseThrow(ApiException::unauthorized);
    }

    /** authenticate와 같지만 ADMIN이 아니면 403. */
    public Long authenticateAdmin(String header) {
        Long userId = authenticate(header);
        User user = users.findById(userId).orElseThrow(ApiException::unauthorized);
        if (user.getRole() != Role.ADMIN) throw ApiException.forbidden();
        return userId;
    }

    private static String sha256(String value) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
