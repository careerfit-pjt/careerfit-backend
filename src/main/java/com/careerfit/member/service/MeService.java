package com.careerfit.member.service;

import com.careerfit.global.error.BusinessException;
import com.careerfit.global.error.ErrorCode;
import com.careerfit.member.dto.UserResponse;
import com.careerfit.member.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class MeService {

    private final UserRepository users;

    @Transactional(readOnly = true)
    public UserResponse getMe(Long userId) {
        // 토큰은 맞는데 회원이 없음 (탈퇴 등) → 다시 로그인하도록 401
        return users.findById(userId)
                .map(user -> UserResponse.of(user, users.hasProfile(user.getId())))
                .orElseThrow(() -> new BusinessException(ErrorCode.UNAUTHORIZED));
    }
}
