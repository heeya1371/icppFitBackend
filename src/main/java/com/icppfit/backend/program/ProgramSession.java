package com.icppfit.backend.program;

import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity
public class ProgramSession {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @ManyToOne(fetch = FetchType.LAZY)
    private Program program;
    private LocalDateTime startAt;
    private LocalDateTime endAt;

    protected ProgramSession() {}

    ProgramSession(Program program, LocalDateTime startAt, LocalDateTime endAt) {
        this.program = program; this.startAt = startAt; this.endAt = endAt;
    }

    public LocalDateTime getStartAt() { return startAt; }
    public LocalDateTime getEndAt() { return endAt; }
}