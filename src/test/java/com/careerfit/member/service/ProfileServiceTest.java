package com.careerfit.member.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDate;
import java.util.List;

import com.careerfit.global.error.BusinessException;
import com.careerfit.global.error.ErrorCode;
import com.careerfit.member.dto.ProfileRequest;
import com.careerfit.member.dto.ProfileResponse;
import com.careerfit.member.entity.User;
import com.careerfit.member.repository.UserProfileRepository;
import com.careerfit.member.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

/** 진짜 DB 로 가입 폼 저장 · 조회 확인. 끝나면 @Transactional 이 되돌린다 */
@SpringBootTest
@Transactional
class ProfileServiceTest {

    @Autowired
    ProfileService profileService;

    @Autowired
    UserRepository users;

    @Autowired
    UserProfileRepository profiles;

    private Long userId;

    @BeforeEach
    void setUp() {
        userId = users.saveAndFlush(new User("profile-service@test.careerfit", "김지원", "hash")).getId();
    }

    @Test
    void 처음_저장하면_줄이_생기고_알림은_기본값() {
        ProfileResponse response = profileService.save(userId, fullRequest());

        assertThat(response.desiredRoles()).containsExactly("84", "92");
        assertThat(response.desiredRegions()).containsExactly("101010");
        assertThat(response.educationLevel()).isEqualTo("대졸");
        assertThat(response.alertEnabled()).isTrue();
        assertThat(response.alertMinScore()).isEqualTo(70);
        assertThat(response.updatedAt()).isNotNull();
        assertThat(users.hasProfile(userId)).isTrue();
    }

    @Test
    void 다시_저장하면_전부_바뀌고_안_보낸_선택_칸은_비워진다() {
        profileService.save(userId, fullRequest());

        ProfileResponse response = profileService.save(userId,
                new ProfileRequest(List.of("87"), null, List.of("102000"), null, null, null, null, List.of("React"), null));

        assertThat(response.desiredRoles()).containsExactly("87");
        assertThat(response.desiredIndustries()).isEmpty();
        assertThat(response.careerYears()).isZero();
        assertThat(response.graduationDate()).isNull();
        assertThat(response.educationLevel()).isNull();
        assertThat(response.employmentTypes()).isEmpty();
        assertThat(response.certificates()).isEmpty();
        assertThat(profiles.findById(userId)).isPresent();
    }

    @Test
    void 값이_틀리면_DB에_쓰지_않는다() {
        ProfileRequest bad = new ProfileRequest(List.of(), null, List.of("101000"), null, null, null, null,
                List.of("Java"), null);

        assertThatThrownBy(() -> profileService.save(userId, bad))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.VALIDATION_ERROR));
        assertThat(profiles.findById(userId)).isEmpty();
    }

    @Test
    void 태그에_NULL_문자가_섞이면_400이고_DB에_쓰지_않는다() {
        ProfileRequest bad = new ProfileRequest(List.of("84"), null, List.of("101000"), null, null, null, null,
                List.of("a\u0000b"), null);

        assertThatThrownBy(() -> profileService.save(userId, bad))
                .isInstanceOfSatisfying(BusinessException.class, e -> {
                    assertThat(e.getErrorCode()).isEqualTo(ErrorCode.VALIDATION_ERROR);
                    assertThat(e.getDetails()).containsKey("skills");
                });
        assertThat(profiles.findById(userId)).isEmpty();
    }

    @Test
    void 없는_회원이면_401() {
        assertThatThrownBy(() -> profileService.save(Long.MAX_VALUE, fullRequest()))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.UNAUTHORIZED));
    }

    @Test
    void 폼을_안_끝낸_회원은_조회하면_404() {
        assertThatThrownBy(() -> profileService.get(userId))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.PROFILE_NOT_FOUND));
    }

    @Test
    void 저장한_값을_그대로_조회한다() {
        ProfileResponse saved = profileService.save(userId, fullRequest());

        assertThat(profileService.get(userId)).isEqualTo(saved);
    }

    private static ProfileRequest fullRequest() {
        return new ProfileRequest(List.of("84", "92"), List.of("301"), List.of("101010"), 1, LocalDate.of(2027, 2, 1),
                "대졸", List.of("정규직"), List.of("Java", "Spring"), List.of("정보처리기사"));
    }
}
