package com.careerfit.member.entity;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.DynamicUpdate;
import org.hibernate.annotations.Generated;
import org.hibernate.generator.EventType;

/**
 * 회원 (users).
 * primary_resume_id 는 대표 이력서 지정 (2-09) 이 UPDATE 문으로 직접 바꾼다.
 * 이름 변경 · 로그인 기록이 읽어 둔 옛 값으로 덮어쓰지 않도록 바뀐 칸만 UPDATE 한다 (@DynamicUpdate).
 */
@Entity
@Table(name = "users")
@Getter
@DynamicUpdate
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class User {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String email;

    @Column(nullable = false)
    private String name;

    @Column(name = "password_hash", nullable = false)
    private String passwordHash;

    @Generated(event = EventType.INSERT)
    @Column(name = "password_updated_at", nullable = false, insertable = false)
    private Instant passwordUpdatedAt;

    @Column(name = "last_login_at")
    private Instant lastLoginAt;

    @Generated(event = EventType.INSERT)
    @Column(name = "last_checked_at", nullable = false, insertable = false, updatable = false)
    private Instant lastCheckedAt;

    @Column(name = "primary_resume_id")
    private Long primaryResumeId;

    @Generated(event = EventType.INSERT)
    @Column(name = "created_at", nullable = false, insertable = false, updatable = false)
    private Instant createdAt;

    public User(String email, String name, String passwordHash) {
        this.email = email;
        this.name = name;
        this.passwordHash = passwordHash;
    }

    /** 로그인에 성공했을 때 (1-02) */
    public void recordLogin(Instant loggedInAt) {
        this.lastLoginAt = loggedInAt;
    }

    /** 비밀번호 바꿀때 */
    public void changePassword(String newPasswordHash, Instant changedAt) {
        this.passwordHash = newPasswordHash;
        this.passwordUpdatedAt = changedAt;
    }

    /** 이름을 바꿀때*/
    public void changeName(String newName) {
        this.name = newName;
    }
}
