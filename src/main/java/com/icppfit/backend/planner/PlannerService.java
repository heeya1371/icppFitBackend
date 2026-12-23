package com.icppfit.backend.planner;

import com.icppfit.backend.participation.ScoreService;
import com.icppfit.backend.planner.CombinationService.Combination;
import com.icppfit.backend.planner.PlannerAi.AiAnswer;
import com.icppfit.backend.planner.PlannerAi.AiPlan;
import com.icppfit.backend.planner.PlannerTools.Conditions;
import com.icppfit.backend.program.EligibilityService.ReasonCode;
import com.icppfit.backend.program.EligibilityService.Status;
import com.icppfit.backend.program.MatchService;
import com.icppfit.backend.program.MatchService.MatchDto;
import com.icppfit.backend.timetable.BusyTimeRepository;
import com.icppfit.backend.user.UserRepository;
import jakarta.annotation.PreDestroy;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicReference;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

@Service
public class PlannerService {

    private static final Logger log = LoggerFactory.getLogger(PlannerService.class);
    private static final String DEFAULT_REASON = "시간표와 신청 예정 일정에 겹치지 않아요.";

    public record Plan(List<Long> programIds, int totalScore, String reason) {}

    /**
     * shortage: 조합이 없을 때 모자란 점수. excludedReasons: 조합이 없을 때 불가 사유별 프로그램 수.
     * aiFailed가 true면 alternatives에 참여 가능한 프로그램이 마감순으로 들어 있다.
     */
    public record Recommendation(Conditions conditions, List<Plan> plans, List<String> steps, String message,
                                 String relaxSuggestion, int shortage, Map<ReasonCode, Long> excludedReasons,
                                 boolean aiFailed, List<MatchDto> alternatives) {}

    private record Attempt(AiAnswer answer, PlannerTools tools) {}

    private final PlannerAi ai;
    private final MatchService matches;
    private final ScoreService scores;
    private final UserRepository users;
    private final BusyTimeRepository busyTimes;
    private final CombinationService combinations;
    private final long timeoutSeconds;
    private final ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor();

    public PlannerService(PlannerAi ai, MatchService matches, ScoreService scores, UserRepository users,
                          BusyTimeRepository busyTimes, CombinationService combinations,
                          @Value("${icppfit.planner.timeout-seconds:30}") long timeoutSeconds) {
        this.ai = ai;
        this.matches = matches;
        this.scores = scores;
        this.users = users;
        this.busyTimes = busyTimes;
        this.combinations = combinations;
        this.timeoutSeconds = timeoutSeconds;
    }

    @PreDestroy
    void close() { executor.shutdownNow(); }

    public Recommendation recommend(Long userId, String message) {
        List<MatchDto> all = matches.matches(userId);   // 로그인 사용자 확인을 겸한다
        AtomicReference<PlannerTools> current = new AtomicReference<>();
        Future<Attempt> future = executor.submit(() -> askWithRetry(message, userId, current));
        try {
            Attempt a = future.get(timeoutSeconds, TimeUnit.SECONDS);
            return verified(a.answer(), a.tools(), all);
        } catch (TimeoutException | ExecutionException e) {
            future.cancel(true);
            log.warn("플래너 AI 호출 실패", e);
            PlannerTools tools = current.get();
            // 설명만 못 받았고 조합 계산은 끝났으면 그 결과를 보여준다
            if (tools != null && tools.result() != null && !tools.result().combinations().isEmpty()) {
                return verified(new AiAnswer(null, null, null), tools, all);
            }
            return fallback(all);
        } catch (InterruptedException e) {
            future.cancel(true);
            Thread.currentThread().interrupt();
            return fallback(all);
        }
    }

    /** 형식 오류 대비 1회 재시도. 두 번을 합쳐 제한 시간 안에 끝나야 한다. */
    private Attempt askWithRetry(String message, Long userId, AtomicReference<PlannerTools> current) {
        for (int i = 0; ; i++) {
            PlannerTools tools = new PlannerTools(matches, scores, users, busyTimes, combinations);
            current.set(tools);
            try {
                return new Attempt(ai.ask(message, tools, userId), tools);
            } catch (RuntimeException e) {
                if (i == 1 || Thread.currentThread().isInterrupted()) throw e;
            }
        }
    }

    /** 조합과 점수는 서버 계산 결과만 내보내고, AI 응답에서는 설명만 가져온다. */
    private Recommendation verified(AiAnswer answer, PlannerTools tools, List<MatchDto> all) {
        List<Combination> built = tools.result() == null ? List.of() : tools.result().combinations();
        List<AiPlan> aiPlans = answer.plans() == null ? List.of() : answer.plans();
        List<Plan> plans = built.stream()
                .map(c -> new Plan(c.programIds(), c.totalScore(), reasonFor(c, aiPlans))).toList();
        boolean contradicts = plans.isEmpty() != aiPlans.isEmpty();
        String message = answer.message();
        if (contradicts || message == null || message.isBlank()) {
            message = plans.isEmpty() ? "조건에 맞는 조합을 찾지 못했어요. 조건을 바꿔 다시 요청해 주세요."
                    : "조건에 맞는 조합을 찾았어요.";
        }
        boolean noPlan = plans.isEmpty();
        return new Recommendation(tools.conditions(), plans, tools.steps(), message,
                noPlan ? answer.relaxSuggestion() : null,
                noPlan && tools.result() != null ? tools.result().shortage() : 0,
                noPlan && tools.checked() ? countReasons(all) : Map.of(), false, List.of());
    }

    private static String reasonFor(Combination c, List<AiPlan> aiPlans) {
        return aiPlans.stream()
                .filter(p -> p.programIds() != null && p.programIds().size() == c.programIds().size()
                        && new HashSet<>(p.programIds()).equals(new HashSet<>(c.programIds()))
                        && Objects.equals(p.totalScore(), c.totalScore()))
                .map(AiPlan::reason).filter(r -> r != null && !r.isBlank())
                .findFirst().orElse(DEFAULT_REASON);
    }

    private static Map<ReasonCode, Long> countReasons(List<MatchDto> all) {
        Map<ReasonCode, Long> counts = new EnumMap<>(ReasonCode.class);
        all.stream().filter(m -> m.participationId() == null && m.status() == Status.UNAVAILABLE)
                .forEach(m -> m.reasons().stream().map(r -> r.code()).distinct()
                        .filter(c -> c != ReasonCode.TARGET_UNKNOWN && c != ReasonCode.SCHEDULE_UNKNOWN
                                && c != ReasonCode.OFFICIAL_ATTENDANCE)
                        .forEach(code -> counts.merge(code, 1L, Long::sum)));
        return counts;
    }

    private static Recommendation fallback(List<MatchDto> all) {
        List<MatchDto> list = all.stream()
                .filter(m -> m.status() == Status.AVAILABLE && m.participationId() == null)
                .sorted(Comparator.comparing(m -> m.program().applyDeadline(),
                        Comparator.nullsLast(Comparator.naturalOrder()))).toList();
        return new Recommendation(null, List.of(), List.of(), "AI 연결이 어려워요. 참여할 수 있는 프로그램을 마감순으로 보여드릴게요.",
                null, 0, Map.of(), true, list);
    }
}
