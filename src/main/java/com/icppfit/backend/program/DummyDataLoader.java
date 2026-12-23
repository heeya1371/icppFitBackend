package com.icppfit.backend.program;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.temporal.TemporalAdjusters;
import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;

/** 시연용 가상 프로그램. 같은 제목이 없을 때만 넣으므로 이미 데이터가 있는 DB에도 새 항목이 추가된다. */
@Component
public class DummyDataLoader implements CommandLineRunner {

    private final ProgramRepository repository;

    public DummyDataLoader(ProgramRepository repository) { this.repository = repository; }

    private static LocalDateTime at(int plusDays, int hour) {
        return LocalDate.now().plusDays(plusDays).atTime(LocalTime.of(hour, 0));
    }

    /** 3일 뒤부터 처음 오는 해당 요일에 weeks주를 더한 날. 시간표와 겹치는 사례를 요일로 맞추기 위해 쓴다. */
    private static LocalDateTime on(DayOfWeek day, int weeks, int hour) {
        return LocalDate.now().plusDays(3).with(TemporalAdjusters.nextOrSame(day)).plusWeeks(weeks).atTime(hour, 0);
    }

    private void add(Program program) {
        if (!repository.existsByTitle(program.getTitle())) repository.save(program);
    }

    @Override
    public void run(String... args) {
        // 1. 전체 대상, 평일 저녁
        add(new Program("신입생 웰컴 토크 콘서트", "학생복지팀", "학생회관 대강당", 2,
                at(5, 18), ScheduleType.FIXED, "학생복지,교류", "(가상 공지) 전체 학년 대상 토크 콘서트")
                .session(at(7, 18), at(7, 20)).target(null, null));

        // 2. 학과 제한
        add(new Program("AI 코딩 입문 특강", "컴퓨터공학과", "공학관 301호", 3,
                at(4, 18), ScheduleType.FIXED, "취업,AI,코딩", "(가상 공지) 컴퓨터공학과 학생 대상, 공인출석 인정")
                .session(at(6, 14), at(6, 17)).target("컴퓨터공학과", null)
                .officialAttendance(true));

        // 3. 학년 제한
        add(new Program("1학년 실전 스피치 역량강화", "대학일자리플러스센터", "본관 2층 세미나실", 2,
                at(3, 18), ScheduleType.FIXED, "취업,역량", "(가상 공지) 1학년 대상")
                .session(at(5, 10), at(5, 12)).target(null, 1));

        // 4. 여러 회차
        add(new Program("스타트업 프로그램 우수사례 공유회", "대학일자리플러스센터", "창업관 1층", 3,
                at(6, 18), ScheduleType.FIXED, "창업,취업", "(가상 공지) 1차 오전, 2차 저녁 운영")
                .session(at(8, 10), at(8, 12)).session(at(9, 18), at(9, 20)).target(null, null));

        // 5. 신청 마감 지남
        add(new Program("총장 토크 콘서트", "학생복지팀", "학생회관 대강당", 1,
                at(-2, 18), ScheduleType.FIXED, "학생복지", "(가상 공지) 신청 마감")
                .session(at(2, 15), at(2, 17)).target(null, null));

        // 6. 상시 운영 (겹침 검사 제외)
        add(new Program("온라인 진로 설문 및 검사", "학생상담센터", "비대면", 1,
                at(30, 23), ScheduleType.ALWAYS, "진로,비대면", "(가상 공지) 상시 참여 가능")
                .target(null, null));

        // 7. 일시 불명 (확인 필요)
        add(new Program("공학 체험 활동 프로그램", "공학기술교육혁신센터", "공학관", 2,
                null, ScheduleType.UNKNOWN, "공학,체험", "(가상 공지) 일시는 추후 안내")
                .target(null, null));

        // 8. 대상 불명 (확인 필요)
        add(new Program("명품교육 인성특강", "학생상담센터", "본관 대강당", 1,
                at(4, 18), ScheduleType.FIXED, "인성,교양", "(가상 공지) 대상 기재 없음")
                .session(at(6, 16), at(6, 18)));

        // 9~11. 평일 낮 + 공인출석 인정 (강의와 겹쳐도 참여 가능)
        add(new Program("현직자 초청 직무 특강", "대학일자리플러스센터", "본관 대강당", 2,
                at(2, 18), ScheduleType.FIXED, "취업,직무", "(가상 공지) 전체 학생 대상, 공인출석 인정")
                .session(on(DayOfWeek.MONDAY, 0, 10), on(DayOfWeek.MONDAY, 0, 12)).target(null, null)
                .officialAttendance(true));
        add(new Program("생성형 AI 활용 워크숍", "SW교육센터", "공학관 205호", 3,
                at(2, 18), ScheduleType.FIXED, "AI,코딩", "(가상 공지) 전체 학생 대상, 공결 처리 가능")
                .session(on(DayOfWeek.TUESDAY, 0, 13), on(DayOfWeek.TUESDAY, 0, 16)).target(null, null)
                .officialAttendance(true));
        add(new Program("교내 창업 경진대회 설명회", "창업지원단", "창업관 2층", 1,
                at(2, 18), ScheduleType.FIXED, "창업,공모전", "(가상 공지) 전체 학생 대상, 출석 인정")
                .session(on(DayOfWeek.WEDNESDAY, 0, 15), on(DayOfWeek.WEDNESDAY, 0, 16)).target(null, null)
                .officialAttendance(true));

        // 12~13. 평일 낮, 공인출석 없음 (강의와 겹치면 불가)
        add(new Program("이력서·자기소개서 클리닉", "대학일자리플러스센터", "본관 3층 상담실", 2,
                at(2, 18), ScheduleType.FIXED, "취업,역량", "(가상 공지) 전체 학생 대상")
                .session(on(DayOfWeek.WEDNESDAY, 0, 13), on(DayOfWeek.WEDNESDAY, 0, 15)).target(null, null));
        add(new Program("스트레스 관리 집단상담", "학생상담센터", "학생회관 4층", 2,
                at(2, 18), ScheduleType.FIXED, "심리,상담", "(가상 공지) 전체 학생 대상, 2회 모두 참여")
                .session(on(DayOfWeek.THURSDAY, 0, 14), on(DayOfWeek.THURSDAY, 0, 16))
                .session(on(DayOfWeek.THURSDAY, 1, 14), on(DayOfWeek.THURSDAY, 1, 16)).target(null, null));

        // 14~15. 저녁·주말 (강의와는 안 겹치고 알바와 겹칠 수 있음)
        add(new Program("파이썬 기초 야간 스터디", "SW교육센터", "공학관 PC실", 2,
                at(2, 18), ScheduleType.FIXED, "코딩,학습", "(가상 공지) 전체 학생 대상")
                .session(on(DayOfWeek.TUESDAY, 0, 19), on(DayOfWeek.TUESDAY, 0, 21)).target(null, null));
        add(new Program("지역사회 연탄 나눔 봉사", "사회봉사센터", "정문 앞 집결", 3,
                at(2, 18), ScheduleType.FIXED, "봉사,교류", "(가상 공지) 전체 학생 대상")
                .session(on(DayOfWeek.SATURDAY, 0, 10), on(DayOfWeek.SATURDAY, 0, 14)).target(null, null));

        // 16~17. 학과·학년 제한
        add(new Program("경영 데이터 분석 실습", "경영학과", "경영관 102호", 3,
                at(2, 18), ScheduleType.FIXED, "데이터,경영", "(가상 공지) 경영학과 학생 대상")
                .session(on(DayOfWeek.MONDAY, 0, 16), on(DayOfWeek.MONDAY, 0, 19)).target("경영학과", null));
        add(new Program("졸업예정자 모의면접", "대학일자리플러스센터", "본관 2층 세미나실", 3,
                at(2, 18), ScheduleType.FIXED, "취업,면접", "(가상 공지) 전자공학과·기계공학과 4학년 대상")
                .session(on(DayOfWeek.WEDNESDAY, 0, 10), on(DayOfWeek.WEDNESDAY, 0, 12))
                .target("전자공학과", 4).target("기계공학과", 4));

        // 18. 상시 운영
        add(new Program("독서 감상문 챌린지", "중앙도서관", "비대면", 2,
                at(40, 23), ScheduleType.ALWAYS, "독서,교양,비대면", "(가상 공지) 전체 학생 대상, 상시 제출")
                .target(null, null));

        // 19. 신청 마감 지남
        add(new Program("해외 문화 체험 설명회", "국제교류원", "국제관 1층", 1,
                at(-1, 18), ScheduleType.FIXED, "글로벌,교류", "(가상 공지) 신청 마감")
                .session(on(DayOfWeek.MONDAY, 0, 13), on(DayOfWeek.MONDAY, 0, 14)).target(null, null));

        // 20. 일시 불명 (확인 필요)
        add(new Program("캡스톤 디자인 전시회 서포터즈", "공학기술교육혁신센터", "공학관 로비", 3,
                at(10, 18), ScheduleType.UNKNOWN, "공학,봉사", "(가상 공지) 활동 일정은 선발 후 안내")
                .target(null, null));

        // 21~25. 공인출석 인정, 요일별 낮 시간
        add(new Program("인권·성평등 교육", "학생상담센터", "본관 대강당", 1,
                at(2, 18), ScheduleType.FIXED, "인성,교양", "(가상 공지) 전체 학생 대상, 공인출석 인정")
                .session(on(DayOfWeek.MONDAY, 0, 13), on(DayOfWeek.MONDAY, 0, 15)).target(null, null)
                .officialAttendance(true));
        add(new Program("선배와의 진로 멘토링 데이", "대학일자리플러스센터", "학생회관 소극장", 2,
                at(2, 18), ScheduleType.FIXED, "진로,교류", "(가상 공지) 전체 학생 대상, 공결 처리 가능")
                .session(on(DayOfWeek.TUESDAY, 0, 10), on(DayOfWeek.TUESDAY, 0, 12)).target(null, null)
                .officialAttendance(true));
        add(new Program("해외 인턴십 설명회", "국제교류원", "국제관 1층", 2,
                at(2, 18), ScheduleType.FIXED, "글로벌,취업", "(가상 공지) 전체 학생 대상, 출석 인정")
                .session(on(DayOfWeek.WEDNESDAY, 0, 10), on(DayOfWeek.WEDNESDAY, 0, 12)).target(null, null)
                .officialAttendance(true));
        add(new Program("AI 윤리 특강", "SW교육센터", "공학관 101호", 2,
                at(2, 18), ScheduleType.FIXED, "AI,교양", "(가상 공지) 전체 학생 대상, 공인출석 인정")
                .session(on(DayOfWeek.THURSDAY, 0, 10), on(DayOfWeek.THURSDAY, 0, 12)).target(null, null)
                .officialAttendance(true));
        add(new Program("공학 학술제 참관", "공학기술교육혁신센터", "공학관 로비", 2,
                at(2, 18), ScheduleType.FIXED, "공학,학습", "(가상 공지) 전체 학생 대상, 공인출석 인정")
                .session(on(DayOfWeek.FRIDAY, 1, 13), on(DayOfWeek.FRIDAY, 1, 15)).target(null, null)
                .officialAttendance(true));
    }
}