package com.icppfit.backend.planner;

import com.icppfit.backend.planner.PlannerService.Recommendation;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.web.bind.annotation.*;

@RestController
public class PlannerController {

    public record PlannerRequest(
            @NotBlank(message = "원하는 조건을 입력해 주세요.")
            @Size(max = 500, message = "500자 이하로 입력해 주세요.") String message) {}

    private final PlannerService planner;

    public PlannerController(PlannerService planner) { this.planner = planner; }

    @PostMapping("/api/recommendations")
    public Recommendation recommend(@RequestAttribute Long userId, @Valid @RequestBody PlannerRequest r) {
        return planner.recommend(userId, r.message());
    }
}
