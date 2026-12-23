package com.icppfit.backend.planner;

import com.icppfit.backend.participation.ScoreService;
import com.icppfit.backend.participation.ScoreService.ScoreSummary;
import com.icppfit.backend.planner.CombinationService.Combination;
import com.icppfit.backend.program.EligibilityService.Reason;
import com.icppfit.backend.program.EligibilityService.Status;
import com.icppfit.backend.program.MatchService;
import com.icppfit.backend.program.MatchService.MatchDto;
import com.icppfit.backend.program.ProgramController.ProgramDto;
import com.icppfit.backend.program.ProgramController.SessionDto;
import com.icppfit.backend.timetable.BusyTimeRepository;
import com.icppfit.backend.timetable.BusyType;
import com.icppfit.backend.user.User;
import com.icppfit.backend.user.UserRepository;
import java.time.*;
import java.util.*;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;

/**
 * AI가 호출하는 조회·계산 도구. 요청마다 새로 만들고, 실행 기록을 남겨 응답 검증에 쓴다.
 * 저장·삭제 도구는 두지 않으며 닉네임과 아이디는 AI에 보내지 않는다.
 */
public class PlannerTools {

    public record BusyInfo(DayOfWeek dayOfWeek, LocalTime startTime, LocalTime endTime, BusyType type,
                           String title, LocalDate validFrom, LocalDate validTo) {}
    public record MyStatus(int remainingScore, int plannedScore, String department, Integer grade, List<BusyInfo> busyTimes) {}
    public record Candidate(Long id, String title, Integer score, String tags, LocalDateTime applyDeadline,
                            List<SessionDto> sessions) {}
    public record Eligibility(Long id, Status status, List<String> reasons) {}
    public record CombinationResult(List<Combination> combinations, int shortage) {}
    public record Conditions(Integer targetScore, List<DayOfWeek> excludedDays, List<String> tags, LocalDate until) {}

    private final MatchService matches;
    private final ScoreService scores;
    private final UserRepository users;
    private final BusyTimeRepository busyTimes;
    private final CombinationService combinations;

    // 도구 실행 기록. 시간 초과 때 요청 스레드에서도 읽는다
    private final List<String> steps = Collections.synchronizedList(new ArrayList<>());
    private volatile List<String> tags = List.of();
    private volatile boolean checked;
    private volatile Conditions conditions;
    private volatile CombinationResult result;

    PlannerTools(MatchService matches, ScoreService scores, UserRepository users,
                 BusyTimeRepository busyTimes, CombinationService combinations) {
        this.matches = matches;
        this.scores = scores;
        this.users = users;
        this.busyTimes = busyTimes;
        this.combinations = combinations;
    }

    @Tool(description = "학생의 남은 점수, 학과, 학년, 수업(CLASS)·알바(WORK)·기타(ETC) 일정을 조회한다.")
    public MyStatus getMyStatus(ToolContext context) {
        Long userId = userId(context);
        User user = users.findById(userId).orElseThrow();
        ScoreSummary score = scores.summary(userId);
        steps.add("시간표·점수 조회");
        return new MyStatus(score.remainingScore(), score.plannedScore(), user.getDepartment(), user.getGrade(),
                busyTimes.findByUserId(userId).stream().map(b -> new BusyInfo(b.getDayOfWeek(), b.getStartTime(),
                        b.getEndTime(), b.getType(), b.getTitle(), b.getValidFrom(), b.getValidTo())).toList());
    }

    @Tool(description = "프로그램 후보를 검색한다. 관심사를 말하지 않았으면 태그와 키워드를 비워 전체를 찾는다.")
    public List<Candidate> searchPrograms(
            @ToolParam(required = false, description = "관심 태그. 하나라도 맞으면 포함") List<String> tags,
            @ToolParam(required = false, description = "제목에 들어갈 단어") String keyword,
            ToolContext context) {
        this.tags = tags == null ? List.of() : tags.stream().filter(t -> t != null && !t.isBlank()).toList();
        List<Candidate> found = open(context).stream().map(MatchDto::program)
                .filter(p -> this.tags.isEmpty() || this.tags.stream().anyMatch(t -> contains(p.tags(), t)))
                .filter(p -> keyword == null || keyword.isBlank() || contains(p.title(), keyword))
                .map(p -> new Candidate(p.id(), p.title(), p.score(), p.tags(), p.applyDeadline(), p.sessions()))
                .toList();
        steps.add("프로그램 " + found.size() + "건 검색");
        return found;
    }

    @Tool(description = "프로그램별 참여 가능 여부를 판정한다. AVAILABLE 가능, OFFICIAL_ATTENDANCE 수업과 겹치지만 공인출석으로 가능, CHECK 확인 필요, UNAVAILABLE 불가.")
    public List<Eligibility> checkEligibility(@ToolParam(description = "프로그램 ID 목록") List<Long> programIds,
                                              ToolContext context) {
        List<Eligibility> judged = open(context).stream().filter(m -> programIds.contains(m.program().id()))
                .map(m -> new Eligibility(m.program().id(), m.status(), m.reasons().stream().map(Reason::message).toList()))
                .toList();
        checked = true;
        steps.add(judged.stream().filter(e -> e.status() == Status.AVAILABLE).count() + "건 참여 가능");
        return judged;
    }

    @Tool(description = "목표 점수를 채우는 겹치지 않는 조합을 최대 3개 계산한다. 불가·확인 필요·공인출석 필요 프로그램은 알아서 뺀다. 조합이 없으면 shortage가 모자란 점수다.")
    public CombinationResult buildCombinations(
            @ToolParam(description = "검색된 프로그램 ID 목록") List<Long> programIds,
            @ToolParam(description = "목표 점수") int targetScore,
            @ToolParam(required = false, description = "제외할 요일") List<DayOfWeek> excludedDays,
            @ToolParam(required = false, description = "이 날짜까지의 일정만 포함(YYYY-MM-DD). 기간을 말하지 않았으면 비운다") LocalDate until,
            ToolContext context) {
        Set<DayOfWeek> days = excludedDays == null || excludedDays.isEmpty()
                ? EnumSet.noneOf(DayOfWeek.class) : EnumSet.copyOf(excludedDays);
        // AI가 넘긴 ID라도 가능 판정이 아니면 넣지 않는다
        List<ProgramDto> candidates = open(context).stream()
                .filter(m -> m.status() == Status.AVAILABLE && programIds.contains(m.program().id()))
                .map(MatchDto::program).toList();
        CombinationService.Result r = combinations.build(candidates, targetScore, days, until);
        conditions = new Conditions(targetScore, List.copyOf(days), tags, until);
        result = new CombinationResult(r.combinations(), Math.max(0, targetScore - r.bestScore()));
        steps.add("조합 계산");
        return result;
    }

    /** 이미 신청 예정이거나 이수한 프로그램은 뺀다. */
    private List<MatchDto> open(ToolContext context) {
        return matches.matches(userId(context)).stream().filter(m -> m.participationId() == null).toList();
    }

    private static Long userId(ToolContext context) { return (Long) context.getContext().get("userId"); }

    private static boolean contains(String text, String word) {
        return text != null && text.toLowerCase(Locale.ROOT).contains(word.trim().toLowerCase(Locale.ROOT));
    }

    List<String> steps() { return List.copyOf(steps); }
    boolean checked() { return checked; }
    Conditions conditions() { return conditions; }
    CombinationResult result() { return result; }
}
