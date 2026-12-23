package com.icppfit.backend.program;

import com.icppfit.backend.program.MatchService.MatchDto;
import java.util.List;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/programs")
public class MatchController {

    private final MatchService matches;

    public MatchController(MatchService matches) { this.matches = matches; }

    @GetMapping("/matches")
    public List<MatchDto> matches(@RequestAttribute Long userId) {
        return matches.matches(userId);
    }

    @GetMapping("/{id:\\d+}")
    public MatchDto detail(@RequestAttribute Long userId, @PathVariable Long id) {
        return matches.detail(userId, id);
    }
}
