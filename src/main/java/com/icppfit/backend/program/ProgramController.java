package com.icppfit.backend.program;

import java.time.LocalDateTime;
import java.util.List;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class ProgramController {

    public record SessionDto(LocalDateTime startAt, LocalDateTime endAt) {}
    public record TargetDto(String department, Integer grade) {}
    public record ProgramDto(Long id, String title, String organizer, String place, Integer score,
                             LocalDateTime applyDeadline, ScheduleType scheduleType, String tags,
                             boolean officialAttendance,
                             List<SessionDto> sessions, List<TargetDto> targets, boolean example) {
        static ProgramDto of(Program p) {
            return new ProgramDto(
                p.getId(), p.getTitle(), p.getOrganizer(), p.getPlace(), p.getScore(),
                p.getApplyDeadline(), p.getScheduleType(), p.getTags(), p.isOfficialAttendance(),
                p.getSessions().stream().map(s -> new SessionDto(s.getStartAt(), s.getEndAt())).toList(),
                p.getTargets().stream().map(t -> new TargetDto(t.getDepartment(), t.getGrade())).toList(),
                p.isExample()
        );
        }
    }

    private final ProgramRepository repository;

    public ProgramController(ProgramRepository repository) { this.repository = repository; }

    @GetMapping("/api/programs")
    @Transactional(readOnly = true)
    public List<ProgramDto> list() {
        return repository.findAll().stream().map(ProgramDto::of).toList();
    }
}