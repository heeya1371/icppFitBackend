package com.icppfit.backend.program;

import java.util.List;

public record ExtractedNotice(
        String title,
        String organizer,
        String place,
        Integer score,
        String applyDeadline,
        String scheduleType,
        Boolean officialAttendance,
        List<SessionIn> sessions,
        List<TargetIn> targets,
        List<String> tags,
        List<String> warnings) {

    public record SessionIn(String startAt, String endAt) {}
    public record TargetIn(String department, Integer grade) {}
}