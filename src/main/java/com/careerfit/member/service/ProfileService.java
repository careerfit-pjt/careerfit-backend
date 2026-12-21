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
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 가입 폼 저장 · 조회 (2-07).
 * 저장은 "없으면 만들고 있으면 전부 고침" 이다. 추천 다시 계산 · profile_embedding 재생성은 5-01 에서 붙인다.
 */
@Service
@RequiredArgsConstructor
public class ProfileService {

    private final UserProfileRepository profiles;
    private final UserRepository users;
    private final CodeTable codeTable;
    private final Clock clock;

    /**
     * PUT /me/profile. 값 검사(400)를 먼저 하고 DB 에 쓴다.
     * 줄이 없으면 INSERT ... ON CONFLICT DO NOTHING 으로 빈 줄을 만든 뒤, 그 줄을 폼 값으로 고친다.
     * 같은 회원의 첫 저장이 동시에 와도 뒤에 온 쪽은 앞쪽 커밋을 기다렸다가 수정으로 처리된다 (에러 · 재시도 없음).
     * 에러로 트랜잭션이 rollback-only 가 되는 일이 없어서, 다른 @Transactional 메서드 안에서 불러도 된다 (2-04).
     */
    @Transactional
    public ProfileResponse save(Long userId, ProfileRequest request) {
        ProfileForm form = request.toForm(codeTable);
        // 토큰은 맞는데 회원이 없음 (탈퇴 등) → 다시 로그인하도록 401 (MeService 와 같은 규칙)
        if (!users.existsById(userId)) {
            throw new BusinessException(ErrorCode.UNAUTHORIZED);
        }
        Instant now = clock.instant().truncatedTo(ChronoUnit.MICROS);
        profiles.insertIfAbsent(userId);
        UserProfile profile = profiles.findById(userId).orElseThrow();
        profile.update(form, now);
        return ProfileResponse.of(profiles.saveAndFlush(profile));
    }

    /** GET /me/profile. 폼을 안 끝낸 회원은 줄이 없어서 404 → 화면이 가입 폼으로 보낸다 */
    @Transactional(readOnly = true)
    public ProfileResponse get(Long userId) {
        return profiles.findById(userId)
                .map(ProfileResponse::of)
                .orElseThrow(() -> new BusinessException(ErrorCode.PROFILE_NOT_FOUND));
    }
}
