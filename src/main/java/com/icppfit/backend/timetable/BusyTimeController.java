package com.icppfit.backend.timetable;

import com.icppfit.backend.common.ApiException;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.Comparator;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/busy-times")
public class BusyTimeController {

    public record BusyTimeRequest(
            @NotNull(message = "요일을 선택해 주세요.") DayOfWeek dayOfWeek,
            @NotNull(message = "시작 시각을 입력해 주세요.") LocalTime startTime,
            @NotNull(message = "종료 시각을 입력해 주세요.") LocalTime endTime,
            @NotNull(message = "일정 구분을 선택해 주세요.") BusyType type,
            @Size(max = 100, message = "일정 이름은 100자 이하로 입력해 주세요.") String title,
            LocalDate validFrom, LocalDate validTo) {}

    public record BusyTimeDto(Long id, DayOfWeek dayOfWeek, LocalTime startTime, LocalTime endTime,
                              BusyType type, String title, LocalDate validFrom, LocalDate validTo) {
        static BusyTimeDto of(BusyTime b) {
            return new BusyTimeDto(b.getId(), b.getDayOfWeek(), b.getStartTime(), b.getEndTime(),
                    b.getType(), b.getTitle(), b.getValidFrom(), b.getValidTo());
        }
    }

    private final BusyTimeRepository repository;

    public BusyTimeController(BusyTimeRepository repository) { this.repository = repository; }

    @GetMapping
    public List<BusyTimeDto> list(@RequestAttribute Long userId) {
        return repository.findByUserId(userId).stream()
                .sorted(Comparator.comparing(BusyTime::getDayOfWeek).thenComparing(BusyTime::getStartTime))
                .map(BusyTimeDto::of).toList();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public BusyTimeDto add(@RequestAttribute Long userId, @Valid @RequestBody BusyTimeRequest r) {
        BusyTime b = new BusyTime(userId);
        apply(b, r);
        return BusyTimeDto.of(repository.save(b));
    }

    @PutMapping("/{id}")
    @Transactional
    public BusyTimeDto update(@RequestAttribute Long userId, @PathVariable Long id,
                              @Valid @RequestBody BusyTimeRequest r) {
        BusyTime b = findOwn(userId, id);
        apply(b, r);
        return BusyTimeDto.of(b);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@RequestAttribute Long userId, @PathVariable Long id) {
        repository.delete(findOwn(userId, id));
    }

    private BusyTime findOwn(Long userId, Long id) {
        BusyTime b = repository.findById(id).orElseThrow(() -> ApiException.notFound("일정을 찾을 수 없어요."));
        if (!b.getUserId().equals(userId)) throw ApiException.forbidden();
        return b;
    }

    private void apply(BusyTime b, BusyTimeRequest r) {
        if (!r.endTime().isAfter(r.startTime())) {
            throw new ApiException(400, "BAD_TIME", "시간을 확인해 주세요. 종료 시각은 시작보다 늦어야 해요.");
        }
        if (r.validFrom() != null && r.validTo() != null && r.validTo().isBefore(r.validFrom())) {
            throw new ApiException(400, "BAD_PERIOD", "적용 기간을 확인해 주세요.");
        }
        b.update(r.dayOfWeek(), r.startTime(), r.endTime(), r.type(), r.title(), r.validFrom(), r.validTo());
    }
}
