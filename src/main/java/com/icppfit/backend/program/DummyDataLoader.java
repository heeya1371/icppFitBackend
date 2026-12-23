package com.icppfit.backend.program;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;

@Component
public class DummyDataLoader implements CommandLineRunner {

    private final ProgramRepository repository;

    public DummyDataLoader(ProgramRepository repository) { this.repository = repository; }

    private static LocalDateTime at(int plusDays, int hour) {
        return LocalDate.now().plusDays(plusDays).atTime(LocalTime.of(hour, 0));
    }

    @Override
    public void run(String... args) {
        if (repository.count() > 0) return;

        // 1. 전체 대상, 평일 저녁
        repository.save(new Program("신입생 웰컴 토크 콘서트", "학생복지팀", "학생회관 대강당", 2,
                at(5, 18), ScheduleType.FIXED, "학생복지,교류", "(가상 공지) 전체 학년 대상 토크 콘서트")
                .session(at(7, 18), at(7, 20)).target(null, null));

        // 2. 학과 제한
        repository.save(new Program("AI 코딩 입문 특강", "컴퓨터공학과", "공학관 301호", 3,
                at(4, 18), ScheduleType.FIXED, "취업,AI,코딩", "(가상 공지) 컴퓨터공학과 학생 대상, 공인출석 인정")
                .session(at(6, 14), at(6, 17)).target("컴퓨터공학과", null)
                .officialAttendance(true));

        // 3. 학년 제한
        repository.save(new Program("1학년 실전 스피치 역량강화", "대학일자리플러스센터", "본관 2층 세미나실", 2,
                at(3, 18), ScheduleType.FIXED, "취업,역량", "(가상 공지) 1학년 대상")
                .session(at(5, 10), at(5, 12)).target(null, 1));

        // 4. 여러 회차
        repository.save(new Program("스타트업 프로그램 우수사례 공유회", "대학일자리플러스센터", "창업관 1층", 3,
                at(6, 18), ScheduleType.FIXED, "창업,취업", "(가상 공지) 1차 오전, 2차 저녁 운영")
                .session(at(8, 10), at(8, 12)).session(at(9, 18), at(9, 20)).target(null, null));

        // 5. 신청 마감 지남
        repository.save(new Program("총장 토크 콘서트", "학생복지팀", "학생회관 대강당", 1,
                at(-2, 18), ScheduleType.FIXED, "학생복지", "(가상 공지) 신청 마감")
                .session(at(2, 15), at(2, 17)).target(null, null));

        // 6. 상시 운영 (겹침 검사 제외)
        repository.save(new Program("온라인 진로 설문 및 검사", "학생상담센터", "비대면", 1,
                at(30, 23), ScheduleType.ALWAYS, "진로,비대면", "(가상 공지) 상시 참여 가능")
                .target(null, null));

        // 7. 일시 불명 (확인 필요)
        repository.save(new Program("공학 체험 활동 프로그램", "공학기술교육혁신센터", "공학관", 2,
                null, ScheduleType.UNKNOWN, "공학,체험", "(가상 공지) 일시는 추후 안내")
                .target(null, null));

        // 8. 대상 불명 (확인 필요)
        repository.save(new Program("명품교육 인성특강", "학생상담센터", "본관 대강당", 1,
                at(4, 18), ScheduleType.FIXED, "인성,교양", "(가상 공지) 대상 기재 없음")
                .session(at(6, 16), at(6, 18)));
    }
}