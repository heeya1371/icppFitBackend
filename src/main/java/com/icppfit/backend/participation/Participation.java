package com.icppfit.backend.participation;

import com.icppfit.backend.program.Program;
import jakarta.persistence.*;

@Entity
@Table(uniqueConstraints = @UniqueConstraint(columnNames = {"user_id", "program_id"}))
public class Participation {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(name = "user_id", nullable = false)
    private Long userId;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "program_id")
    private Program program;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private ParticipationStatus status = ParticipationStatus.PLANNED;

    protected Participation() {}

    public Participation(Long userId, Program program) { this.userId = userId; this.program = program; }

    public void changeStatus(ParticipationStatus status) { this.status = status; }

    public Long getId() { return id; }
    public Long getUserId() { return userId; }
    public Program getProgram() { return program; }
    public ParticipationStatus getStatus() { return status; }
}
