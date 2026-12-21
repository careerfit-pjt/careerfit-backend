package com.careerfit.member.service;

import com.careerfit.global.error.BusinessException;
import com.careerfit.global.error.ErrorCode;
import com.careerfit.member.dto.NameChangeRequest;
import com.careerfit.member.dto.PasswordChangeRequest;
import com.careerfit.member.dto.UserResponse;
import com.careerfit.member.entity.User;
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
}
