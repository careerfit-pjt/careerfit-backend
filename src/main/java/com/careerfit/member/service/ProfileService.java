package com.careerfit.member.service;

import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;

import com.careerfit.global.code.CodeTable;
import com.careerfit.global.error.BusinessException;
import com.careerfit.global.error.ErrorCode;
import com.careerfit.member.dto.ProfileForm;
import com.careerfit.member.dto.ProfileRequest;
import com.careerfit.member.dto.ProfileResponse;
import com.careerfit.member.entity.UserProfile;
import com.careerfit.member.repository.UserProfileRepository;
import com.careerfit.member.repository.UserRepository;
import org.hibernate.exception.ConstraintViolationException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 가입 폼 저장 · 조회 (2-07).
 * 저장은 "없으면 만들고 있으면 전부 고침" 이다. 추천 다시 계산 · profile_embedding 재생성은 5-01 에서 붙인다.
 */
@Service
public class ProfileService {

    private static final String PROFILE_PK = "user_profiles_pkey";

    private final UserProfileRepository profiles;
    private final UserRepository users;
    private final CodeTable codeTable;
    private final Clock clock;
    private final TransactionTemplate transaction;

    public ProfileService(UserProfileRepository profiles, UserRepository users, CodeTable codeTable, Clock clock,
                          PlatformTransactionManager transactionManager) {
        this.profiles = profiles;
        this.users = users;
        this.codeTable = codeTable;
        this.clock = clock;
        this.transaction = new TransactionTemplate(transactionManager);
    }

    /**
     * PUT /me/profile. 값 검사(400)를 먼저 하고 DB 에 쓴다.
     * 같은 회원의 "첫 저장"이 동시에 두 번 오면 한쪽은 같은 user_id 로 INSERT 하다 실패한다.
     * 그때는 이미 줄이 생긴 것이므로 한 번 더 시도해서 수정으로 처리한다 (회원 1명 = 1줄 유지).
     */
    public ProfileResponse save(Long userId, ProfileRequest request) {
        ProfileForm form = request.toForm(codeTable);
        try {
            return transaction.execute(status -> saveOnce(userId, form));
        } catch (DataIntegrityViolationException e) {
            if (isProfileKeyConflict(e)) {
                return transaction.execute(status -> saveOnce(userId, form));
            }
            throw e;
        }
    }

    /** GET /me/profile. 폼을 안 끝낸 회원은 줄이 없어서 404 → 화면이 가입 폼으로 보낸다 */
    @Transactional(readOnly = true)
    public ProfileResponse get(Long userId) {
        return profiles.findById(userId)
                .map(ProfileResponse::of)
                .orElseThrow(() -> new BusinessException(ErrorCode.PROFILE_NOT_FOUND));
    }

    private ProfileResponse saveOnce(Long userId, ProfileForm form) {
        // 토큰은 맞는데 회원이 없음 (탈퇴 등) → 다시 로그인하도록 401 (MeService 와 같은 규칙)
        if (!users.existsById(userId)) {
            throw new BusinessException(ErrorCode.UNAUTHORIZED);
        }
        Instant now = clock.instant().truncatedTo(ChronoUnit.MICROS);
        UserProfile profile = profiles.findById(userId)
                .map(existing -> {
                    existing.update(form, now);
                    return existing;
                })
                .orElseGet(() -> new UserProfile(userId, form, now));
        return ProfileResponse.of(profiles.saveAndFlush(profile));
    }

    private static boolean isProfileKeyConflict(DataIntegrityViolationException e) {
        return e.getCause() instanceof ConstraintViolationException violation
                && PROFILE_PK.equals(violation.getConstraintName());
    }
}
