package com.icppfit.backend.program;

import jakarta.persistence.*;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import org.hibernate.annotations.ColumnDefault;

@Entity
public class Program {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private String title;
    private String organizer;
    private String place;
    private Integer score;
    private LocalDateTime applyDeadline;
    @Enumerated(EnumType.STRING)
    private ScheduleType scheduleType;
    private String tags;
    /** 공인출석 인정 여부. 공지에 없으면 false. */
    @Column(nullable = false)
    @ColumnDefault("false")
    private boolean officialAttendance;
    @Column(columnDefinition = "TEXT")
    private String sourceText;

    @OneToMany(mappedBy = "program", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<ProgramSession> sessions = new ArrayList<>();
    @OneToMany(mappedBy = "program", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<ProgramTarget> targets = new ArrayList<>();

    protected Program() {}

    public Program(String title, String organizer, String place, Integer score,
                   LocalDateTime applyDeadline, ScheduleType scheduleType, String tags, String sourceText) {
        this.title = title; this.organizer = organizer; this.place = place; this.score = score;
        this.applyDeadline = applyDeadline; this.scheduleType = scheduleType;
        this.tags = tags; this.sourceText = sourceText;
    }

    public Program session(LocalDateTime start, LocalDateTime end) {
        sessions.add(new ProgramSession(this, start, end));
        return this;
    }

    public Program target(String department, Integer grade) {
        targets.add(new ProgramTarget(this, department, grade));
        return this;
    }

    /** 공지 수정. 회차와 대상은 통째로 바꾼다. sourceText가 null이면 원문은 그대로 둔다. */
    public void copyFrom(Program o) {
        title = o.title; organizer = o.organizer; place = o.place; score = o.score;
        applyDeadline = o.applyDeadline; scheduleType = o.scheduleType; tags = o.tags;
        officialAttendance = o.officialAttendance;
        if (o.sourceText != null) sourceText = o.sourceText;
        sessions.clear();
        o.sessions.forEach(s -> session(s.getStartAt(), s.getEndAt()));
        targets.clear();
        o.targets.forEach(t -> target(t.getDepartment(), t.getGrade()));
    }

    public Program officialAttendance(boolean officialAttendance) {
        this.officialAttendance = officialAttendance;
        return this;
    }

    /** 시연용 가상 프로그램인지. DummyDataLoader가 원문 앞에 표시를 남긴다. */
    public boolean isExample() { return sourceText != null && sourceText.startsWith("(가상 공지)"); }

    public Long getId() { return id; }
    public String getTitle() { return title; }
    public String getOrganizer() { return organizer; }
    public String getPlace() { return place; }
    public Integer getScore() { return score; }
    public LocalDateTime getApplyDeadline() { return applyDeadline; }
    public ScheduleType getScheduleType() { return scheduleType; }
    public String getTags() { return tags; }
    public boolean isOfficialAttendance() { return officialAttendance; }
    public List<ProgramSession> getSessions() { return sessions; }
    public List<ProgramTarget> getTargets() { return targets; }
}