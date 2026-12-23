package com.icppfit.backend.user;

import jakarta.persistence.*;

@Entity
@Table(name = "`user`")
public class User {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(nullable = false, unique = true, length = 50)
    private String loginId;
    @Column(nullable = false)
    private String passwordHash;
    @Column(nullable = false)
    private String nickname;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Role role;
    private String department;
    private Integer grade;
    @Column(nullable = false)
    private int targetScore;
    @Column(nullable = false)
    private boolean rankingOptIn;

    protected User() {}

    public User(String loginId, String passwordHash, Role role) {
        this.loginId = loginId; this.passwordHash = passwordHash; this.role = role;
    }

    public void updateProfile(String nickname, String department, Integer grade,
                              int targetScore, boolean rankingOptIn) {
        this.nickname = nickname; this.department = department; this.grade = grade;
        this.targetScore = targetScore; this.rankingOptIn = rankingOptIn;
    }

    public Long getId() { return id; }
    public String getLoginId() { return loginId; }
    public String getPasswordHash() { return passwordHash; }
    public String getNickname() { return nickname; }
    public Role getRole() { return role; }
    public String getDepartment() { return department; }
    public Integer getGrade() { return grade; }
    public int getTargetScore() { return targetScore; }
    public boolean isRankingOptIn() { return rankingOptIn; }
}
