package com.icppfit.backend.user;

import com.icppfit.backend.common.ApiException;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api")
public class UserController {

    public record SignupRequest(
            @NotNull(message = "아이디를 입력해 주세요.")
            @Pattern(regexp = "[A-Za-z0-9_]{4,20}", message = "아이디는 영문, 숫자, _ 4~20자로 입력해 주세요.")
            String loginId,
            @NotNull(message = "비밀번호를 입력해 주세요.")
            @Pattern(regexp = "[\\x21-\\x7E]{8,64}", message = "비밀번호는 영문, 숫자, 기호 8~64자로 입력해 주세요.")
            String password,
            @NotBlank(message = "닉네임을 입력해 주세요.")
            @Size(max = 20, message = "닉네임은 20자 이하로 입력해 주세요.")
            String nickname,
            @NotBlank(message = "학과를 선택해 주세요.")
            @Size(max = 100, message = "학과명을 확인해 주세요.")
            String department,
            @NotNull(message = "학년을 선택해 주세요.")
            @Min(value = 1, message = "학년을 확인해 주세요.") @Max(value = 4, message = "학년을 확인해 주세요.")
            Integer grade,
            @NotNull(message = "목표 점수를 입력해 주세요.")
            @PositiveOrZero(message = "목표 점수는 0 이상이어야 해요.")
            Integer targetScore,
            Boolean rankingOptIn) {}

    public record LoginRequest(@NotBlank(message = "아이디를 입력해 주세요.") String loginId,
                               @NotBlank(message = "비밀번호를 입력해 주세요.") String password) {}

    public record ProfileRequest(
            @NotBlank(message = "닉네임을 입력해 주세요.")
            @Size(max = 20, message = "닉네임은 20자 이하로 입력해 주세요.")
            String nickname,
            @NotBlank(message = "학과를 선택해 주세요.")
            @Size(max = 100, message = "학과명을 확인해 주세요.")
            String department,
            @NotNull(message = "학년을 선택해 주세요.")
            @Min(value = 1, message = "학년을 확인해 주세요.") @Max(value = 4, message = "학년을 확인해 주세요.")
            Integer grade,
            @NotNull(message = "목표 점수를 입력해 주세요.")
            @PositiveOrZero(message = "목표 점수는 0 이상이어야 해요.")
            Integer targetScore,
            @NotNull(message = "랭킹 참여 여부를 선택해 주세요.")
            Boolean rankingOptIn) {}

    public record ProfileDto(Long id, String loginId, String nickname, Role role, String department,
                             Integer grade, int targetScore, boolean rankingOptIn) {
        static ProfileDto of(User u) {
            return new ProfileDto(u.getId(), u.getLoginId(), u.getNickname(), u.getRole(), u.getDepartment(),
                    u.getGrade(), u.getTargetScore(), u.isRankingOptIn());
        }
    }

    private final UserRepository users;
    private final AuthService auth;

    public UserController(UserRepository users, AuthService auth) {
        this.users = users;
        this.auth = auth;
    }

    @PostMapping("/auth/signup")
    @ResponseStatus(HttpStatus.CREATED)
    public ProfileDto signup(@Valid @RequestBody SignupRequest r) {
        if (users.existsByLoginId(r.loginId())) {
            throw new ApiException(409, "DUPLICATE", "이미 사용 중인 아이디예요.");
        }
        User user = new User(r.loginId(), auth.hashPassword(r.password()), Role.STUDENT);
        user.updateProfile(r.nickname(), r.department(), r.grade(), r.targetScore(),
                Boolean.TRUE.equals(r.rankingOptIn()));
        return ProfileDto.of(users.save(user));
    }

    @PostMapping("/auth/login")
    public Map<String, String> login(@Valid @RequestBody LoginRequest r) {
        return Map.of("token", auth.login(r.loginId(), r.password()));
    }

    @GetMapping("/me")
    public ProfileDto me(@RequestAttribute Long userId) {
        return ProfileDto.of(users.findById(userId).orElseThrow(ApiException::unauthorized));
    }

    @PutMapping("/me")
    @Transactional
    public ProfileDto update(@RequestAttribute Long userId, @Valid @RequestBody ProfileRequest r) {
        User user = users.findById(userId).orElseThrow(ApiException::unauthorized);
        user.updateProfile(r.nickname(), r.department(), r.grade(), r.targetScore(), r.rankingOptIn());
        return ProfileDto.of(user);
    }
}
