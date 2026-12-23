package com.icppfit.backend.program;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.icppfit.backend.program.EligibilityService.*;
import com.icppfit.backend.timetable.BusyType;
import java.time.*;
import java.util.List;
import org.junit.jupiter.api.Test;

class EligibilityServiceTest {

    private static final LocalDateTime NOW = LocalDateTime.of(2026, 10, 1, 9, 0);
    private static final LocalDate MONDAY = LocalDate.of(2026, 10, 5);
    private final EligibilityService service = new EligibilityService();

    private static Program program(ScheduleType type) {
        return new Program("특강", null, null, 2, NOW.plusDays(2), type, "", "");
    }

    private static Program fixed(int from, int to) {
        return program(ScheduleType.FIXED).session(MONDAY.atTime(from, 0), MONDAY.atTime(to, 0)).target(null, null);
    }

    private static BusyBlock busy(int from, int to, LocalDate validFrom, LocalDate validTo) {
        return busy(from, to, validFrom, validTo, BusyType.CLASS);
    }

    private static BusyBlock busy(int from, int to, LocalDate validFrom, LocalDate validTo, BusyType type) {
        return new BusyBlock(DayOfWeek.MONDAY, LocalTime.of(from, 0), LocalTime.of(to, 0), validFrom, validTo, "수업", type);
    }

    private void check(Status status, List<ReasonCode> codes, Program p, List<BusyBlock> busy, List<Program> planned) {
        Verdict v = service.judge(p, "컴퓨터공학과", 1, busy, planned, NOW);
        assertEquals(codes, v.reasons().stream().map(Reason::code).toList());
        assertEquals(status, v.status());
    }

    @Test
    void timetableOverlap() {
        check(Status.UNAVAILABLE, List.of(ReasonCode.TIME_CONFLICT), fixed(14, 16), List.of(busy(15, 17, null, null)), List.of());
        check(Status.AVAILABLE, List.of(), fixed(14, 16), List.of(busy(16, 18, null, null)), List.of());
        check(Status.AVAILABLE, List.of(), fixed(14, 16), List.of(busy(15, 17, null, MONDAY.minusDays(1))), List.of());
        check(Status.UNAVAILABLE, List.of(ReasonCode.TIME_CONFLICT), fixed(14, 16), List.of(busy(15, 17, MONDAY, MONDAY)), List.of());
    }

    @Test
    void anyOverlappingSessionMakesItUnavailable() {
        Program p = fixed(10, 12).session(MONDAY.plusDays(7).atTime(15, 0), MONDAY.plusDays(7).atTime(16, 0));
        check(Status.UNAVAILABLE, List.of(ReasonCode.TIME_CONFLICT), p, List.of(busy(15, 17, null, null)), List.of());
    }

    @Test
    void plannedProgramOverlapIgnoresItself() {
        Program p = fixed(14, 16);
        check(Status.UNAVAILABLE, List.of(ReasonCode.PLANNED_CONFLICT), p, List.of(), List.of(fixed(15, 17)));
        check(Status.AVAILABLE, List.of(), p, List.of(), List.of(p, fixed(16, 18)));
    }

    @Test
    void officialAttendanceExcusesOnlyClasses() {
        BusyBlock lecture = busy(15, 17, null, null), work = busy(14, 15, null, null, BusyType.WORK);
        Program p = fixed(14, 16).officialAttendance(true);
        check(Status.OFFICIAL_ATTENDANCE, List.of(ReasonCode.OFFICIAL_ATTENDANCE), p, List.of(lecture), List.of());
        check(Status.AVAILABLE, List.of(), p, List.of(), List.of());
        // 알바나 종류를 모르는 일정은 공인출석으로 해결되지 않는다. 순서와 무관해야 한다
        check(Status.UNAVAILABLE, List.of(ReasonCode.TIME_CONFLICT), p, List.of(lecture, work), List.of());
        check(Status.UNAVAILABLE, List.of(ReasonCode.TIME_CONFLICT), p, List.of(work, lecture), List.of());
        check(Status.UNAVAILABLE, List.of(ReasonCode.TIME_CONFLICT), p, List.of(busy(15, 17, null, null, null)), List.of());
        check(Status.UNAVAILABLE, List.of(ReasonCode.PLANNED_CONFLICT, ReasonCode.OFFICIAL_ATTENDANCE), p,
                List.of(lecture), List.of(fixed(15, 17)));
        Program noTarget = program(ScheduleType.FIXED).session(MONDAY.atTime(14, 0), MONDAY.atTime(16, 0)).officialAttendance(true);
        check(Status.CHECK, List.of(ReasonCode.TARGET_UNKNOWN, ReasonCode.OFFICIAL_ATTENDANCE), noTarget, List.of(lecture), List.of());
    }

    @Test
    void targetsAndDeadline() {
        Program session = program(ScheduleType.ALWAYS);
        check(Status.CHECK, List.of(ReasonCode.TARGET_UNKNOWN), session, List.of(), List.of());
        check(Status.AVAILABLE, List.of(), program(ScheduleType.ALWAYS).target("컴퓨터공학과", null), List.of(), List.of());
        check(Status.UNAVAILABLE, List.of(ReasonCode.TARGET_MISMATCH), program(ScheduleType.ALWAYS).target("경영학과", 1), List.of(), List.of());
        check(Status.UNAVAILABLE, List.of(ReasonCode.TARGET_MISMATCH), program(ScheduleType.ALWAYS).target(null, 2), List.of(), List.of());
        Program late = new Program("마감", null, null, 1, NOW.minusMinutes(1), ScheduleType.ALWAYS, "", "").target(null, null);
        check(Status.UNAVAILABLE, List.of(ReasonCode.DEADLINE_PASSED), late, List.of(), List.of());
    }

    @Test
    void unknownScheduleNeedsCheck() {
        check(Status.CHECK, List.of(ReasonCode.SCHEDULE_UNKNOWN), program(ScheduleType.UNKNOWN).target(null, null), List.of(), List.of());
        Program noEnd = program(ScheduleType.FIXED).session(MONDAY.atTime(14, 0), null).target(null, null);
        check(Status.CHECK, List.of(ReasonCode.SCHEDULE_UNKNOWN), noEnd, List.of(), List.of());
    }
}
