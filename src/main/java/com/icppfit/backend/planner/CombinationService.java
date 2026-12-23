package com.icppfit.backend.planner;

import com.icppfit.backend.program.ProgramController.ProgramDto;
import com.icppfit.backend.program.ProgramController.SessionDto;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.*;
import org.springframework.stereotype.Service;

/** 목표 점수를 채우면서 서로 겹치지 않는 조합 계산. */
@Service
public class CombinationService {

    private static final int MAX_CANDIDATES = 25;
    private static final int MAX_SIZE = 6;
    private static final int MAX_RESULTS = 3;

    public record Combination(List<Long> programIds, int totalScore) {}
    /** bestScore: 조건 안에서 겹치지 않게 얻을 수 있는 최고 점수(목표에 닿으면 거기서 멈춘 값). */
    public record Result(List<Combination> combinations, int bestScore) {}

    public Result build(List<ProgramDto> candidates, int targetScore, Set<DayOfWeek> excludedDays, LocalDate until) {
        List<ProgramDto> usable = candidates.stream()
                .filter(p -> p.score() != null && p.score() > 0)
                .filter(p -> p.sessions().stream().noneMatch(s -> excludedDays.contains(s.startAt().getDayOfWeek())
                        || (until != null && s.startAt().toLocalDate().isAfter(until))))
                .sorted(Comparator.comparing(ProgramDto::applyDeadline, Comparator.nullsLast(Comparator.naturalOrder())))
                .limit(MAX_CANDIDATES).toList();
        List<List<ProgramDto>> found = new ArrayList<>();
        int best = targetScore <= 0 ? 0 : search(usable, 0, new ArrayList<>(), 0, targetScore, found);
        List<Combination> top = found.stream()
                .map(c -> new Combination(c.stream().map(ProgramDto::id).toList(), total(c)))
                // 점수를 덜 넘치고, 참여 횟수가 적은 순
                .sorted(Comparator.comparingInt(Combination::totalScore).thenComparingInt(c -> c.programIds().size()))
                .limit(MAX_RESULTS).toList();
        return new Result(top, best);
    }

    private int search(List<ProgramDto> all, int from, List<ProgramDto> chosen, int score, int target,
                       List<List<ProgramDto>> found) {
        if (score >= target) {
            // 하나를 빼도 목표를 채우면 불필요한 프로그램이 낀 조합이다
            int smallest = chosen.stream().mapToInt(ProgramDto::score).min().orElse(0);
            if (score - smallest < target) found.add(List.copyOf(chosen));
            return score;
        }
        int best = score;
        if (chosen.size() == MAX_SIZE) return best;
        for (int i = from; i < all.size(); i++) {
            ProgramDto next = all.get(i);
            if (chosen.stream().anyMatch(c -> overlaps(c, next))) continue;
            chosen.add(next);
            best = Math.max(best, search(all, i + 1, chosen, score + next.score(), target, found));
            chosen.removeLast();
        }
        return best;
    }

    private static int total(List<ProgramDto> c) { return c.stream().mapToInt(ProgramDto::score).sum(); }

    private static boolean overlaps(ProgramDto a, ProgramDto b) {
        for (SessionDto x : a.sessions()) {
            for (SessionDto y : b.sessions()) {
                if (x.startAt().isBefore(y.endAt()) && x.endAt().isAfter(y.startAt())) return true;
            }
        }
        return false;
    }
}
