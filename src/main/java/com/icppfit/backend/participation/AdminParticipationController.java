package com.icppfit.backend.participation;

import com.icppfit.backend.common.ApiException;
import com.icppfit.backend.participation.ParticipationController.StatusRequest;
import com.icppfit.backend.program.ProgramRepository;
import com.icppfit.backend.user.User;
import com.icppfit.backend.user.UserRepository;
import jakarta.validation.Valid;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

/** 관리자가 프로그램별 학생 활동을 보고 상태를 바꾼다. 권한은 AuthConfig가 /api/admin/**에서 검사한다. */
@RestController
@RequestMapping("/api/admin")
public class AdminParticipationController {

    public record ActivityDto(Long id, String loginId, String nickname, String department, Integer grade,
                              ParticipationStatus status) {
        static ActivityDto of(Participation p, User u) {
            return u == null ? new ActivityDto(p.getId(), null, "알 수 없는 사용자", null, null, p.getStatus())
                    : new ActivityDto(p.getId(), u.getLoginId(), u.getNickname(), u.getDepartment(), u.getGrade(), p.getStatus());
        }
    }

    private final ParticipationRepository participations;
    private final ProgramRepository programs;
    private final UserRepository users;

    public AdminParticipationController(ParticipationRepository participations, ProgramRepository programs,
                                        UserRepository users) {
        this.participations = participations;
        this.programs = programs;
        this.users = users;
    }

    @GetMapping("/programs/{id}/participations")
    @Transactional(readOnly = true)
    public List<ActivityDto> list(@PathVariable Long id) {
        if (!programs.existsById(id)) throw ApiException.notFound("프로그램을 찾을 수 없어요.");
        List<Participation> found = participations.findByProgramIdOrderById(id);
        Map<Long, User> byId = users.findAllById(found.stream().map(Participation::getUserId).toList()).stream()
                .collect(Collectors.toMap(User::getId, Function.identity()));
        return found.stream().map(p -> ActivityDto.of(p, byId.get(p.getUserId()))).toList();
    }

    @PatchMapping("/participations/{id}")
    @Transactional
    public ActivityDto changeStatus(@PathVariable Long id, @Valid @RequestBody StatusRequest r) {
        Participation p = participations.findById(id)
                .orElseThrow(() -> ApiException.notFound("신청 기록을 찾을 수 없어요."));
        p.changeStatus(r.status());
        return ActivityDto.of(p, users.findById(p.getUserId()).orElse(null));
    }
}
