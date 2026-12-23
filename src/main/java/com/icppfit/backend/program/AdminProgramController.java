package com.icppfit.backend.program;

import com.icppfit.backend.common.ApiException;
import com.icppfit.backend.participation.ParticipationRepository;
import java.time.LocalDateTime;
import java.time.format.DateTimeParseException;
import java.util.Map;
import java.util.Objects;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/admin/programs")
public class AdminProgramController {

    private static final int MIN_SCORE = 5, MAX_SCORE = 20;

    public record SaveRequest(ExtractedNotice draft, String sourceText) {}

    private final NoticeExtractionService extraction;
    private final ProgramRepository repository;
    private final ParticipationRepository participations;

    public AdminProgramController(NoticeExtractionService extraction, ProgramRepository repository,
                                  ParticipationRepository participations) {
        this.extraction = extraction;
        this.repository = repository;
        this.participations = participations;
    }

    private static ResponseEntity<Map<String, String>> error(int status, String code, String message) {
        return ResponseEntity.status(status).body(Map.of("code", code, "message", message));
    }

    @PostMapping("/extract")
    public ResponseEntity<?> extract(@RequestBody String noticeText) {
        if (noticeText == null || noticeText.isBlank()) {
            return error(400, "EMPTY_NOTICE", "공지 내용을 입력해 주세요.");
        }
        try {
            return ResponseEntity.ok(extraction.extract(noticeText));
        } catch (RuntimeException e) {
            return error(502, "AI_FAILED", "자동 추출에 실패했어요. 직접 입력해 주세요.");
        }
    }

    @PostMapping
    @Transactional
    public ResponseEntity<?> save(@RequestBody SaveRequest req) {
        Program p = parse(req);
        checkScore(p.getScore());
        if (repository.existsByTitle(p.getTitle())) throw duplicate();
        repository.save(p);
        return ResponseEntity.status(201).body(Map.of("id", p.getId()));
    }

    @PutMapping("/{id}")
    @Transactional
    public Map<String, Long> update(@PathVariable Long id, @RequestBody SaveRequest req) {
        Program saved = find(id);
        Program edited = parse(req);   // 형식이 틀리면 기존 내용을 바꾸기 전에 끝난다
        // 범위를 정하기 전에 등록한 점수는 그대로 두면 다른 항목을 고칠 수 있다
        if (!Objects.equals(saved.getScore(), edited.getScore())) checkScore(edited.getScore());
        if (repository.existsByTitleAndIdNot(edited.getTitle(), id)) throw duplicate();
        saved.copyFrom(edited);
        return Map.of("id", id);
    }

    @DeleteMapping("/{id}")
    @Transactional
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable Long id) {
        Program p = find(id);
        if (participations.existsByProgramId(id)) {
            throw new ApiException(409, "IN_USE", "신청 예정이거나 이수한 학생이 있어 삭제할 수 없어요.");
        }
        repository.delete(p);
    }

    private Program find(Long id) {
        return repository.findById(id).orElseThrow(() -> ApiException.notFound("프로그램을 찾을 수 없어요."));
    }

    /** null은 점수 미정이다. */
    private static void checkScore(Integer score) {
        if (score != null && (score < MIN_SCORE || score > MAX_SCORE)) {
            throw new ApiException(400, "BAD_SCORE", "점수는 %d~%d점으로 입력해 주세요.".formatted(MIN_SCORE, MAX_SCORE));
        }
    }

    private static ApiException duplicate() { return new ApiException(409, "DUPLICATE", "이미 등록되어 있어요."); }

    private static Program parse(SaveRequest req) {
        ExtractedNotice d = req.draft();
        if (d == null || d.title() == null || d.title().isBlank()) {
            throw new ApiException(400, "NO_TITLE", "제목이 필요해요.");
        }
        try {
            ScheduleType type = d.scheduleType() == null
                    ? ScheduleType.UNKNOWN : ScheduleType.valueOf(d.scheduleType());
            LocalDateTime deadline = d.applyDeadline() == null ? null : LocalDateTime.parse(d.applyDeadline());
            String tags = d.tags() == null ? "" : String.join(",", d.tags());

            Program p = new Program(d.title(), d.organizer(), d.place(), d.score(),
                    deadline, type, tags, req.sourceText())
                    .officialAttendance(Boolean.TRUE.equals(d.officialAttendance()));

            if (d.sessions() != null) {
                for (ExtractedNotice.SessionIn s : d.sessions()) {
                    if (s.startAt() == null) continue;
                    LocalDateTime start = LocalDateTime.parse(s.startAt());
                    LocalDateTime end = s.endAt() == null ? null : LocalDateTime.parse(s.endAt());
                    if (end != null && end.isBefore(start)) {
                        throw new ApiException(400, "BAD_TIME", "종료 시각이 시작보다 빨라요. 시간을 확인해 주세요.");
                    }
                    p.session(start, end);
                }
            }
            if (d.targets() != null) {
                for (ExtractedNotice.TargetIn t : d.targets()) p.target(t.department(), t.grade());
            }
            return p;
        } catch (DateTimeParseException | IllegalArgumentException e) {
            throw new ApiException(400, "BAD_FORMAT", "날짜나 일정 유형 형식이 올바르지 않아요.");
        }
    }
}
