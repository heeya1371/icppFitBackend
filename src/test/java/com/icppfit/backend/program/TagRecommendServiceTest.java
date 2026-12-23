package com.icppfit.backend.program;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

import com.icppfit.backend.participation.ParticipationStatus;
import com.icppfit.backend.program.EligibilityService.Status;
import com.icppfit.backend.program.MatchService.MatchDto;
import com.icppfit.backend.program.ProgramController.ProgramDto;
import com.icppfit.backend.program.TagMatchAi.*;
import com.icppfit.backend.program.TagRecommendService.*;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.Test;

/** AI 호출은 가짜로 바꾸고, 연결 결과의 검증과 추천 순서를 확인한다. */
class TagRecommendServiceTest {

    private final MatchService matches = mock(MatchService.class);
    private final TagMatchAi ai = mock(TagMatchAi.class);
    private final TagRecommendService service = new TagRecommendService(matches, ai, 1);

    private static MatchDto match(long id, String tags, Status status, int day, Long participationId) {
        return new MatchDto(new ProgramDto(id, "P" + id, null, null, 1, LocalDateTime.of(2030, 1, day, 0, 0),
                ScheduleType.ALWAYS, tags, false, List.of(), List.of(), false), status, List.of(),
                participationId, participationId == null ? null : ParticipationStatus.PLANNED);
    }

    private void programs(MatchDto... list) { when(matches.matches(7L)).thenReturn(List.of(list)); }

    private static List<Long> ids(TagRecommendation r) {
        return r.items().stream().map(i -> i.match().program().id()).toList();
    }

    @Test
    void sameTagNeedsNoAi() {
        programs(match(1, "취업, AI", Status.AVAILABLE, 1, null), match(2, "창업", Status.AVAILABLE, 1, null));
        TagRecommendation r = service.recommend(7L, List.of("# ai", "AI"));
        verifyNoInteractions(ai);
        assertEquals(List.of(1L), ids(r));
        assertEquals(List.of(new TagMatch("# ai", List.of("AI"))), r.tags());
        assertEquals(List.of("AI"), r.items().getFirst().matchedTags());
    }

    @Test
    void asksAiOnlyForUnknownAndDropsInventedTags() {
        programs(match(1, "AI,코딩", Status.AVAILABLE, 1, null), match(2, "취업", Status.AVAILABLE, 1, null));
        when(ai.match(any(), any())).thenReturn(new AiMatches(List.of(
                new AiMatch("인공지능", List.of("ai", "없는태그")), new AiMatch("묻지 않은 입력", List.of("코딩")))));
        TagRecommendation r = service.recommend(7L, List.of("취업", "인공지능", "요리"));
        verify(ai).match(eq(List.of("인공지능", "요리")), any());
        assertEquals(List.of(new TagMatch("취업", List.of("취업")), new TagMatch("인공지능", List.of("AI")),
                new TagMatch("요리", List.of())), r.tags());
        assertEquals(List.of(1L, 2L), ids(r));
        assertFalse(r.aiFailed());
    }

    @Test
    void ordersByMatchCountThenStatusThenDeadlineAndExcludes() {
        programs(match(1, "취업", Status.CHECK, 1, null), match(2, "취업", Status.AVAILABLE, 9, null),
                match(3, "취업", Status.AVAILABLE, 2, null), match(4, "취업,AI", Status.CHECK, 9, null),
                match(5, "취업", Status.OFFICIAL_ATTENDANCE, 1, null),
                match(6, "취업,AI", Status.UNAVAILABLE, 1, null), match(7, "AI", Status.AVAILABLE, 1, 3L));
        TagRecommendation r = service.recommend(7L, List.of("취업", "AI"));
        assertEquals(List.of(4L, 3L, 2L, 5L, 1L), ids(r));
        assertEquals(2, r.excludedCount());
    }

    @Test
    void fallsBackToTextWhenAiFailsOrIsSlow() {
        programs(match(1, "AI,코딩", Status.AVAILABLE, 1, null), match(2, "취업", Status.AVAILABLE, 1, null));
        when(ai.match(any(), any())).thenThrow(new IllegalStateException("bad json"));
        TagRecommendation r = service.recommend(7L, List.of("AI코딩"));
        assertTrue(r.aiFailed());
        assertEquals(List.of(1L), ids(r));

        reset(ai);
        when(ai.match(any(), any())).thenAnswer(inv -> { Thread.sleep(20_000); return null; });
        r = service.recommend(7L, List.of("요리"));
        assertTrue(r.aiFailed());
        assertTrue(r.items().isEmpty());
        assertTrue(r.message().contains("맞는 태그를 찾지 못했어요"));
    }
}
