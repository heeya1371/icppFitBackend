package com.icppfit.backend.program;

import com.icppfit.backend.program.EligibilityService.BusyBlock;
import com.icppfit.backend.program.EligibilityService.Reason;
import com.icppfit.backend.program.EligibilityService.Status;
import com.icppfit.backend.program.EligibilityService.Verdict;
import java.time.LocalDateTime;
import java.util.List;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/** 로그인 없이 시간표를 직접 보내 판정을 확인하는 용도. 학생 화면은 GET /api/programs/matches를 쓴다. */
@RestController
public class JudgeController {

    public record Student(String department, Integer grade, List<BusyBlock> busy) {}
    public record JudgedProgram(Long id, String title, Integer score, Status status, List<String> reasons) {}

    private final ProgramRepository repository;
    private final EligibilityService eligibility;

    public JudgeController(ProgramRepository repository, EligibilityService eligibility) {
        this.repository = repository;
        this.eligibility = eligibility;
    }

    @PostMapping("/api/programs/judge")
    @Transactional(readOnly = true)
    public List<JudgedProgram> judge(@RequestBody Student st) {
        LocalDateTime now = LocalDateTime.now();
        return repository.findAll().stream().map(p -> {
            Verdict v = eligibility.judge(p, st.department(), st.grade(), st.busy(), List.of(), now);
            return new JudgedProgram(p.getId(), p.getTitle(), p.getScore(), v.status(),
                    v.reasons().stream().map(Reason::message).toList());
        }).toList();
    }
}
