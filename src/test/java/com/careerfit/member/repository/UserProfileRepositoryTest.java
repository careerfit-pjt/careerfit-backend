package com.careerfit.member.repository;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;

import com.careerfit.member.dto.ProfileForm;
import com.careerfit.member.entity.User;
import com.careerfit.member.entity.UserProfile;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

/** 진짜 DB 로 user_profiles 매핑 확인 (배열 칸 · DB 기본값 · 알림 칸 보존). 끝나면 @Transactional 이 되돌린다 */
@SpringBootTest
@Transactional
class UserProfileRepositoryTest {

    private static final Instant SAVED_AT = Instant.parse("2026-12-21T01:00:00Z");

    @Autowired
    UserProfileRepository profiles;

    @Autowired
    UserRepository users;

    @Autowired
    EntityManager em;

    @Autowired
    JdbcTemplate jdbcTemplate;

    private Long userId;

    @BeforeEach
    void setUp() {
        userId = users.saveAndFlush(new User("profile-repo@test.careerfit", "김지원", "hash")).getId();
    }

    @Test
    void 배열_칸과_날짜가_그대로_저장되고_알림은_DB_기본값() {
        profiles.saveAndFlush(new UserProfile(userId, form(List.of("84", "92")), SAVED_AT));
        em.clear();

        UserProfile saved = profiles.findById(userId).orElseThrow();
        assertThat(saved.getDesiredRoles()).containsExactly("84", "92");
        assertThat(saved.getDesiredIndustries()).isEmpty();
        assertThat(saved.getDesiredRegions()).containsExactly("101000", "102000");
        assertThat(saved.getCareerYears()).isZero();
        assertThat(saved.getGraduationDate()).isEqualTo(LocalDate.of(2027, 2, 1));
        assertThat(saved.getEducationLevel()).isEqualTo("대졸");
        assertThat(saved.getEmploymentTypes()).containsExactly("정규직");
        assertThat(saved.getSkills()).containsExactly("Java", "Spring");
        assertThat(saved.getCertificates()).containsExactly("정보처리기사");
        assertThat(saved.getAlertEnabled()).isTrue();
        assertThat(saved.getAlertMinScore()).isEqualTo(70);
        assertThat(saved.getUpdatedAt()).isEqualTo(SAVED_AT);
        assertThat(users.hasProfile(userId)).isTrue();
    }

    @Test
    void 폼을_고쳐도_알림_설정은_그대로() {
        profiles.saveAndFlush(new UserProfile(userId, form(List.of("84")), SAVED_AT));
        // 그사이 알림 설정(2-04)이 바뀌었다고 가정
        jdbcTemplate.update("UPDATE user_profiles SET alert_enabled = false, alert_min_score = 85 WHERE user_id = ?", userId);
        em.clear();

        Instant later = SAVED_AT.plus(1, ChronoUnit.DAYS);
        UserProfile profile = profiles.findById(userId).orElseThrow();
        profile.update(form(List.of("87")), later);
        profiles.flush();
        em.clear();

        UserProfile updated = profiles.findById(userId).orElseThrow();
        assertThat(updated.getDesiredRoles()).containsExactly("87");
        assertThat(updated.getUpdatedAt()).isEqualTo(later);
        assertThat(updated.getAlertEnabled()).isFalse();
        assertThat(updated.getAlertMinScore()).isEqualTo(85);
    }

    private static ProfileForm form(List<String> roles) {
        return new ProfileForm(roles, List.of(), List.of("101000", "102000"), 0, LocalDate.of(2027, 2, 1), "대졸",
                List.of("정규직"), List.of("Java", "Spring"), List.of("정보처리기사"));
    }
}
