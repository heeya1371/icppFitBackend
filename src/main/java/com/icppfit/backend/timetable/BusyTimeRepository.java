package com.icppfit.backend.timetable;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface BusyTimeRepository extends JpaRepository<BusyTime, Long> {
    List<BusyTime> findByUserId(Long userId);
}
