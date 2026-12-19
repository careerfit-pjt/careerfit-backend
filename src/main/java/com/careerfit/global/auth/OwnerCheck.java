package com.careerfit.global.auth;

import java.util.Objects;

import com.careerfit.global.error.BusinessException;
import com.careerfit.global.error.ErrorCode;

// 데이터가 로그인한 회원 건지 확인 (1-03).
// ex. OwnerCheck.validate(resume.getUserId(), userId);

public final class OwnerCheck {

    private OwnerCheck() {
    }

    public static void validate(Long ownerId, Long loginUserId) {
        if (ownerId == null || !Objects.equals(ownerId, loginUserId)) {
            throw new BusinessException(ErrorCode.FORBIDDEN);
        }
    }
}
