package com.icppfit.backend.program;

import java.time.LocalDateTime;
import java.time.format.DateTimeParseException;
import java.util.Map;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/admin/programs")
public class AdminProgramController {

    public record SaveRequest(ExtractedNotice draft, String sourceText) {}

    private final NoticeExtractionService extraction;
    private final ProgramRepository repository;

    public AdminProgramController(NoticeExtractionService extraction, ProgramRepository repository) {
        this.extraction = extraction;
        this.repository = repository;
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
        ExtractedNotice d = req.draft();
        if (d == null || d.title() == null || d.title().isBlank()) {
            return error(400, "NO_TITLE", "제목이 필요해요.");
        }
        if (repository.existsByTitle(d.title())) {
            return error(409, "DUPLICATE", "이미 등록되어 있어요.");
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
                        return error(400, "BAD_TIME", "종료 시각이 시작보다 빨라요. 시간을 확인해 주세요.");
                    }
                    p.session(start, end);
                }
            }
            if (d.targets() != null) {
                for (ExtractedNotice.TargetIn t : d.targets()) p.target(t.department(), t.grade());
            }
            repository.save(p);
            return ResponseEntity.status(201).body(Map.of("id", p.getId()));
        } catch (DateTimeParseException | IllegalArgumentException e) {
            return error(400, "BAD_FORMAT", "날짜나 일정 유형 형식이 올바르지 않아요.");
        }
    }
}