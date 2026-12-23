package com.icppfit.backend.planner;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTimeout;

import com.icppfit.backend.planner.CombinationService.*;
import com.icppfit.backend.program.ProgramController.*;
import com.icppfit.backend.program.ScheduleType;
import java.time.*;
import java.util.*;
import java.util.stream.LongStream;
import org.junit.jupiter.api.Test;

class CombinationServiceTest {

    private static final LocalDate MON = LocalDate.of(2026, 10, 5);
    private final CombinationService service = new CombinationService();

    private static ProgramDto p(long id, Integer score, LocalDate day, int from, int to) {
        List<SessionDto> s = day == null ? List.of() : List.of(new SessionDto(day.atTime(from, 0), day.atTime(to, 0)));
        return new ProgramDto(id, "P" + id, null, null, score, null, ScheduleType.FIXED, "", false, s, List.of(), false);
    }

    private List<Combination> build(int target, Set<DayOfWeek> days, LocalDate until, ProgramDto... ps) {
        return service.build(List.of(ps), target, days, until).combinations();
    }

    @Test
    void skipsOverlapAndPrefersExactScore() {
        List<Combination> r = build(3, Set.of(), null, p(1, 2, MON, 10, 12), p(2, 1, MON, 11, 13),
                p(3, 1, MON, 12, 13), p(4, 4, null, 0, 0), p(5, null, null, 0, 0));
        // 1+2는 겹침, 1+3은 맞닿기만 함, 4+x는 군더더기
        assertEquals(List.of(new Combination(List.of(1L, 3L), 3), new Combination(List.of(4L), 4)), r);
    }

    @Test
    void appliesExcludedDaysAndUntil() {
        ProgramDto mon = p(1, 3, MON, 10, 12), nextTue = p(2, 3, MON.plusDays(8), 10, 12), always = p(3, 3, null, 0, 0);
        assertEquals(List.of(List.of(2L), List.of(3L)), ids(build(3, Set.of(DayOfWeek.MONDAY), null, mon, nextTue, always)));
        assertEquals(List.of(List.of(1L), List.of(3L)), ids(build(3, Set.of(), MON, mon, nextTue, always)));
    }

    @Test
    void reportsBestScoreWhenImpossible() {
        Result r = service.build(List.of(p(1, 2, MON, 10, 12), p(2, 1, MON, 11, 13)), 5, Set.of(), null);
        assertEquals(List.of(), r.combinations());
        assertEquals(2, r.bestScore());
        assertEquals(List.of(), build(0, Set.of(), null, p(1, 2, null, 0, 0)));
    }

    @Test
    void staysFastWithManyPrograms() {
        List<ProgramDto> many = LongStream.range(0, 60).mapToObj(i -> p(i, 1, null, 0, 0)).toList();
        assertTimeout(Duration.ofSeconds(5), () -> assertEquals(3, service.build(many, 6, Set.of(), null).combinations().size()));
    }

    private static List<List<Long>> ids(List<Combination> c) { return c.stream().map(Combination::programIds).toList(); }
}
