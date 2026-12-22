package com.careerfit.member.entity;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import com.careerfit.member.dto.ProfileForm;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.DynamicUpdate;
import org.hibernate.annotations.Generated;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.generator.EventType;
import org.hibernate.type.SqlTypes;

/**
 * 가입 폼 (user_profiles, 2-07). 회원 1명 = 최대 1줄이고, 폼을 끝내기 전에는 줄이 없다.
 * - user_id 는 users.id 와 같은 값 (자동 증가 아님)
 * - 알림 칸(alert_enabled · alert_min_score)은 처음엔 DB 기본값(true · 70)이 들어가고, 2-04 알림 설정에서 바꾼다.
 *   가입 폼 저장은 알림 칸을 건드리지 않는다 (@DynamicUpdate 로 바뀐 칸만 UPDATE).
 * - profile_embedding 은 여기서 매핑하지 않고 SQL 로 다룬다 (4-02 EmbeddingRepository).
 */
@Entity
@Table(name = "user_profiles")
@Getter
@DynamicUpdate
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class UserProfile {

    @Id
    @Column(name = "user_id")
    private Long userId;

    @JdbcTypeCode(SqlTypes.ARRAY)
    @Column(nullable = false)
    private List<String> desiredRoles = new ArrayList<>();

    @JdbcTypeCode(SqlTypes.ARRAY)
    @Column(nullable = false)
    private List<String> desiredIndustries = new ArrayList<>();

    @JdbcTypeCode(SqlTypes.ARRAY)
    @Column(nullable = false)
    private List<String> desiredRegions = new ArrayList<>();

    private Integer careerYears;

    private LocalDate graduationDate;

    private String educationLevel;

    @JdbcTypeCode(SqlTypes.ARRAY)
    @Column(nullable = false)
    private List<String> employmentTypes = new ArrayList<>();

    @JdbcTypeCode(SqlTypes.ARRAY)
    @Column(nullable = false)
    private List<String> skills = new ArrayList<>();

    @JdbcTypeCode(SqlTypes.ARRAY)
    @Column(nullable = false)
    private List<String> certificates = new ArrayList<>();

    @Generated(event = EventType.INSERT)
    @Column(nullable = false, insertable = false)
    private Boolean alertEnabled;

    @Generated(event = EventType.INSERT)
    @Column(nullable = false, insertable = false)
    private Integer alertMinScore;

    @Column(nullable = false)
    private Instant updatedAt;

    public UserProfile(Long userId, ProfileForm form, Instant updatedAt) {
        this.userId = userId;
        update(form, updatedAt);
    }

    /** 폼 전체를 새 값으로 바꾼다 (PUT: 안 보낸 선택 칸은 비워짐) */
    public void update(ProfileForm form, Instant updatedAt) {
        this.desiredRoles = new ArrayList<>(form.desiredRoles());
        this.desiredIndustries = new ArrayList<>(form.desiredIndustries());
        this.desiredRegions = new ArrayList<>(form.desiredRegions());
        this.careerYears = form.careerYears();
        this.graduationDate = form.graduationDate();
        this.educationLevel = form.educationLevel();
        this.employmentTypes = new ArrayList<>(form.employmentTypes());
        this.skills = new ArrayList<>(form.skills());
        this.certificates = new ArrayList<>(form.certificates());
        this.updatedAt = updatedAt;
    }

    /** 알림 설정 바꾸기 null 인 칸 그대로 */
    public void changeAlertSettings(Boolean alertEnabled, Integer alertMinScore) {
        if (alertEnabled != null) {
            this.alertEnabled = alertEnabled;
        }
        if (alertMinScore != null) {
            this.alertMinScore = alertMinScore;
        }
    }
}
