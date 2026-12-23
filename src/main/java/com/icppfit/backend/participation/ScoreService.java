package com.icppfit.backend.participation;

import com.icppfit.backend.common.ApiException;
import com.icppfit.backend.program.Program;
import com.icppfit.backend.user.User;
import com.icppfit.backend.user.UserRepository;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ScoreService {

    public record ParticipationDto(Long id, Long programId, String title, Integer score, ParticipationStatus status,
                                   boolean example) {
        static ParticipationDto of(Participation p) {
            Program g = p.getProgram();
            return new ParticipationDto(p.getId(), g.getId(), g.getTitle(), g.getScore(), p.getStatus(), g.isExample());
        }
    }
    /** 점수는 학교 기록이 아니라 본인 기록 기준이다. */
    public record ScoreSummary(int targetScore, int completedScore, int plannedScore, int remainingScore,
                               List<ParticipationDto> items) {}

    private final ParticipationRepository participations;
    private final UserRepository users;

    public ScoreService(ParticipationRepository participations, UserRepository users) {
        this.participations = participations;
        this.users = users;
    }

    @Transactional(readOnly = true)
    public ScoreSummary summary(Long userId) {
        User user = users.findById(userId).orElseThrow(ApiException::unauthorized);
        List<Participation> mine = participations.findByUserId(userId);
        int completed = sum(mine, ParticipationStatus.COMPLETED);
        return new ScoreSummary(user.getTargetScore(), completed, sum(mine, ParticipationStatus.PLANNED),
                Math.max(0, user.getTargetScore() - completed),
                mine.stream().map(ParticipationDto::of).toList());
    }

    private static int sum(List<Participation> list, ParticipationStatus status) {
        return list.stream().filter(p -> p.getStatus() == status)
                .map(p -> p.getProgram().getScore()).filter(s -> s != null).mapToInt(Integer::intValue).sum();
    }
}
