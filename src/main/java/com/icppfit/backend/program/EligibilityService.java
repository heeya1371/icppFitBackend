package com.icppfit.backend.program;

import com.icppfit.backend.timetable.BusyType;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.TextStyle;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.springframework.stereotype.Service;

/** 참여 가능 판정. LLM은 관여하지 않는다. */
@Service
public class EligibilityService {

    /** OFFICIAL_ATTENDANCE: 수업과 겹치지만 공인출석을 인정받으면 참여할 수 있다. */
    public enum Status { AVAILABLE, OFFICIAL_ATTENDANCE, CHECK, UNAVAILABLE }
    public enum ReasonCode {
        DEADLINE_PASSED, TARGET_MISMATCH, TIME_CONFLICT, PLANNED_CONFLICT, TARGET_UNKNOWN, SCHEDULE_UNKNOWN,
        OFFICIAL_ATTENDANCE
    }

    /** type이 null이면 수업인지 알 수 없으므로 공인출석을 적용하지 않는다. */
    public record BusyBlock(DayOfWeek dayOfWeek, LocalTime startTime, LocalTime endTime,
                            LocalDate validFrom, LocalDate validTo, String title, BusyType type) {}
    public record Reason(ReasonCode code, String message) {}
    public record Verdict(Status status, List<Reason> reasons) {}

    /** planned: 이미 신청 예정인 프로그램. 판정 대상 자신이 들어 있으면 건너뛴다. */
    public Verdict judge(Program p, String department, Integer grade,
                         List<BusyBlock> busy, List<Program> planned, LocalDateTime now) {
        List<Reason> unavailable = new ArrayList<>();
        List<Reason> check = new ArrayList<>();
        List<Reason> official = new ArrayList<>();

        // 1) 신청 마감
        if (p.getApplyDeadline() != null && p.getApplyDeadline().isBefore(now)) {
            unavailable.add(new Reason(ReasonCode.DEADLINE_PASSED, "신청 마감이 지났어요."));
        }

        // 2) 대상 (학과·학년)
        if (p.getTargets().isEmpty()) {
            check.add(new Reason(ReasonCode.TARGET_UNKNOWN, "대상 정보가 없어요. 공지를 확인해 주세요."));
        } else {
            boolean match = p.getTargets().stream().anyMatch(t ->
                    (t.getDepartment() == null || t.getDepartment().equals(department))
                            && (t.getGrade() == null || t.getGrade().equals(grade)));
            if (!match) {
                unavailable.add(new Reason(ReasonCode.TARGET_MISMATCH, "대상이 아니에요. (" + describeTargets(p) + ")"));
            }
        }

        // 3) 일정 겹침 (상시 운영은 검사하지 않음)
        if (p.getScheduleType() == ScheduleType.UNKNOWN) {
            check.add(new Reason(ReasonCode.SCHEDULE_UNKNOWN, "일시가 아직 정해지지 않았어요."));
        } else if (p.getScheduleType() == ScheduleType.FIXED) {
            if (p.getSessions().isEmpty()) {
                check.add(new Reason(ReasonCode.SCHEDULE_UNKNOWN, "일정 정보가 없어요."));
            }
            for (ProgramSession s : p.getSessions()) {
                if (s.getStartAt() == null || s.getEndAt() == null
                        || !s.getStartAt().toLocalDate().equals(s.getEndAt().toLocalDate())) {
                    check.add(new Reason(ReasonCode.SCHEDULE_UNKNOWN, "종료 시각이나 날짜가 불분명한 회차가 있어요."));
                    continue;
                }
                BusyBlock hit = findOverlap(s, busy, p.isOfficialAttendance());
                if (hit != null) {
                    boolean excused = excused(hit, p.isOfficialAttendance());
                    String message = String.format(excused
                                    ? "수업 '%s'와 겹치지만 공인출석이 가능해요. (%s %s~%s)" : "일정 '%s'와 겹쳐요. (%s %s~%s)",
                            hit.title() == null ? "" : hit.title(),
                            hit.dayOfWeek().getDisplayName(TextStyle.SHORT, Locale.KOREAN),
                            hit.startTime(), hit.endTime());
                    if (excused) official.add(new Reason(ReasonCode.OFFICIAL_ATTENDANCE, message));
                    else unavailable.add(new Reason(ReasonCode.TIME_CONFLICT, message));
                }
                for (Program other : planned) {
                    if (other == p || (p.getId() != null && p.getId().equals(other.getId()))) continue;
                    if (overlaps(s, other)) {
                        unavailable.add(new Reason(ReasonCode.PLANNED_CONFLICT,
                                "신청 예정인 '" + other.getTitle() + "'와 겹쳐요."));
                    }
                }
            }
        }

        Status status = !unavailable.isEmpty() ? Status.UNAVAILABLE
                : !check.isEmpty() ? Status.CHECK
                : !official.isEmpty() ? Status.OFFICIAL_ATTENDANCE : Status.AVAILABLE;
        List<Reason> reasons = new ArrayList<>(unavailable);
        reasons.addAll(check);
        reasons.addAll(official);
        return new Verdict(status, reasons);
    }

    private boolean overlaps(ProgramSession s, Program other) {
        if (other.getScheduleType() != ScheduleType.FIXED) return false;
        return other.getSessions().stream().anyMatch(o -> o.getStartAt() != null && o.getEndAt() != null
                && s.getStartAt().isBefore(o.getEndAt()) && s.getEndAt().isAfter(o.getStartAt()));
    }

    private static boolean excused(BusyBlock b, boolean officialAttendance) {
        return officialAttendance && b.type() == BusyType.CLASS;
    }

    /** 공인출석으로 해결되지 않는 겹침을 먼저 돌려준다. */
    private BusyBlock findOverlap(ProgramSession s, List<BusyBlock> busy, boolean officialAttendance) {
        if (busy == null) return null;
        BusyBlock excusedHit = null;
        LocalDate date = s.getStartAt().toLocalDate();
        LocalTime start = s.getStartAt().toLocalTime();
        LocalTime end = s.getEndAt().toLocalTime();
        for (BusyBlock b : busy) {
            if (b.dayOfWeek() != date.getDayOfWeek()) continue;
            if (b.validFrom() != null && date.isBefore(b.validFrom())) continue;
            if (b.validTo() != null && date.isAfter(b.validTo())) continue;
            // 끝나는 시각과 시작 시각이 같으면 겹치지 않는 것으로 본다
            if (start.isBefore(b.endTime()) && end.isAfter(b.startTime())) {
                if (!excused(b, officialAttendance)) return b;
                if (excusedHit == null) excusedHit = b;
            }
        }
        return excusedHit;
    }

    private String describeTargets(Program p) {
        return p.getTargets().stream()
                .map(t -> (t.getDepartment() == null ? "전체 학과" : t.getDepartment())
                        + (t.getGrade() == null ? "" : " " + t.getGrade() + "학년"))
                .distinct().reduce((a, b) -> a + ", " + b).orElse("");
    }
}
