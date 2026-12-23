package com.icppfit.backend.program;

import com.icppfit.backend.program.EligibilityService.Status;
import com.icppfit.backend.program.MatchService.MatchDto;
import com.icppfit.backend.program.TagMatchAi.AiMatch;
import com.icppfit.backend.program.TagMatchAi.AiMatches;
import jakarta.annotation.PreDestroy;
import java.util.*;
import java.util.concurrent.*;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/** 관심 태그로 프로그램 추천. 태그 연결만 AI가 돕고, 참여 판정과 순서는 코드가 정한다. */
@Service
public class TagRecommendService {

    private static final Logger log = LoggerFactory.getLogger(TagRecommendService.class);

    /** 입력 태그 하나와 연결된 등록 태그. 비어 있으면 맞는 태그가 없다. */
    public record TagMatch(String input, List<String> tags) {}
    /** matchedTags: 이 프로그램이 추천된 이유가 된 등록 태그. */
    public record Item(MatchDto match, List<String> matchedTags) {}
    /** excludedCount: 태그는 맞지만 참여 불가이거나 이미 신청·이수해서 뺀 수. */
    public record TagRecommendation(List<TagMatch> tags, List<Item> items, int excludedCount,
                                    boolean aiFailed, String message) {}

    private record Scored(Item item, long inputCount) {}

    private final MatchService matches;
    private final TagMatchAi ai;
    private final long timeoutSeconds;
    private final ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor();

    public TagRecommendService(MatchService matches, TagMatchAi ai,
                               @Value("${icppfit.tags.timeout-seconds:10}") long timeoutSeconds) {
        this.matches = matches;
        this.ai = ai;
        this.timeoutSeconds = timeoutSeconds;
    }

    @PreDestroy
    void close() { executor.shutdownNow(); }

    public TagRecommendation recommend(Long userId, List<String> inputs) {
        List<MatchDto> all = matches.matches(userId);
        Map<String, String> known = Tags.vocabulary(all.stream().map(m -> m.program().tags())
                .filter(Objects::nonNull).toList());

        // 1) 표기가 같은 태그는 AI 없이 연결한다. LinkedHashMap은 입력 순서를 지키고 중복 입력을 합친다
        Map<String, String> wanted = new LinkedHashMap<>();
        inputs.stream().filter(t -> !Tags.key(t).isEmpty()).forEach(t -> wanted.putIfAbsent(Tags.key(t), t.trim()));
        Map<String, Set<String>> linked = new LinkedHashMap<>();   // 입력 key -> 등록 태그 key
        wanted.keySet().forEach(k -> linked.put(k, known.containsKey(k) ? Set.of(k) : Set.of()));

        // 2) 나머지만 AI에 묻는다
        List<String> unknown = wanted.keySet().stream().filter(k -> linked.get(k).isEmpty()).toList();
        boolean aiFailed = false;
        if (!unknown.isEmpty() && !known.isEmpty()) {
            Map<String, Set<String>> found = askAi(unknown.stream().map(wanted::get).toList(), known);
            aiFailed = found == null;
            for (String k : unknown) {
                linked.put(k, aiFailed ? similar(k, known.keySet()) : found.getOrDefault(k, Set.of()));
            }
        }

        // 3) 태그가 맞는 프로그램을 고르고 정렬한다
        List<Scored> scored = new ArrayList<>();
        int excluded = 0;
        for (MatchDto m : all) {
            Set<String> own = Tags.split(m.program().tags()).stream().map(Tags::key).collect(Collectors.toSet());
            long count = linked.values().stream().filter(tags -> !Collections.disjoint(tags, own)).count();
            if (count == 0) continue;
            if (m.status() == Status.UNAVAILABLE || m.participationId() != null) { excluded++; continue; }
            List<String> reasons = known.keySet().stream()
                    .filter(k -> own.contains(k) && linked.values().stream().anyMatch(tags -> tags.contains(k)))
                    .map(known::get).toList();
            scored.add(new Scored(new Item(m, reasons), count));
        }
        // 맞는 관심사가 많은 순, 바로 참여할 수 있는 순(Status 선언 순서), 마감이 가까운 순
        List<Item> items = scored.stream().sorted(Comparator.comparingLong(Scored::inputCount).reversed()
                        .thenComparing(s -> s.item().match().status())
                        .thenComparing(s -> s.item().match().program().applyDeadline(),
                                Comparator.nullsLast(Comparator.naturalOrder())))
                .map(Scored::item).toList();

        List<TagMatch> tags = linked.entrySet().stream()
                .map(e -> new TagMatch(wanted.get(e.getKey()), e.getValue().stream().map(known::get).toList())).toList();
        return new TagRecommendation(tags, items, excluded, aiFailed, message(tags, items, excluded));
    }

    /** 실패하면 null. 등록되지 않은 태그와 묻지 않은 입력은 버린다. */
    private Map<String, Set<String>> askAi(List<String> inputs, Map<String, String> known) {
        Future<AiMatches> future = executor.submit(() -> ai.match(inputs, known.values()));
        try {
            List<AiMatch> answer = future.get(timeoutSeconds, TimeUnit.SECONDS).matches();
            if (answer == null) return null;
            Map<String, Set<String>> found = new HashMap<>();
            for (AiMatch m : answer) {
                if (m == null || m.input() == null || m.tags() == null) continue;
                Set<String> valid = m.tags().stream().filter(Objects::nonNull).map(Tags::key)
                        .filter(known::containsKey).collect(Collectors.toCollection(LinkedHashSet::new));
                found.merge(Tags.key(m.input()), valid, (a, b) -> { a.addAll(b); return a; });
            }
            return found;
        } catch (TimeoutException | ExecutionException e) {
            future.cancel(true);
            log.warn("태그 연결 AI 호출 실패", e);
            return null;
        } catch (InterruptedException e) {
            future.cancel(true);
            Thread.currentThread().interrupt();
            return null;
        }
    }

    /** AI를 못 쓸 때의 대체 방법. 한쪽이 다른 쪽을 포함하면 연결한다. (예: AI코딩 -> AI, 코딩) */
    private static Set<String> similar(String input, Set<String> known) {
        return known.stream().filter(k -> Math.min(k.length(), input.length()) >= 2
                        && (k.contains(input) || input.contains(k)))
                .collect(Collectors.toCollection(LinkedHashSet::new));
    }

    private static String message(List<TagMatch> tags, List<Item> items, int excluded) {
        if (!items.isEmpty()) return "관심 태그에 맞는 프로그램 " + items.size() + "건을 찾았어요.";
        if (excluded > 0) return "태그에 맞는 프로그램은 있지만 참여할 수 없거나 이미 신청 예정·이수한 것뿐이에요.";
        return tags.stream().allMatch(t -> t.tags().isEmpty()) ? "맞는 태그를 찾지 못했어요. 다른 태그로 찾아보세요."
                : "관심 태그에 맞는 프로그램이 없어요.";
    }
}
