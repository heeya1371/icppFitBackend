package com.icppfit.backend.program;

import com.icppfit.backend.program.TagRecommendService.TagRecommendation;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import java.util.List;
import org.springframework.web.bind.annotation.*;

@RestController
public class TagRecommendController {

    public record TagRequest(
            @NotEmpty(message = "관심 태그를 입력해 주세요.")
            @Size(max = 10, message = "태그는 10개까지 입력할 수 있어요.")
            List<@NotBlank(message = "빈 태그가 있어요.")
                 @Size(max = 20, message = "태그는 20자 이하로 입력해 주세요.") String> tags) {}

    private final TagRecommendService service;

    public TagRecommendController(TagRecommendService service) { this.service = service; }

    @PostMapping("/api/recommendations/tags")
    public TagRecommendation recommend(@RequestAttribute Long userId, @Valid @RequestBody TagRequest r) {
        return service.recommend(userId, r.tags());
    }
}
