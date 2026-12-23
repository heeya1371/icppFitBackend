package com.icppfit.backend.program;

import jakarta.persistence.*;

@Entity
public class ProgramTarget {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @ManyToOne(fetch = FetchType.LAZY)
    private Program program;
    private String department;   // null이면 전체 학과
    private Integer grade;       // null이면 전체 학년

    protected ProgramTarget() {}

    ProgramTarget(Program program, String department, Integer grade) {
        this.program = program; this.department = department; this.grade = grade;
    }

    public String getDepartment() { return department; }
    public Integer getGrade() { return grade; }
}