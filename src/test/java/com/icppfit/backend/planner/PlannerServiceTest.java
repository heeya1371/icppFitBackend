package com.icppfit.backend.planner;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import com.icppfit.backend.participation.ScoreService;
import com.icppfit.backend.planner.PlannerAi.*;
import com.icppfit.backend.planner.PlannerService.*;
import com.icppfit.backend.program.EligibilityService.*;
import com.icppfit.backend.program.MatchService;
import com.icppfit.backend.program.MatchService.MatchDto;
import com.icppfit.backend.program.ProgramController.ProgramDto;
import com.icppfit.backend.program.ScheduleType;
import com.icppfit.backend.timetable.BusyTimeRepository;
import com.icppfit.backend.user.UserRepository;
import java.time.LocalDateTime;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.model.ToolContext;

/** AI가 틀린 답을 줘도 서버가 걸러내는지 확인한다. AI 호출은 가짜로 바꾼다. */
class PlannerServiceTest {

    private static final ToolContext CTX = new ToolContext(Map.of("userId", 7L));
    private final PlannerAi ai = mock(PlannerAi.class);
    private final MatchService matches = mock(MatchService.class);
    private final PlannerService service = new PlannerService(ai, matches, mock(ScoreService.class),
            mock(UserRepository.class), mock(BusyTimeRepository.class), new CombinationService(), 1);

    private static MatchDto match(long id, int score, Status status, int deadlineDay, ReasonCode... codes) {
        return new MatchDto(new ProgramDto(id, "P" + id, null, null, score, LocalDateTime.of(2030, 1, deadlineDay, 0, 0),
                ScheduleType.ALWAYS, "", false, List.of(), List.of(), false), status,
                Arrays.stream(codes).map(c -> new Reason(c, "사유")).toList(), null, null);
    }

    private void programs(MatchDto... list) { when(matches.matches(7L)).thenReturn(List.of(list)); }

    private void aiCallsToolsThenAnswers(int target, List<Long> ids, AiAnswer answer) {
        when(ai.ask(any(), any(), any())).thenAnswer(inv -> {
            PlannerTools t = inv.getArgument(1);
            t.searchPrograms(null, null, CTX);
            t.checkEligibility(ids, CTX);
            t.buildCombinations(ids, target, null, null, CTX);
            return answer;
        });
    }

    @Test
    void keepsReasonOfMatchingPlanAndDropsInventedOnes() {
        programs(match(1, 3, Status.AVAILABLE, 1), match(2, 3, Status.UNAVAILABLE, 1, ReasonCode.TIME_CONFLICT));
        aiCallsToolsThenAnswers(3, List.of(1L, 2L), new AiAnswer(List.of(new AiPlan(List.of(1L), 3, "좋아요"),
                new AiPlan(List.of(2L), 3, "불가인데 추천"), new AiPlan(List.of(99L), 3, "없는 ID")), "조합이에요.", "무시"));
        Recommendation r = service.recommend(7L, "3점");
        assertEquals(List.of(new Plan(List.of(1L), 3, "좋아요")), r.plans());
        assertEquals(List.of("프로그램 2건 검색", "1건 참여 가능", "조합 계산"), r.steps());
        assertNull(r.relaxSuggestion());
        assertFalse(r.aiFailed());
    }

    @Test
    void wrongTotalLosesAiReason() {
        programs(match(1, 3, Status.AVAILABLE, 1));
        aiCallsToolsThenAnswers(3, List.of(1L), new AiAnswer(List.of(new AiPlan(List.of(1L), 5, "5점!")), "m", null));
        Plan plan = service.recommend(7L, "3점").plans().getFirst();
        assertEquals(3, plan.totalScore());
        assertNotEquals("5점!", plan.reason());
    }

    @Test
    void explainsWhenNothingFits() {
        programs(match(1, 1, Status.AVAILABLE, 1), match(2, 3, Status.UNAVAILABLE, 1, ReasonCode.TIME_CONFLICT, ReasonCode.TIME_CONFLICT));
        aiCallsToolsThenAnswers(3, List.of(1L, 2L), new AiAnswer(List.of(), "없어요.", "목표를 1점으로 낮춰 보세요."));
        Recommendation r = service.recommend(7L, "3점");
        assertEquals(2, r.shortage());
        assertEquals(Map.of(ReasonCode.TIME_CONFLICT, 1L), r.excludedReasons());
        assertEquals("목표를 1점으로 낮춰 보세요.", r.relaxSuggestion());
    }

    @Test
    void retriesOnceThenFallsBackByDeadline() {
        programs(match(1, 1, Status.AVAILABLE, 9), match(2, 1, Status.AVAILABLE, 3), match(3, 1, Status.CHECK, 1));
        when(ai.ask(any(), any(), any())).thenThrow(new IllegalStateException("bad json"));
        Recommendation r = service.recommend(7L, "3점");
        verify(ai, times(2)).ask(any(), any(), any());
        assertTrue(r.aiFailed());
        assertEquals(List.of(2L, 1L), r.alternatives().stream().map(m -> m.program().id()).toList());
    }

    @Test
    void timeoutAfterCalculationStillReturnsPlans() {
        programs(match(1, 3, Status.AVAILABLE, 1));
        when(ai.ask(any(), any(), any())).thenAnswer(inv -> {
            inv.<PlannerTools>getArgument(1).buildCombinations(List.of(1L), 3, null, null, CTX);
            Thread.sleep(20_000);
            return null;
        });
        Recommendation r = service.recommend(7L, "3점");
        assertFalse(r.aiFailed());
        assertEquals(List.of(1L), r.plans().getFirst().programIds());
    }

    @Test
    void fallsBackOnTimeout() {
        programs(match(1, 1, Status.AVAILABLE, 9));
        when(ai.ask(any(), any(), any())).thenAnswer(inv -> { Thread.sleep(20_000); return null; });
        assertTrue(service.recommend(7L, "3점").aiFailed());
    }
}
