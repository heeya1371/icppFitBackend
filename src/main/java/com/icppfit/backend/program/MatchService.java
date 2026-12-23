package com.icppfit.backend.program;

import com.icppfit.backend.common.ApiException;
import com.icppfit.backend.participation.Participation;
import com.icppfit.backend.participation.ParticipationRepository;
import com.icppfit.backend.participation.ParticipationStatus;
import com.icppfit.backend.program.EligibilityService.BusyBlock;
import com.icppfit.backend.program.EligibilityService.Reason;
import com.icppfit.backend.program.EligibilityService.Status;
import com.icppfit.backend.program.EligibilityService.Verdict;
import com.icppfit.backend.program.ProgramController.ProgramDto;
import com.icppfit.backend.timetable.BusyTimeRepository;
import com.icppfit.backend.user.User;
import com.icppfit.backend.user.UserRepository;
import java.time.LocalDateTime;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 로그인한 학생의 프로필·시간표·신청 예정을 기준으로 한 판정. */
@Service
public class MatchService {

    /** participationId와 participationStatus는 신청 예정·이수 기록이 없으면 null. */
    public record MatchDto(ProgramDto program, Status status, List<Reason> reasons,
                           Long participationId, ParticipationStatus participationStatus) {}

    private final ProgramRepository programs;
    private final UserRepository users;
    private final BusyTimeRepository busyTimes;
    private final ParticipationRepository participations;
    private final EligibilityService eligibility;

    public MatchService(ProgramRepository programs, UserRepository users, BusyTimeRepository busyTimes,
                           ParticipationRepository participations, EligibilityService eligibility) {
        this.programs = programs;
        this.users = users;
        this.busyTimes = busyTimes;
        this.participations = participations;
        this.eligibility = eligibility;
    }

    @Transactional(readOnly = true)
    public List<MatchDto> matches(Long userId) {
        return judgeAll(userId, programs.findAll());
    }

    @Transactional(readOnly = true)
    public MatchDto detail(Long userId, Long id) {
        Program program = programs.findById(id)
                .orElseThrow(() -> ApiException.notFound("프로그램을 찾을 수 없어요."));
        return judgeAll(userId, List.of(program)).getFirst();
    }

    private List<MatchDto> judgeAll(Long userId, List<Program> targets) {
        User user = users.findById(userId).orElseThrow(ApiException::unauthorized);
        List<BusyBlock> busy = busyTimes.findByUserId(userId).stream()
                .map(b -> new BusyBlock(b.getDayOfWeek(), b.getStartTime(), b.getEndTime(),
                        b.getValidFrom(), b.getValidTo(), b.getTitle(), b.getType())).toList();
        List<Participation> mine = participations.findByUserId(userId);
        List<Program> planned = mine.stream().filter(m -> m.getStatus() == ParticipationStatus.PLANNED)
                .map(Participation::getProgram).toList();
        LocalDateTime now = LocalDateTime.now();

        return targets.stream().map(p -> {
            Verdict v = eligibility.judge(p, user.getDepartment(), user.getGrade(), busy, planned, now);
            Participation own = mine.stream().filter(m -> m.getProgram().getId().equals(p.getId()))
                    .findFirst().orElse(null);
            return new MatchDto(ProgramDto.of(p), v.status(), v.reasons(),
                    own == null ? null : own.getId(), own == null ? null : own.getStatus());
        }).toList();
    }
}
