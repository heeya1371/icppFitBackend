package com.icppfit.backend.participation;

import com.icppfit.backend.common.ApiException;
import com.icppfit.backend.participation.ScoreService.ParticipationDto;
import com.icppfit.backend.participation.ScoreService.ScoreSummary;
import com.icppfit.backend.program.Program;
import com.icppfit.backend.program.ProgramRepository;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/participations")
public class ParticipationController {

    public record AddRequest(@NotNull(message = "프로그램을 선택해 주세요.") Long programId) {}
    public record StatusRequest(@NotNull(message = "상태를 선택해 주세요.") ParticipationStatus status) {}

    private final ParticipationRepository participations;
    private final ProgramRepository programs;
    private final ScoreService scores;

    public ParticipationController(ParticipationRepository participations, ProgramRepository programs,
                                   ScoreService scores) {
        this.participations = participations;
        this.programs = programs;
        this.scores = scores;
    }

    @GetMapping
    public ScoreSummary list(@RequestAttribute Long userId) {
        return scores.summary(userId);
    }

    @PostMapping
    @Transactional
    @ResponseStatus(HttpStatus.CREATED)
    public ParticipationDto add(@RequestAttribute Long userId, @Valid @RequestBody AddRequest r) {
        Program program = programs.findById(r.programId())
                .orElseThrow(() -> ApiException.notFound("프로그램을 찾을 수 없어요."));
        if (participations.existsByUserIdAndProgramId(userId, program.getId())) {
            throw new ApiException(409, "DUPLICATE", "이미 등록되어 있어요.");
        }
        return ParticipationDto.of(participations.save(new Participation(userId, program)));
    }

    @PatchMapping("/{id}")
    @Transactional
    public ParticipationDto changeStatus(@RequestAttribute Long userId, @PathVariable Long id,
                                         @Valid @RequestBody StatusRequest r) {
        Participation p = participations.findById(id)
                .orElseThrow(() -> ApiException.notFound("신청 기록을 찾을 수 없어요."));
        if (!p.getUserId().equals(userId)) throw ApiException.forbidden();
        p.changeStatus(r.status());
        return ParticipationDto.of(p);
    }
}
