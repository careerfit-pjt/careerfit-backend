package com.careerfit.member.service;

import com.careerfit.global.error.BusinessException;
import com.careerfit.global.error.ErrorCode;
import com.careerfit.member.dto.AlertSettingsRequest;
import com.careerfit.member.dto.AlertSettingsResponse;
import com.careerfit.member.dto.NameChangeRequest;
import com.careerfit.member.dto.PasswordChangeRequest;
import com.careerfit.member.dto.UserResponse;
import com.careerfit.member.entity.User;
import com.careerfit.member.entity.UserProfile;
import com.careerfit.member.repository.UserProfileRepository;
import com.careerfit.member.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.time.Clock;

@Service
@RequiredArgsConstructor
public class MeService {
    private static final int BCRYPT_MAX_PASSWORD_BYTES = 72;

    private final UserRepository users;
    private final PasswordEncoder passwordEncoder;
    private final Clock clock;
    private final UserProfileRepository profiles;

    @Transactional(readOnly = true)
    public UserResponse getMe(Long userId) {
        // 토큰은 맞는데 회원이 없음 (탈퇴 등) → 다시 로그인하도록 401
        return users.findById(userId)
                .map(user -> UserResponse.of(user, users.hasProfile(user.getId())))
                .orElseThrow(() -> new BusinessException(ErrorCode.UNAUTHORIZED));
    }

    @Transactional
    public void changePassword(Long userId, PasswordChangeRequest request) {
        if (request.newPassword().getBytes(StandardCharsets.UTF_8).length > BCRYPT_MAX_PASSWORD_BYTES) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR,
                    Map.of("new_password", "비밀번호가 너무 길어요 (영문 72자, 한글 24자까지)"));
        }

        User user = users.findById(userId)
                .orElseThrow(() -> new BusinessException(ErrorCode.UNAUTHORIZED));

        if (!passwordEncoder.matches(request.currentPassword(), user.getPasswordHash())) {
            throw new BusinessException(ErrorCode.WRONG_CURRENT_PASSWORD);
        }

        user.changePassword(passwordEncoder.encode(request.newPassword()), clock.instant());
    }

    /** PATCH /me 바뀐 회원 정보를 돌려주기 */
    @Transactional
    public UserResponse changeName(Long userId, NameChangeRequest request) {
        User user = users.findById(userId)
                .orElseThrow(() -> new BusinessException(ErrorCode.UNAUTHORIZED));
        user.changeName(request.name());
        return UserResponse.of(user, users.hasProfile(userId));
    }

    /** PATCH /me/alert-settings: 알림 칸은 가입 폼 줄에 있어서 폼 안 끝냈으면 409 */
    @Transactional
    public AlertSettingsResponse changeAlertSettings(Long userId, AlertSettingsRequest request) {
        if (!users.existsById(userId)) {
            throw new BusinessException(ErrorCode.UNAUTHORIZED);
        }
        UserProfile profile = profiles.findById(userId)
                .orElseThrow(() -> new BusinessException(ErrorCode.PROFILE_REQUIRED));

        profile.changeAlertSettings(request.alertEnabled(), request.alertMinScore());
        return AlertSettingsResponse.of(profile);
    }
}
