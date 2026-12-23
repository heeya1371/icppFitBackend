package com.icppfit.backend.timetable;

import jakarta.persistence.*;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;

@Entity
@Table(indexes = @Index(columnList = "userId"))
public class BusyTime {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(nullable = false)
    private Long userId;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private DayOfWeek dayOfWeek;
    @Column(nullable = false)
    private LocalTime startTime;
    @Column(nullable = false)
    private LocalTime endTime;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private BusyType type;
    private String title;
    private LocalDate validFrom;   // null이면 시작 제한 없음
    private LocalDate validTo;     // null이면 종료 제한 없음

    protected BusyTime() {}

    public BusyTime(Long userId) { this.userId = userId; }

    public void update(DayOfWeek dayOfWeek, LocalTime startTime, LocalTime endTime, BusyType type,
                       String title, LocalDate validFrom, LocalDate validTo) {
        this.dayOfWeek = dayOfWeek; this.startTime = startTime; this.endTime = endTime; this.type = type;
        this.title = title; this.validFrom = validFrom; this.validTo = validTo;
    }

    public Long getId() { return id; }
    public Long getUserId() { return userId; }
    public DayOfWeek getDayOfWeek() { return dayOfWeek; }
    public LocalTime getStartTime() { return startTime; }
    public LocalTime getEndTime() { return endTime; }
    public BusyType getType() { return type; }
    public String getTitle() { return title; }
    public LocalDate getValidFrom() { return validFrom; }
    public LocalDate getValidTo() { return validTo; }
}
