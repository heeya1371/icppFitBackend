package com.icppfit.backend.program;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.InputStream;
import java.nio.file.*;
import java.time.LocalDateTime;
import java.util.*;
import java.util.concurrent.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import tools.jackson.databind.json.JsonMapper;

/**
 * 시험 공지 10건으로 실제 AI의 추출 정확도를 재서 docs/ai-extraction-report.md에 기록한다.
 * AI를 호출하므로 평소에는 건너뛰고, 환경 변수 AI_EVAL=1일 때만 실행한다.
 */
@EnabledIfEnvironmentVariable(named = "AI_EVAL", matches = "1")
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:eval;MODE=MySQL",
        "spring.datasource.username=sa", "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=create-drop"})
class ExtractionAccuracyTest {

    record Case(String name, String notice, List<String> anyTag, ExtractedNotice expected) {}
    record Check(String field, boolean ok, String expected, String actual) {}

    @Autowired NoticeExtractionService extraction;
    @Value("${spring.ai.google.genai.chat.model}") String model;

    private static String text(String s) {
        return s == null ? "" : s.replaceAll("[\\s\"'<>‘’“”\\[\\]()!]", "");
    }

    private static String time(String s) { return s == null ? "" : LocalDateTime.parse(s).toString(); }

    private static Check check(String field, Object expected, Object actual) {
        return new Check(field, Objects.equals(expected, actual), String.valueOf(expected), String.valueOf(actual));
    }

    private static List<String> sessions(ExtractedNotice n) {
        return n.sessions() == null ? List.of()
                : n.sessions().stream().map(s -> time(s.startAt()) + "~" + time(s.endAt())).sorted().toList();
    }

    private static List<String> targets(ExtractedNotice n) {
        return n.targets() == null ? List.of()
                : n.targets().stream().map(t -> t.department() + "/" + t.grade()).sorted().toList();
    }

    private static List<Check> compare(Case c, ExtractedNotice a) {
        ExtractedNotice e = c.expected();
        List<String> tags = a.tags() == null ? List.of() : a.tags();
        return List.of(
                check("제목", text(e.title()), text(a.title())),
                check("주관", text(e.organizer()), text(a.organizer())),
                check("장소", text(e.place()), text(a.place())),
                check("점수", e.score(), a.score()),
                check("신청 마감", time(e.applyDeadline()), time(a.applyDeadline())),
                check("일정 유형", e.scheduleType(), a.scheduleType()),
                check("회차", sessions(e), sessions(a)),
                check("대상", targets(e), targets(a)),
                check("공인출석", e.officialAttendance(), a.officialAttendance()),
                new Check("태그", tags.stream().anyMatch(t -> c.anyTag().stream().anyMatch(t::contains)),
                        c.anyTag() + " 중 하나", tags.toString()));
    }

    @Test
    void measure() throws Exception {
        List<Case> cases;
        try (InputStream in = getClass().getResourceAsStream("/test-notices.json")) {
            cases = List.of(JsonMapper.builder().build().readValue(in, Case[].class));
        }
        List<Future<List<Check>>> running = new ArrayList<>();
        Map<String, int[]> byField = new LinkedHashMap<>();
        StringBuilder rows = new StringBuilder(), misses = new StringBuilder();
        int ok = 0, total = 0;
        try (ExecutorService pool = Executors.newFixedThreadPool(5)) {
            for (Case c : cases) running.add(pool.submit(() -> compare(c, extraction.extract(c.notice()))));
            for (int i = 0; i < cases.size(); i++) {
                String name = cases.get(i).name();
                List<Check> checks;
                try {
                    checks = running.get(i).get();
                } catch (ExecutionException e) {   // 추출 자체가 실패하면 모든 항목을 틀린 것으로 센다
                    checks = compare(cases.get(i), new ExtractedNotice(null, null, null, -1, null, "", false, null, null, null, null))
                            .stream().map(x -> new Check(x.field(), false, x.expected(), "추출 실패")).toList();
                }
                int right = 0;
                for (Check x : checks) {
                    int[] f = byField.computeIfAbsent(x.field(), k -> new int[2]);
                    f[1]++; total++;
                    if (x.ok()) { f[0]++; ok++; right++; }
                    else misses.append("- **%s · %s**: 정답 `%s`, 결과 `%s`%n".formatted(name, x.field(), x.expected(), x.actual()));
                }
                rows.append("| %d | %s | %d/%d |%n".formatted(i + 1, name, right, checks.size()));
            }
        }
        StringBuilder md = new StringBuilder("""
                # AI 공지 추출 정확도

                - 측정 시각: %s
                - 모델: %s
                - 자료: 직접 만든 가상 공지 %d건 (`src/test/resources/test-notices.json`)
                - 채점: 띄어쓰기·따옴표·괄호는 무시하고 정답과 같아야 맞음. 태그는 정답 후보 중 하나가 있으면 맞음.

                **전체 %d/%d (%.0f%%)**

                | 항목 | 맞음 |
                |---|---|
                """.formatted(LocalDateTime.now().withNano(0), model, cases.size(), ok, total, 100.0 * ok / total));
        byField.forEach((k, v) -> md.append("| %s | %d/%d |%n".formatted(k, v[0], v[1])));
        md.append("\n| 번호 | 공지 형식 | 맞은 항목 |\n|---|---|---|\n").append(rows)
                .append("\n## 틀린 항목\n\n").append(misses.isEmpty() ? "없음\n" : misses);
        Path out = Path.of("docs/ai-extraction-report.md");
        Files.createDirectories(out.getParent());
        Files.writeString(out, md.toString().replace("\r\n", "\n"));
        assertTrue(ok * 100 >= total * 80, "정확도가 80%보다 낮아요: " + ok + "/" + total);
    }
}
